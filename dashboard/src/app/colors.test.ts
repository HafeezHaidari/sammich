import { readdirSync, readFileSync } from "node:fs";
import path from "node:path";
import { describe, expect, it } from "vitest";

const SOURCE = path.resolve(import.meta.dirname, "..");
const css = readFileSync(path.join(SOURCE, "app/globals.css"), "utf8");

/** The colours of both modes by their name, for example "text" and "#181c20". Those with transparency are left out. */
function colors(): Record<"light" | "dark", Record<string, string>> {
  const [light = "", dark = ""] = css.split("@media (prefers-color-scheme: dark)");
  const read = (text: string) =>
    Object.fromEntries([...text.matchAll(/--([\w-]+): (#[0-9a-f]{6});/g)].map(([, name, value]) => [name, value]));
  return { light: read(light), dark: { ...read(light), ...read(dark) } };
}

/** As WCAG 2.2 defines it. */
function luminance(color: string): number {
  const [red, green, blue] = [1, 3, 5].map((start) => {
    const value = Number.parseInt(color.slice(start, start + 2), 16) / 255;
    return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  }) as [number, number, number];
  return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
}

function contrast(a: string, b: string): number {
  const [light, dark] = [luminance(a), luminance(b)].sort((x, y) => y - x) as [number, number];
  return (light + 0.05) / (dark + 0.05);
}

/** What is on top, what is below, and the least contrast. Axe cannot check text on a gradient. */
const PAIRS: [string, string, number][] = [
  ...["page", "page-middle", "page-end", "surface", "surface-hover", "warning-surface"].flatMap(
    (below): [string, string, number][] => [["text", below, 4.5], ["text-muted", below, 4.5]],
  ),
  ...["page", "page-middle", "page-end", "surface", "surface-hover"].map(
    (below): [string, string, number] => ["accent", below, 4.5],
  ),
  ["over", "surface", 4.5],
  ["over", "surface-hover", 4.5],
  ["selected-text", "selected", 4.5],
  ["selected-text", "chip", 4.5],
  ["primary-text", "primary-top", 4.5],
  ["primary-text", "primary-bottom", 4.5],
  ["control-border", "surface", 3],
  ["control-border", "page-end", 3],
  ["accent", "ring-track", 3],
  ["protein", "track", 3],
  ["carbs", "track", 3],
  ["fat", "track", 3],
  ["over", "over-track", 3],
  ["protein", "surface", 3],
  ["carbs", "surface", 3],
  ["fat", "surface", 3],
  ["warning-border", "warning-surface", 3],
  ["badge-text", "badge-top", 3],
  ["badge-filling", "badge-top", 3],
];

describe.each(["light", "dark"] as const)("in %s mode", (mode) => {
  it.each(PAIRS)("%s on %s has a contrast of at least %d", (above, below, least) => {
    const { [above]: top, [below]: bottom } = colors()[mode];
    expect(contrast(top!, bottom!)).toBeGreaterThanOrEqual(least);
  });
});

/** Without a blurred background, the darkest or lightest that can shine through the bar is the text behind it. */
it.each(["light", "dark"] as const)("keeps the text of the bar readable above other text in %s mode", (mode) => {
  const { text, "text-muted": muted, accent } = colors()[mode];
  const bars = [...css.matchAll(/--bar: rgb\((\d+) (\d+) (\d+) \/ (\d+)%\)/g)];
  expect(bars).toHaveLength(2);
  const [red, green, blue, percent] = bars[mode === "light" ? 0 : 1]!.slice(1).map(Number) as [number, number, number, number];
  const mixed = [red, green, blue].map((value, index) => {
    const behind = Number.parseInt(text!.slice(1 + 2 * index, 3 + 2 * index), 16);
    return Math.round((value * percent + behind * (100 - percent)) / 100)
      .toString(16)
      .padStart(2, "0");
  });
  for (const color of [muted!, accent!]) {
    expect(contrast(color, `#${mixed.join("")}`)).toBeGreaterThanOrEqual(4.5);
  }
});

it("has no colour in any other file", () => {
  const files = readdirSync(SOURCE, { recursive: true, encoding: "utf8" }).filter(
    (file) => /\.(css|tsx?)$/.test(file) && !/\.test\.tsx?$/.test(file) && file !== path.join("app", "globals.css"),
  );
  expect(files.length).toBeGreaterThan(20);
  const color = /#[0-9a-f]{3,8}\b|\b(?:rgb|hsl|hwb|lab|lch|oklab|oklch|color)a?\(|:\s*(?:white|black|red|green|blue|gray|grey)\b/i;
  expect(files.filter((file) => color.test(readFileSync(path.join(SOURCE, file), "utf8")))).toEqual([]);
});

it("has the same colours as the widget", () => {
  const widget = readFileSync(path.resolve(SOURCE, "../../clients/ios-widget/Sammich.js"), "utf8");
  const names = {
    SURFACE: "surface",
    TEXT: "text",
    MUTED: "text-muted",
    ACCENT: "accent",
    TRACK: "ring-track",
    OVER: "over",
    OVER_TRACK: "over-track",
  };
  const { light, dark } = colors();
  for (const [constant, name] of Object.entries(names)) {
    expect(widget).toContain(`const ${constant} = dynamicColor("${light[name]}", "${dark[name]}")`);
  }
});
