import path from "node:path";
import { test } from "./fixtures";
import { STATES } from "./states";

/** Ignored by Git. */
const FOLDER = path.resolve(import.meta.dirname, "../screenshots");

for (const { name, show } of STATES) {
  test(`screenshot of ${name}`, async ({ page, api, viewport }) => {
    await show(page, api);
    for (const colorScheme of ["light", "dark"] as const) {
      await page.emulateMedia({ colorScheme });
      await page.screenshot({ path: path.join(FOLDER, String(viewport!.width), `${name}-${colorScheme}.png`), fullPage: (await page.getByRole("dialog").count()) === 0, scale: "css" });
    }
  });
}
