import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { Energy, Macro } from "./Nutrients";

afterEach(cleanup);

const text = (element: Element) => element.textContent?.replace(/\s+/g, " ");

describe("with a target", () => {
  it("shows what is left, and the percentage of the API as a bar", () => {
    const { container } = render(<Energy kcal={{ consumed: 1450, target: 2200, remaining: 750, percent: 66 }} />);
    expect(text(container)).toBe("750 kcal left1,450 of 2,200 kcal eaten");
    expect(screen.getByRole("progressbar", { name: "Energy" })).toHaveProperty("value", 66);
  });

  it("says that it is over, with a full bar and the real percentage as its text", () => {
    const { container } = render(
      <Macro name="Protein" value={{ consumed: 162.5, target: 150, remaining: -12.5, percent: 108 }} />,
    );
    expect(text(container)).toBe("Protein12.5 g over162.5 of 150 g eaten");
    expect(container.querySelector("svg")).not.toBeNull();
    const bar = screen.getByRole("progressbar", { name: "Protein" });
    expect(bar).toHaveProperty("value", 100);
    expect(bar.getAttribute("aria-valuetext")).toBe("108%");
  });

  it("is not over when nothing is left", () => {
    const { container } = render(<Energy kcal={{ consumed: 2200, target: 2200, remaining: 0, percent: 100 }} />);
    expect(text(container)).toContain("0 kcal left");
    expect(container.querySelector("svg")).toBeNull();
  });
});

it("shows only what was eaten without a target", () => {
  const { container } = render(<Macro name="Fat" value={{ consumed: 48.2, target: null, remaining: null, percent: null }} />);
  expect(text(container)).toBe("Fat48.2 g eaten");
  expect(screen.queryByRole("progressbar")).toBeNull();
});
