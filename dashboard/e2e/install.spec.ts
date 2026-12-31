import { readFileSync } from "node:fs";
import path from "node:path";
import { expect, openToday, test } from "./fixtures";

const css = readFileSync(path.resolve(import.meta.dirname, "../src/app/globals.css"), "utf8");
const [light, dark] = [...css.matchAll(/--page: ([^;]+);/g)].map((match) => match[1]!);

/** What the browser sees of a picture: its size, whether anything is transparent, and how far the logo reaches. */
interface Picture {
  width: number;
  height: number;
  isOpaque: boolean;
  cornerIsTransparent: boolean;
  /** The largest distance from the middle to a pixel of the logo, as a part of the width. */
  reach: number;
}

const ICONS = [
  { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
  { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
  { src: "/icons/maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
];

test("the manifest and the icons have everything for the installation", async ({ page, api }) => {
  void api;
  await openToday(page);
  const response = await page.request.get("/manifest.json");
  expect(response.headers()["content-type"]).toBe("application/json");
  const manifest = await response.json();
  expect(manifest).toMatchObject({
    id: "/",
    start_url: "/",
    scope: "/",
    display: "standalone",
    name: "Sammich",
    short_name: "Sammich",
    theme_color: light,
    background_color: light,
    icons: ICONS,
  });
  for (const unwanted of ["shortcuts", "share_target"]) {
    expect(manifest).not.toHaveProperty(unwanted);
  }

  const appleIcon = page.locator("link[rel=apple-touch-icon]");
  await expect(appleIcon).toHaveAttribute("sizes", "180x180");
  const pictures: Picture[] = await page.evaluate(
    (sources) =>
      Promise.all(
        sources.map(async (source) => {
          const image = new Image();
          image.src = source;
          await image.decode();
          const { naturalWidth: width, naturalHeight: height } = image;
          const canvas = document.createElement("canvas");
          Object.assign(canvas, { width, height });
          const context = canvas.getContext("2d")!;
          context.drawImage(image, 0, 0);
          const { data } = context.getImageData(0, 0, width, height);
          let isOpaque = true;
          let reach = 0;
          for (let y = 0; y < height; y++) {
            for (let x = 0; x < width; x++) {
              const [red, , , alpha] = data.subarray(4 * (y * width + x)) as unknown as [number, number, number, number];
              isOpaque &&= alpha === 255;
              // The background is blue without red, the logo is white or mint.
              if (red > 80 && alpha === 255) {
                reach = Math.max(reach, Math.hypot(x + 0.5 - width / 2, y + 0.5 - height / 2) / width);
              }
            }
          }
          return { width, height, isOpaque, cornerIsTransparent: data[3] === 0, reach };
        }),
      ),
    [...ICONS.map(({ src }) => src), (await appleIcon.getAttribute("href"))!],
  );
  const [small, large, maskable, apple] = pictures;
  expect(small).toMatchObject({ width: 192, height: 192, cornerIsTransparent: true });
  expect(large).toMatchObject({ width: 512, height: 512, cornerIsTransparent: true });
  expect(maskable).toMatchObject({ width: 512, height: 512, isOpaque: true });
  expect(apple).toMatchObject({ width: 180, height: 180, isOpaque: true });
  // Android can cut everything outside of a circle with 80% of the width.
  expect(maskable!.reach).toBeGreaterThan(0.2);
  expect(maskable!.reach).toBeLessThan(0.4);
});

test("every page has the manifest and the colour of the page in both modes", async ({ page }) => {
  for (const address of ["/", "/history", "/targets", "/tokens", "/connect", "/unknown"]) {
    await page.goto(address);
    await expect(page.locator("link[rel=manifest]")).toHaveAttribute("href", "/manifest.json");
    for (const [colorScheme, color] of [["light", light], ["dark", dark]] as const) {
      await page.emulateMedia({ colorScheme });
      const colors = await page.evaluate(() => ({
        bar: [...document.querySelectorAll<HTMLMetaElement>("meta[name=theme-color]")]
          .filter(({ media }) => matchMedia(media).matches)
          .map(({ content }) => content),
        page: getComputedStyle(document.documentElement).getPropertyValue("--page").trim(),
      }));
      expect(colors).toEqual({ bar: [color], page: color });
    }
  }
});

test("Chromium finds no reason against the installation", async ({ page, browserName }) => {
  test.skip(browserName !== "chromium", "only Chromium tells");
  await page.goto("/");
  await expect(page.getByLabel("Owner password")).toBeVisible();
  const session = await page.context().newCDPSession(page);
  // Chromium counts an incognito window as a reason, and every context of Playwright is one.
  const { installabilityErrors } = await session.send("Page.getInstallabilityErrors");
  expect(installabilityErrors.map(({ errorId }) => errorId).filter((id) => id !== "in-incognito")).toEqual([]);
  const { errors, url } = await session.send("Page.getAppManifest");
  expect(errors).toEqual([]);
  expect(new URL(url).pathname).toBe("/manifest.json");
});
