import { randomBytes } from "node:crypto";
import { test as base, expect, type APIRequestContext, type Page, type Request } from "@playwright/test";
import type { Day } from "../src/lib/api";
import { ADDRESS_HEADER, BASE_URL, ownerPassword, sql } from "./stack";

export { expect };

interface Item {
  name: string;
  kcal: number;
  protein: number;
  carbs: number;
  fat: number;
  time: string;
  /** In g or ml. Without it, the entry is an estimate. */
  amount?: number;
  basis?: "G" | "ML";
}

interface Targets {
  kcal?: number;
  protein?: number;
  carbs?: number;
  fat?: number;
}

/** The API with a session of its own, to prepare data and to compare with. */
export class Api {
  private constructor(private readonly context: APIRequestContext) {}

  static async logIn(context: APIRequestContext): Promise<Api> {
    const response = await context.post("/api/v1/auth/login", { data: { password: ownerPassword() } });
    expect(response.status()).toBe(200);
    return new Api(context);
  }

  async today(): Promise<Day> {
    const { date } = await this.get("/summary/today");
    return this.get(`/days/${date}`);
  }

  async setTargets(targets: Targets): Promise<void> {
    expect((await this.context.put("/api/v1/targets", { data: targets })).status()).toBe(200);
  }

  async log(...items: Item[]): Promise<void> {
    const { date } = await this.get("/summary/today");
    for (const { name, time, amount, basis = "G", ...values } of items) {
      let item: object = { estimate: { description: name, ...values } };
      if (amount !== undefined) {
        const product = await this.context.post("/api/v1/products", { data: { name, basis, ...values } });
        expect(product.status()).toBe(201);
        item = { productId: (await product.json()).product.id, amount };
      }
      const meal = await this.context.post("/api/v1/meals", {
        data: { idempotencyKey: randomBytes(8).toString("hex"), eatenAt: `${date}T${time}`, items: [item] },
      });
      expect(meal.status()).toBe(201);
    }
  }

  private async get(path: string) {
    const response = await this.context.get(`/api/v1${path}`);
    expect(response.status()).toBe(200);
    return response.json();
  }
}

/** Invented. Values of products are per 100 g or ml. */
export const FULL_DAY: Item[] = [
  { name: "Example Skyr", kcal: 63, protein: 11, carbs: 4, fat: 0.2, time: "07:15", amount: 250 },
  { name: "Example Oat Drink", kcal: 46, protein: 1, carbs: 6.7, fat: 1.5, time: "07:15", amount: 187.5, basis: "ML" },
  { name: "Banana", kcal: 105, protein: 1.3, carbs: 27, fat: 0.4, time: "10:30" },
  { name: "Example Lentil Soup", kcal: 88, protein: 5.4, carbs: 11.2, fat: 2.1, time: "12:45", amount: 400 },
  { name: "Slice of birthday cake at the office", kcal: 410, protein: 5.5, carbs: 52, fat: 20.3, time: "15:00" },
];

export const TARGETS = { kcal: 2200, protein: 150, carbs: 240, fat: 70 };

export const test = base.extend<{ api: Api; address: string; apiRequests: Request[] }>({
  /** An IPv6 network of the range for documentation. */
  address: async ({}, provide) => {
    const [first, second] = [randomBytes(2), randomBytes(2)].map((part) => part.toString("hex"));
    await provide(`2001:db8:${first}:${second}::1`);
  },
  extraHTTPHeaders: async ({ address }, provide) => {
    await provide({ [ADDRESS_HEADER]: address });
  },
  api: async ({ playwright }, provide) => {
    sql("TRUNCATE meal_entry, meal_log, product, targets, access_token");
    const context = await playwright.request.newContext({
      baseURL: BASE_URL,
      ignoreHTTPSErrors: true,
      extraHTTPHeaders: { "X-Requested-With": "sammich" },
    });
    await provide(await Api.logIn(context));
    await context.dispose();
  },
  /** All requests of the page to the API so far. */
  apiRequests: async ({ page }, provide) => {
    const requests: Request[] = [];
    page.on("request", (request) => {
      if (new URL(request.url()).pathname.startsWith("/api/")) {
        requests.push(request);
      }
    });
    await provide(requests);
  },
});

export async function submitPassword(page: Page, password: string): Promise<void> {
  await page.getByLabel("Owner password").fill(password);
  await page.getByRole("button", { name: "Log in" }).click();
}

/** Opens the dashboard, logs in and waits for the day. */
export async function openToday(page: Page): Promise<void> {
  await page.goto("/");
  await submitPassword(page, ownerPassword());
  await expect(page.getByText("As of")).toBeVisible();
}

/** What the browser does when the user leaves the tab and comes back. Playwright cannot hide a tab itself. */
export async function returnToTab(page: Page): Promise<void> {
  await page.evaluate(() => {
    for (const state of ["hidden", "visible"]) {
      Object.defineProperty(document, "visibilityState", { value: state, configurable: true });
      document.dispatchEvent(new Event("visibilitychange"));
    }
  });
}

/** Ends all sessions on the server. The browser keeps its cookie. */
export function endSessions(): void {
  sql("UPDATE access_token SET revoked_at = now()");
}

/** While the action runs, every query for a day fails, so the server answers with a real error 500. */
export async function withServerError(action: () => Promise<void>): Promise<void> {
  sql("ALTER TABLE meal_entry RENAME TO meal_entry_away");
  try {
    await action();
  } finally {
    sql("ALTER TABLE meal_entry_away RENAME TO meal_entry");
  }
}

/** Fails until the address of the page is blocked, without using the form. */
export async function blockAddress(page: Page): Promise<void> {
  for (let attempt = 0; attempt < 10; attempt++) {
    const response = await page.request.post("/api/v1/auth/login", { data: { password: "wrong example" } });
    expect(response.status()).toBe(401);
  }
}
