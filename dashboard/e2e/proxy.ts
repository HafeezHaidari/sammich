import { execFileSync } from "node:child_process";
import { mkdtempSync, readFileSync, rmSync } from "node:fs";
import http from "node:http";
import https from "node:https";
import { tmpdir } from "node:os";
import path from "node:path";
import { ADDRESS_HEADER, APP_PORT, PROXY_PORT } from "./stack";

/**
 * HTTPS in front of the stack, as in a real installation. Safari and WebKit store the session cookie only with HTTPS,
 * also on localhost. Requests and answers are passed on unchanged, except for the address of the client.
 */
export async function startProxy(): Promise<() => Promise<void>> {
  const server = https.createServer(certificate(), (request, response) => {
    const { [ADDRESS_HEADER]: address, ...headers } = request.headers;
    const upstream = http.request(
      {
        host: "127.0.0.1",
        port: APP_PORT,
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
  });
  await new Promise<void>((resolve, reject) => {
    server.once("error", reject);
    server.listen(PROXY_PORT, "127.0.0.1", resolve);
  });
  return () =>
    new Promise((resolve) => {
      server.close(() => resolve());
      server.closeAllConnections();
    });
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
