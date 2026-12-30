import { AxeBuilder } from "@axe-core/playwright";
import { expect, type Page } from "@playwright/test";

/** Checks what is on the screen in both modes, the size of all controls, and enlarged text. */
export async function checkAccessibility(page: Page): Promise<void> {
  for (const colorScheme of ["light", "dark"] as const) {
    await page.emulateMedia({ colorScheme });
    const { violations } = await new AxeBuilder({ page }).analyze();
    expect(violations, colorScheme).toEqual([]);
  }

  const small = await page.locator("button, a, select, input:not([hidden])").evaluateAll((controls) =>
    controls
      // Those of a form that is hidden while the dialog asks have no size.
      .filter((control) => !control.closest("[hidden]"))
      .map((control) => ({ text: control.textContent, box: control.getBoundingClientRect() }))
      .filter(({ box }) => box.width < 44 || box.height < 44)
      .map(({ text }) => text),
  );
  expect(small).toEqual([]);

  // All sizes are in rem, so this has the same effect as the text size in the browser's settings.
  await page.evaluate(() => {
    document.documentElement.style.fontSize = "200%";
  });
  // Every one-line input scrolls when its text is long, so they are left out.
  const cut = await page.evaluate(() =>
    [document.documentElement, ...document.querySelectorAll("body *:not(input)")]
      .filter((element) => element.clientWidth > 0 && element.scrollWidth > element.clientWidth + 1)
      .map((element) => `${element.tagName} ${element.textContent?.slice(0, 40)}`),
  );
  expect(cut).toEqual([]);
  // A dialog blocks everything behind it, so then only its own controls can be used.
  const dialog = page.getByRole("dialog");
  const controls = (await dialog.count()) > 0 ? dialog.locator("button, a, select") : page.locator("button, a, select");
  for (const control of await controls.all()) {
    if (await control.isVisible()) {
      await control.click({ trial: true });
    }
  }
}
