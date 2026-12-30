import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { Dashboard } from "./Dashboard";

const fetchMock = vi.fn<typeof fetch>();

beforeEach(() => vi.stubGlobal("fetch", fetchMock));
afterEach(() => {
  cleanup();
  fetchMock.mockReset();
  vi.unstubAllGlobals();
});

it("explains when the browser does not keep the session", async () => {
  fetchMock.mockImplementation(async (url) =>
    String(url).endsWith("/auth/login") ? new Response("{}") : new Response(null, { status: 401 }),
  );
  await act(async () => render(<Dashboard />));
  const field = screen.getByLabelText("Owner password");
  expect(screen.queryByRole("status")).toBeNull();

  fireEvent.change(field, { target: { value: "example password" } });
  await act(async () => fireEvent.submit(field.closest("form")!));

  expect(screen.getByRole("status").textContent).toContain("this browser did not keep the login");
  expect(fetchMock).toHaveBeenCalledTimes(3);
});
