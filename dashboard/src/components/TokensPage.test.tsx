import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { ApiError, createToken, type CreatedToken, loadTokens } from "@/lib/api";
import { TokensPage } from "./TokensPage";

vi.mock("@/lib/api", async (original) => ({
  ...(await original<typeof import("@/lib/api")>()),
  loadTokens: vi.fn(),
  createToken: vi.fn(),
}));

const load = vi.mocked(loadTokens);
const create = vi.mocked(createToken);
const VALUE = "example value of a token";
const CREATED: CreatedToken = {
  token: VALUE,
  accessToken: {
    id: "example",
    kind: "WIDGET",
    label: "Example",
    createdAt: "2026-12-29T18:42:00Z",
    lastUsedAt: null,
    expiresAt: null,
  },
};

beforeEach(() => {
  load.mockResolvedValue([]);
  // Not part of jsdom.
  HTMLDialogElement.prototype.showModal = function () {
    this.open = true;
  };
  HTMLDialogElement.prototype.close = function () {
    this.open = false;
  };
});
afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

async function start() {
  const onUnauthorized = vi.fn();
  render(<TokensPage focusHeading={false} onUnauthorized={onUnauthorized} onLoggedOut={vi.fn()} />);
  const field = await screen.findByLabelText<HTMLInputElement>("Label");
  fireEvent.change(field, { target: { value: "Example" } });
  field.focus();
  return { field, onUnauthorized };
}

/** Like a held key: it goes to whatever has the focus, also between an answer and the next render. */
async function holdEnter() {
  await act(async () => {
    for (let press = 0; press < 20; press++) {
      const { activeElement } = document;
      if (activeElement instanceof HTMLInputElement) {
        fireEvent.submit(activeElement.form!);
      } else if (activeElement instanceof HTMLButtonElement) {
        fireEvent.click(activeElement);
      }
      await Promise.resolve();
    }
  });
}

it("a held Enter creates one token", async () => {
  create.mockResolvedValue(CREATED);
  const { field } = await start();
  await holdEnter();
  expect(create).toHaveBeenCalledExactlyOnceWith("WIDGET", "Example");
  expect(screen.queryByText(VALUE)).not.toBeNull();
  expect(field.value).toBe("");
});

it.each(["unreachable", "server"] as const)("a held Enter does not repeat an attempt without a clear answer: %s", async (kind) => {
  create.mockRejectedValue(new ApiError(kind));
  const { field } = await start();
  await holdEnter();
  expect(create).toHaveBeenCalledTimes(1);
  expect(load).toHaveBeenCalledTimes(2);
  expect(document.activeElement?.textContent).toContain("may have been created that nobody has seen");
  expect(field.value).toBe("Example");
});

it("an ended session does not remove a token that is shown", async () => {
  create.mockResolvedValue(CREATED);
  const { onUnauthorized } = await start();
  load.mockRejectedValue(new ApiError("unauthorized", 401));
  await holdEnter();
  expect(load).toHaveBeenCalledTimes(2);
  expect(screen.queryByText(VALUE)).not.toBeNull();
  expect(onUnauthorized).not.toHaveBeenCalled();

  fireEvent.click(screen.getByText("Close"));
  expect(screen.queryByText(VALUE)).toBeNull();
  expect(onUnauthorized).toHaveBeenCalledExactlyOnceWith(true);
});

it("leaving the page removes the token, also if the browser keeps the page", async () => {
  create.mockResolvedValue(CREATED);
  await start();
  await holdEnter();
  window.dispatchEvent(new Event("pagehide"));
  expect(screen.queryByText(VALUE)).toBeNull();
});
