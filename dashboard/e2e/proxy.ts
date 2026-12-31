import { execFileSync } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync } from "node:fs";
import http from "node:http";
import https from "node:https";
import { tmpdir } from "node:os";
import path from "node:path";
import { ADDRESS_HEADER, APP_PORT, PROXY_PORT } from "./stack";

export interface ProxyOptions {
  port: number;
  /** Without it, the proxy speaks HTTP. */
  secure: boolean;
}

/** What the browser reaches. The fields can be changed at any time. */
export class Proxy {
  /** The port of the server that answers. A function decides it for each path. Null breaks the connection. */
  target: (path: string) => number | null = () => APP_PORT;
  /** Whether the server is there, only a proxy with an error page is, or nobody ever answers. */
  mode: "server" | "bad gateway" | "silent" = "server";
  /** The paths of all requests so far. */
  readonly paths: string[] = [];
  private readonly server: http.Server;

  constructor(private readonly options: ProxyOptions) {
    const answer = (request: http.IncomingMessage, response: http.ServerResponse) => this.answer(request, response);
    this.server = options.secure ? https.createServer(certificate(), answer) : http.createServer(answer);
  }

  get url(): string {
    return `${this.options.secure ? "https" : "http"}://localhost:${this.options.port}`;
  }

  async start(): Promise<void> {
    await new Promise<void>((resolve, reject) => {
      this.server.once("error", reject);
      this.server.listen(this.options.port, "127.0.0.1", resolve);
    });
  }

  /** Nothing listens at the port any more, until it is started again. */
  async stop(): Promise<void> {
    await new Promise<void>((resolve) => {
      this.server.close(() => resolve());
      this.server.closeAllConnections();
    });
  }

  private answer(request: http.IncomingMessage, response: http.ServerResponse): void {
    const { pathname } = new URL(request.url ?? "/", this.url);
    this.paths.push(pathname);
    const port = this.target(pathname);
    if (this.mode === "silent") {
      return;
    }
    if (this.mode === "bad gateway") {
      response.writeHead(502, { "content-type": "text/html" }).end("<h1>Example 502</h1>");
      return;
    }
    if (port === null) {
      request.socket.destroy();
      return;
    }
    const { [ADDRESS_HEADER]: address, ...headers } = request.headers;
    const upstream = http.request(
      {
        host: "127.0.0.1",
        port,
        method: request.method,
        path: request.url,
        headers: { ...headers, ...(address ? { "x-forwarded-for": address } : {}) },
      },
      (answer) => {
        response.writeHead(answer.statusCode ?? 502, answer.rawHeaders);
        answer.pipe(response);
      },
    );
    // A stopped server looks like one that cannot be reached, not like a proxy with an error page.
    upstream.on("error", () => request.socket.destroy());
    response.on("close", () => upstream.destroy());
    request.pipe(upstream);
  }
}

/**
 * HTTPS in front of the stack, as in a real installation. Safari and WebKit store the session cookie only with HTTPS,
 * also on localhost. Requests and answers are passed on unchanged, except for the address of the client.
 */
export async function startProxy(): Promise<() => Promise<void>> {
  const proxy = new Proxy({ port: PROXY_PORT, secure: true });
  await proxy.start();
  return () => proxy.stop();
}

function certificate(): { key: Buffer; cert: Buffer } {
  const folder = mkdtempSync(path.join(tmpdir(), "sammich-e2e-"));
  try {
    const key = path.join(folder, "key.pem");
    const cert = path.join(folder, "cert.pem");
    execFileSync(
      "openssl",
      ["req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "1", "-subj", "/CN=localhost", "-keyout", key, "-out", cert],
      { stdio: "ignore" },
    );
    return { key: readFileSync(key), cert: readFileSync(cert) };
  } finally {
    rmSync(folder, { recursive: true });
  }
}
