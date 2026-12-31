/*
 * Draws the icons for the installation from src/app/icon.svg with the browser of Playwright. Only needed after a change
 * of that file, because the pictures are committed: node scripts/make-icons.mjs
 */
import { readFileSync } from "node:fs";
import path from "node:path";
import { chromium } from "@playwright/test";

const ROOT = path.resolve(import.meta.dirname, "..");
const rounded = readFileSync(path.join(ROOT, "src/app/icon.svg"), "utf8");
// iOS and Android cut the corners themselves. The logo is already inside of the circle that Android always shows.
const square = rounded.replace(' rx="7"', "");
if (square === rounded) {
  throw new Error("The background of icon.svg has changed");
}

const ICONS = [
  { file: "public/icons/icon-192.png", svg: rounded, size: 192 },
  { file: "public/icons/icon-512.png", svg: rounded, size: 512 },
  { file: "public/icons/maskable-512.png", svg: square, size: 512 },
  { file: "src/app/apple-icon.png", svg: square, size: 180 },
];

const browser = await chromium.launch();
for (const { file, svg, size } of ICONS) {
  const page = await browser.newPage({ viewport: { width: size, height: size } });
  await page.setContent(`<style>html, body { margin: 0 } svg { display: block; width: 100vw }</style>${svg}`);
  await page.screenshot({ path: path.join(ROOT, file), omitBackground: svg === rounded });
}
await browser.close();
