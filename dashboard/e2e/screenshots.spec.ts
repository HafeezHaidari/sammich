import path from "node:path";
import { test } from "./fixtures";
import { STATES } from "./states";

const FOLDER = path.resolve(import.meta.dirname, "../../docs/reports/014");

for (const { name, show } of STATES) {
  test(`screenshot of ${name}`, async ({ page, api }) => {
    await show(page, api);
    for (const colorScheme of ["light", "dark"] as const) {
      await page.emulateMedia({ colorScheme });
      await page.screenshot({ path: path.join(FOLDER, `${name}-${colorScheme}.png`), fullPage: true, scale: "css" });
    }
  });
}
