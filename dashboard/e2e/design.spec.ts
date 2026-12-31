import type { Page } from "@playwright/test";
import { checkAccessibility } from "./accessibility";
import {
  addDays,
  type Api,
  dailyStack,
  difficultDay,
  expect,
  FULL_DAY,
  logWeek,
  openConnect,
  openEntry,
  openHistory,
  openTargets,
  openToday,
  openTokens,
  submitPassword,
  tabKey,
  TARGETS,
  test,
} from "./fixtures";
import { ownerPassword } from "./stack";

const passwordField = (page: Page) => page.getByLabel("Owner password");

const enlargeText = (page: Page) =>
  page.evaluate(() => {
    document.documentElement.style.fontSize = "200%";
  });

test.describe("navigation at the bottom", () => {
  test.use({ viewport: { width: 375, height: 667 } });

  /**
   * Where the focus is, and whether it can be seen. Null if no control has it. WebKit scrolls to a control only after it
   * got the focus, usually within a few milliseconds, so this waits up to half a second for it.
   */
  function focused(page: Page) {
    return page.evaluate(async () => {
      const element = document.activeElement;
      if (!element || element === document.body) {
        return null;
      }
      const nav = document.querySelector("nav")!;
      const isInNav = nav.contains(element);
      const isVisible = () => {
        const box = element.getBoundingClientRect();
        const end = isInNav ? innerHeight : nav.getBoundingClientRect().top;
        const top = document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2);
        // One pixel of tolerance, because browsers scroll to whole pixels.
        return box.top >= -1 && box.bottom <= end + 1 && top !== null && element.contains(top);
      };
      const start = performance.now();
      while (!isVisible() && performance.now() - start < 500) {
        await new Promise((resolve) => setTimeout(resolve, 10));
      }
      return {
        name: `${element.tagName} ${element.id} ${element.getAttribute("name")} ${element.textContent?.slice(0, 30)}`,
        isInNav,
        isVisible: isVisible(),
      };
    });
  }

  /** Presses the key until the focus has left the page or is back at the start. */
  async function walk(page: Page, key: string): Promise<{ covered: string[]; content: number }> {
    const covered = new Set<string>();
    const seen = new Set<string>();
    let content = 0;
    for (let i = 0; i < 90; i++) {
      await page.keyboard.press(key);
      const now = await focused(page);
      if (now === null) {
        break;
      }
      if (!now.isVisible) {
        covered.add(now.name);
      }
      if (!now.isInNav) {
        content++;
      }
      seen.add(now.name);
    }
    return { covered: [...covered], content };
  }

  for (const [name, open, prepare] of [
    ["today screen", openToday, async (api) => api.log(...difficultDay(20))],
    [
      "week of the history",
      async (page) => {
        await openHistory(page);
        await page.getByRole("link", { name: "Previous week" }).click();
        await expect(page.getByRole("link", { name: "Next week" })).toBeVisible();
      },
      logWeek,
    ],
    [
      "day of the history",
      async (page) => openHistory(page, "?date=2026-03-11"),
      async (api) => api.logOn("2026-03-11", ...difficultDay(8)),
    ],
    [
      "targets page",
      openTargets,
      async (api) => {
        const { date } = await api.today();
        await api.setTargets(TARGETS);
        for (let days = 1; days <= 6; days++) {
          await api.setTargets({ ...TARGETS, effectiveFrom: addDays(date, days) });
        }
      },
    ],
    [
      "tokens page",
      openTokens,
      async (api) => {
        for (let number = 1; number <= 18; number++) {
          await api.createToken("WIDGET", `Example ${number}`);
        }
      },
    ],
  ] as [string, (page: Page) => Promise<void>, (api: Api) => Promise<unknown>][]) {
    for (const size of ["100%", "200%"]) {
      test(`never covers a control with the focus or the end of the ${name} with ${size} text`, async ({
        page,
        api,
        browserName,
      }) => {
        test.setTimeout(90_000);
        await prepare(api);
        await open(page);
        if (size === "200%") {
          await enlargeText(page);
        }
        const tab = tabKey(browserName);
        const forwards = await walk(page, tab);
        expect(forwards.covered).toEqual([]);
        expect(forwards.content).toBeGreaterThan(6);
        await page.getByRole("heading", { level: 1 }).focus();
        await page.evaluate(() => scrollTo(0, document.documentElement.scrollHeight));
        const backwards = await walk(page, `Shift+${tab}`);
        expect(backwards.covered).toEqual([]);

        await page.evaluate(() => scrollTo(0, document.documentElement.scrollHeight));
        const [end, start] = await page.evaluate(() => [
          document.querySelector("main")!.lastElementChild!.getBoundingClientRect().bottom,
          document.querySelector("nav")!.getBoundingClientRect().top,
        ]);
        expect(end).toBeLessThanOrEqual(start!);
      });
    }
  }

  test("a font that arrives late does not push the control with the focus below the navigation", async ({
    page,
    api,
    browserName,
  }) => {
    await api.log(...difficultDay(4));
    let release = () => {};
    const held = new Promise<void>((resolve) => (release = resolve));
    await page.route("**/*.woff2", async (route) => {
      await held;
      await route.continue();
    });
    // The fonts that are shown first depend on the computer, and one of them can need as many lines as those of the page.
    // At twice their size, those of the page need more lines than any of them.
    await page.route("**/*.css", async (route) => {
      const response = await route.fetch();
      const body = (await response.text()).replaceAll("@font-face{", "@font-face{size-adjust:200%;");
      await route.fulfill({ response, body });
    });
    // The page has not loaded completely until the fonts are there.
    await page.goto("/", { waitUntil: "commit" });
    await submitPassword(page, ownerPassword());
    await expect(page.getByText("As of")).toBeVisible();
    const edit = page.getByRole("button", { name: "Edit" }).first();
    for (let i = 0; i < 9 && !(await edit.evaluate((button) => button === document.activeElement)); i++) {
      await page.keyboard.press(tabKey(browserName));
    }
    await expect(edit).toBeFocused();
    const top = () => edit.evaluate((button) => button.getBoundingClientRect().top + scrollY);
    const before = await top();
    release();
    await page.evaluate(() => document.fonts.ready.then(() => {}));
    // Proves that something has moved.
    expect(await top()).toBeGreaterThan(before + 20);
    expect(await focused(page)).toMatchObject({ isVisible: true });
  });

  test("respects the safe areas of the iPhone", async ({ page, api, browserName }) => {
    test.skip(browserName !== "chromium", "Only Chromium can set safe areas in tests.");
    await api.log(...FULL_DAY);
    const session = await page.context().newCDPSession(page);
    await session.send("Emulation.setSafeAreaInsetsOverride" as never, {
      insets: { top: 59, bottom: 34, left: 0, right: 0 },
    } as never);
    await openToday(page);
    const nav = page.getByRole("navigation", { name: "Pages" });
    expect(await nav.boundingBox()).toMatchObject({ y: 667 - 34 - 56, height: 56 + 34 });
    for (const link of await nav.getByRole("link").all()) {
      const box = (await link.boundingBox())!;
      expect(box.y + box.height).toBeLessThanOrEqual(667 - 34);
    }
    expect((await page.getByRole("button", { name: "Log out" }).boundingBox())!.y).toBeGreaterThanOrEqual(59);
    await page.evaluate(() => scrollTo(0, document.documentElement.scrollHeight));
    const refresh = (await page.getByRole("button", { name: "Refresh" }).boundingBox())!;
    expect(refresh.y + refresh.height).toBeLessThanOrEqual(667 - 34 - 56);
  });
});

for (const locale of ["en-US", "de-DE", "fr-FR"]) {
  test.describe(`in ${locale}`, () => {
    test.use({ locale });

    test("long names and large numbers break no layout", async ({ page, api }) => {
      await api.setTargets({ kcal: 100_000, protein: 12_345.5, carbs: 1000, fat: 10_000 });
      await api.log(...difficultDay(8));
      await openToday(page);
      await page.evaluate(() => document.fonts.ready.then(() => {}));
      for (const [width, height] of [[320, 568], [375, 667], [1280, 800]] as const) {
        await page.setViewportSize({ width, height });
        const problems = await page.evaluate(() => {
          const found: string[] = [];
          for (const element of [document.documentElement, ...document.querySelectorAll("body *")]) {
            if (element.clientWidth > 0 && element.scrollWidth > element.clientWidth + 1) {
              found.push(`cut: ${element.tagName} ${element.textContent?.slice(0, 40)}`);
            }
          }
          const boxOf = (node: Node) => {
            const range = document.createRange();
            range.selectNodeContents(node);
            return range.getBoundingClientRect();
          };
          // The number stays between the inner edges of the ring.
          const ring = document.querySelector("svg[role=progressbar]")!;
          const inner = (ring.getBoundingClientRect().width * 90) / 110;
          const number = boxOf(ring.nextElementSibling!.firstElementChild!);
          if (number.width > inner) {
            found.push(`ring: ${number.width} > ${inner}`);
          }
          for (const item of document.querySelectorAll("main li")) {
            const name = boxOf(item.querySelector("bdi")!);
            const kcal = [...item.querySelectorAll("p")].find((p) => /^[\d.,\s]+kcal$/.test(p.textContent))!;
            const box = boxOf(kcal);
            if (box.height > Number.parseFloat(getComputedStyle(kcal).lineHeight) + 1) {
              found.push(`more than one line: ${kcal.textContent}`);
            }
            if (box.left < name.right && box.top < name.bottom) {
              found.push(`overlaps: ${kcal.textContent}`);
            }
          }
          return found;
        });
        expect(problems, `${width} px`).toEqual([]);
      }
    });
  });
}

test("nothing moves if the system asks for less motion", async ({ page, api }) => {
  await api.log(FULL_DAY[2]!);
  await openToday(page);
  const moving = () =>
    page.evaluate(() =>
      [...document.querySelectorAll("*")]
        .filter((element) => {
          const { animationName, transitionDuration } = getComputedStyle(element);
          return animationName !== "none" || /[1-9]/.test(transitionDuration);
        })
        .map((element) => element.tagName),
    );
  await openEntry(page, "Banana");
  // Proves that the check would notice something.
  expect(await moving()).toEqual(expect.arrayContaining(["DIALOG", "BUTTON"]));
  await page.emulateMedia({ reducedMotion: "reduce" });
  expect(await moving()).toEqual([]);
});

test("everything stays readable without a blurred background", async ({ page, api }) => {
  await api.log(...FULL_DAY);
  await openToday(page);
  await page.evaluate(() => {
    for (const element of document.querySelectorAll<HTMLElement>("nav, header")) {
      element.style.setProperty("-webkit-backdrop-filter", "none");
      element.style.setProperty("backdrop-filter", "none");
    }
    scrollTo(0, 120);
  });
  await checkAccessibility(page);
});

for (const [name, open] of [
  ["login", (page: Page) => page.goto("/")],
  ["today screen", openToday],
  ["history", openHistory],
  ["targets page", openTargets],
  ["tokens page", openTokens],
  ["page for agreeing", openConnect],
  ["404 page", (page: Page) => page.goto("/unknown")],
] as const) {
  test(`fonts of the ${name} stay below 130 KB`, async ({ page, api }) => {
    await api.log(FULL_DAY[2]!);
    const fonts = new Map<string, Promise<Buffer>>();
    page.on("response", (response) => {
      if (response.request().resourceType() === "font") {
        fonts.set(response.url(), response.body());
      }
    });
    await open(page);
    await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
    await page.evaluate(() => document.fonts.ready.then(() => {}));
    expect(fonts.size).toBeGreaterThan(0);
    expect([...fonts.keys()].filter((url) => url.includes("latin_ext"))).toEqual([]);
    const total = (await Promise.all(fonts.values())).reduce((sum, { length }) => sum + length, 0);
    test.info().annotations.push({ type: "fonts", description: `${fonts.size} files, ${total} bytes` });
    expect(total).toBeLessThan(130_000);
  });
}

test("Latin Extended is loaded for a name that needs it", async ({ page, api }) => {
  const urls: string[] = [];
  page.on("request", (request) => urls.push(request.url()));
  await api.log({ ...FULL_DAY[2]!, name: "Żurek" });
  await openToday(page);
  await expect.poll(() => urls.filter((url) => url.includes("instrument_sans_latin_ext"))).toHaveLength(1);
});

test("text is visible before the fonts have arrived", async ({ page, api }) => {
  void api;
  // Only holds the requests back.
  await page.route("**/*.woff2", () => {});
  await page.goto("/", { waitUntil: "commit" });
  await expect(passwordField(page)).toBeVisible();
  // With "swap", browsers show the text in another font at once.
  expect(await page.evaluate(() => [...document.fonts].map(({ display }) => display))).toEqual(Array(6).fill("swap"));
  await submitPassword(page, ownerPassword());
  await expect(page.getByText("As of")).toBeVisible();
});

test("the picture is small and is loaded only for the login", async ({ page, api }) => {
  void api;
  const pictures: Promise<Buffer>[] = [];
  page.on("response", (response) => {
    if (response.url().endsWith(".webp")) {
      pictures.push(response.body());
    }
  });
  await openToday(page);
  expect(pictures).toHaveLength(1);
  expect((await pictures[0]!).length).toBeLessThan(60_000);
  for (const path of ["/", "/history", "/targets", "/tokens", "/unknown"]) {
    await page.goto(path);
    await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
    await page.waitForLoadState("networkidle");
  }
  expect(pictures).toHaveLength(1);
});

test("the login shows one picture, small on a phone and large next to the form", async ({ page, api }) => {
  void api;
  await page.goto("/");
  await expect(passwordField(page)).toBeVisible();
  const visible = page.locator("[class$=_tile], [class$=_picture]").filter({ visible: true });
  const claim = page.getByText("Stack your day in clean, balanced layers.");
  await page.setViewportSize({ width: 390, height: 844 });
  await expect(visible).toHaveCount(1);
  expect((await visible.boundingBox())!.width).toBe(80);
  await expect(claim).toBeHidden();
  await page.setViewportSize({ width: 1024, height: 768 });
  await expect(visible).toHaveCount(1);
  expect((await visible.boundingBox())!.width).toBeGreaterThan(300);
  await expect(claim).toBeVisible();
});

test("the button for the password keeps the focus, the text and the cursor", async ({ page, api, browserName }) => {
  void api;
  await page.goto("/");
  const field = passwordField(page);
  await expect(field).toBeFocused();
  await page.keyboard.type("example");
  await page.keyboard.press("ArrowLeft");

  await page.getByRole("button", { name: "Show password" }).click();
  await expect(field).toHaveAttribute("type", "text");
  await expect(field).toBeFocused();
  await page.keyboard.type("X");
  await expect(field).toHaveValue("examplXe");
  await page.getByRole("button", { name: "Hide password" }).click();
  await expect(field).toHaveAttribute("type", "password");
  await expect(field).toBeFocused();
  await page.keyboard.type("Y");
  await expect(field).toHaveValue("examplXYe");

  // With the keyboard, the button keeps the focus.
  await page.keyboard.press(tabKey(browserName));
  const show = page.getByRole("button", { name: "Show password" });
  await expect(show).toBeFocused();
  await page.keyboard.press("Space");
  const hide = page.getByRole("button", { name: "Hide password" });
  await expect(hide).toBeFocused();
  await expect(field).toHaveAttribute("name", "password");
  await expect(field).toHaveAttribute("autocomplete", "current-password");

  // Sending hides it, also if the password is wrong.
  await page.getByRole("button", { name: "Log in" }).click();
  await expect(page.getByText("The password is wrong.")).toBeVisible();
  await expect(field).toHaveAttribute("type", "password");
  await expect(field).toHaveValue("examplXYe");
  await expect(show).toBeVisible();
});

test("the ring and the bars have a name and a value", async ({ page, api }) => {
  await api.setTargets({ ...TARGETS, fat: 30 });
  await api.log(...FULL_DAY);
  await openToday(page);
  const day = await api.today();
  for (const [name, value] of [["Energy", day.kcal], ["Protein", day.protein], ["Carbs", day.carbs], ["Fat", day.fat]] as const) {
    const bar = dailyStack(page).getByRole("progressbar", { name, exact: true });
    await expect(bar).toHaveAttribute("aria-valuetext", `${value.percent}%`);
  }
  await expect(dailyStack(page)).toContainText("g over");
});

/*
 * Two problems that only an iPhone shows (Safari 18.6 and 26.3). The WebKit of Playwright is newer and has no text that
 * grows in landscape, so these tests look at the cause.
 */
test("the dialog is no grid, because Safari would stretch it to the whole screen", async ({ page, api }) => {
  await api.log(FULL_DAY[0]!);
  await openToday(page);
  const dialog = await openEntry(page, FULL_DAY[0]!.name);
  expect(await dialog.evaluate((element) => getComputedStyle(element).display)).toBe("flex");
});

test("the build keeps the rule that stops the iPhone from enlarging texts", async ({ page, api }) => {
  void api;
  await openToday(page);
  const styles = await page.evaluate(async () => {
    const links = [...document.querySelectorAll<HTMLLinkElement>('link[rel="stylesheet"]')];
    return Promise.all(links.map(async ({ href }) => (await fetch(href)).text()));
  });
  expect(styles.join("\n")).toMatch(/html\s*\{[^}]*-webkit-text-size-adjust:\s*100%/);
});
