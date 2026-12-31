import { execFileSync } from "node:child_process";
import path from "node:path";

/** Runs with different numbers can work at the same time, for example one per browser. */
const NUMBER = Number.parseInt(process.env.E2E_STACK ?? "1", 10);

/** Its own name, so that the tests can never reach another stack or its data. */
const PROJECT = `sammich-dashboard-test-${NUMBER}`;
const ROOT = path.resolve(import.meta.dirname, "../..");

export const APP_PORT = 18090 + NUMBER;
export const PROXY_PORT = 18443 + NUMBER;
/** For the proxy of offline.spec.ts, and for the second version of the dashboard that it starts. */
export const OFFLINE_PORT = 18543 + NUMBER;
export const NEXT_PORT = 18190 + NUMBER;
export const BASE_URL = `https://localhost:${PROXY_PORT}`;

/** The proxy passes this header on as X-Forwarded-For. Each test has its own address and so its own failed attempts. */
export const ADDRESS_HEADER = "x-test-address";

/** Set by setup.ts for this run only. Never written to a file. */
export function ownerPassword(): string {
  const password = process.env.SAMMICH_OWNER_PASSWORD;
  if (!password) {
    throw new Error("The stack was not started by e2e/setup.ts");
  }
  return password;
}

export function compose(...args: string[]): string {
  return execFileSync("docker", ["compose", "--project-name", PROJECT, "--env-file", "/dev/null", ...args], {
    cwd: ROOT,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
    maxBuffer: 64 * 1024 * 1024,
    env: {
      ...process.env,
      SAMMICH_HTTP_BIND: "127.0.0.1",
      SAMMICH_HTTP_PORT: String(APP_PORT),
      SAMMICH_TIMEZONE: "Europe/Berlin",
      SAMMICH_APP_MEMORY: "512m",
      // Turns OAuth on. The proxy has this address.
      SAMMICH_PUBLIC_URL: BASE_URL,
      // The proxy runs on this computer. The container sees it with the address of Docker's network.
      SAMMICH_TRUSTED_PROXIES: "127.0.0.0/8,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16",
    },
  });
}

/** Its container is not one of the Compose file. */
const NEXT_VERSION = `${PROJECT}-next`;

/** Starts another app with the same data, but with the dashboard from this folder. */
export async function startNextVersion(folder: string): Promise<void> {
  stopNextVersion();
  compose(
    ...["run", "--detach", "--no-deps", "--name", NEXT_VERSION, "--publish", `127.0.0.1:${NEXT_PORT}:8080`],
    ...["--volume", `${folder}:/next:ro`, "--env", "SAMMICH_DASHBOARD_LOCATION=file:/next/", "app"],
  );
  for (let attempt = 0; attempt < 120; attempt++) {
    const isReady = await fetch(`http://127.0.0.1:${NEXT_PORT}/`).then(({ ok }) => ok, () => false);
    if (isReady) {
      return;
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  throw new Error("The next version did not start");
}

export function stopNextVersion(): void {
  const container = execFileSync("docker", ["ps", "--all", "--quiet", "--filter", `name=^${NEXT_VERSION}$`], {
    encoding: "utf8",
  }).trim();
  if (container !== "") {
    execFileSync("docker", ["rm", "--force", container], { stdio: "ignore" });
  }
}

/** Removes containers, data and the image. "--rmi local" of Compose does not find the image reliably. */
export function removeStack(): void {
  stopNextVersion();
  compose("down", "--volumes");
  const image = `${PROJECT}-app`;
  if (execFileSync("docker", ["image", "ls", "--quiet", image], { encoding: "utf8" }).trim() !== "") {
    execFileSync("docker", ["image", "rm", image], { stdio: "ignore" });
  }
}

export function sql(statement: string): void {
  compose("exec", "-T", "db", "psql", "-q", "-v", "ON_ERROR_STOP=1", "-U", "sammich", "-d", "sammich", "-c", statement);
}

/** Returns the rows of a query as text, with "|" between the columns. */
export function query(statement: string): string[] {
  const rows = compose("exec", "-T", "db", "psql", "-qAt", "-U", "sammich", "-d", "sammich", "-c", statement).trim();
  return rows === "" ? [] : rows.split("\n");
}
