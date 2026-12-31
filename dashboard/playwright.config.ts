import { defineConfig, devices } from "@playwright/test";
import { BASE_URL } from "./e2e/stack";

const viewports = {
  small: { width: 375, height: 667 },
  large: { width: 412, height: 915 },
  desktop: { width: 1280, height: 800 },
};
const browsers = { chromium: devices["Desktop Chrome"], webkit: devices["Desktop Safari"] };

const tests = Object.entries(browsers).flatMap(([browser, device]) =>
  Object.entries(viewports).map(([size, viewport]) => ({
    name: `${browser}-${size}`,
    testIgnore: "screenshots.spec.ts",
    use: { ...device, viewport, deviceScaleFactor: 1, isMobile: false, hasTouch: size !== "desktop" },
  })),
);

export default defineConfig({
  testDir: "e2e",
  outputDir: "test-results",
  globalSetup: "./e2e/setup.ts",
  forbidOnly: true,
  retries: 0,
  // All tests share one server with one user.
  workers: 1,
  reporter: [["list"]],
  use: {
    baseURL: BASE_URL,
    // The certificate of e2e/proxy.ts is made for each run.
    ignoreHTTPSErrors: true,
    // Playwright does not see requests that a service worker answers. Only offline.spec.ts lets it work.
    serviceWorkers: "block",
    locale: "en-US",
    timezoneId: "Europe/Berlin",
    // Traces and screenshots of failures stay off: they could contain the password of the test.
    trace: "off",
  },
  projects: process.env.SCREENSHOTS
    ? [viewports.small, viewports.desktop].map((viewport) => ({
        name: `screenshots-${viewport.width}`,
        testMatch: "screenshots.spec.ts",
        use: { ...browsers.chromium, viewport, deviceScaleFactor: 2 },
      }))
    : tests,
});
