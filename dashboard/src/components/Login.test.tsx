import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { Login } from "./Login";

const fetchMock = vi.fn<typeof fetch>();

beforeEach(() => vi.stubGlobal("fetch", fetchMock));
afterEach(() => {
  cleanup();
  fetchMock.mockReset();
  vi.unstubAllGlobals();
});

it("hides the password again when the form is sent, before the answer arrives", async () => {
  fetchMock.mockReturnValue(new Promise(() => {}));
  render(<Login note={null} onLoggedIn={() => {}} />);
  const field = screen.getByLabelText<HTMLInputElement>("Owner password");
  fireEvent.change(field, { target: { value: "example password" } });
  fireEvent.click(screen.getByRole("button", { name: "Show password" }));
  expect(field.type).toBe("text");

  await act(async () => void fireEvent.submit(field.closest("form")!));
  expect(fetchMock).toHaveBeenCalledOnce();
  expect(field.type).toBe("password");
  expect(field.value).toBe("example password");
  expect(screen.queryByRole("button", { name: "Hide password" })).toBeNull();
});
