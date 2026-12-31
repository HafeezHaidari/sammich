import { cleanup, render } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { ApiError } from "@/lib/api";
import { ErrorMessage } from "./ErrorMessage";

afterEach(cleanup);

it.each([
  [500, "The server has a problem."],
  [502, "Sammich cannot be reached."],
  [503, "Sammich cannot be reached."],
  [504, "Sammich cannot be reached."],
])("a %i says: %s", (status, text) => {
  const { container } = render(<ErrorMessage error={new ApiError("server", status)} />);
  expect(container.textContent).toContain(text);
});
