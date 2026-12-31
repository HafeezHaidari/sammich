/*
 * Runs after "next build" and writes out/sw.js: service-worker.js with the list of all files it stores. Each has the hash
 * of its content, and the version is the hash of everything, so it changes with every file.
 */
import { createHash } from "node:crypto";
import { readdirSync, readFileSync, writeFileSync } from "node:fs";
import path from "node:path";

const OUT = path.resolve(import.meta.dirname, "../out");
const code = readFileSync(path.join(import.meta.dirname, "service-worker.js"), "utf8");
const sha256 = (content) => createHash("sha256").update(content).digest("base64");

/** Never stored: "/connect" always comes from the server, and the 404 page belongs to addresses that do not exist. */
const NOT_STORED = ["404.html", "_not-found.html", "connect.html", "sw.js"];

const files = readdirSync(OUT, { recursive: true, withFileTypes: true })
  .filter((entry) => entry.isFile())
  .map((entry) => path.relative(OUT, path.join(entry.parentPath, entry.name)).split(path.sep).join("/"))
  // The .txt files are for a navigation inside of the page, which the dashboard does not use.
  .filter((file) => !NOT_STORED.includes(file) && !file.endsWith(".txt"))
  .sort()
  .map((file) => [address(file), `sha256-${sha256(readFileSync(path.join(OUT, file)))}`]);

/** As the browser writes it. The address of a page is the name of its file without the ending. */
function address(file) {
  const name = file === "index.html" ? "" : file.replace(/\.html$/, "");
  return new URL(`/${name.split("/").map(encodeURIComponent).join("/")}`, "https://example.org").pathname;
}

if (!files.some(([file]) => file === "/")) {
  throw new Error("The export has no index.html");
}
const list = `const FILES = ${JSON.stringify(files, null, 2)};\n`;
const version = createHash("sha256").update(list).update(code).digest("hex").slice(0, 16);
writeFileSync(path.join(OUT, "sw.js"), `const VERSION = "${version}";\n${list}\n${code}`);
