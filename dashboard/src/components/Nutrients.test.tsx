import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { Progress } from "@/lib/api";
import { DailyStack, Macro } from "./Nutrients";

afterEach(cleanup);

const text = (element: Element) => element.textContent?.replace(/\s+/g, " ");

const NOTHING: Progress = { consumed: 0, target: null, remaining: null, percent: null };

/** Shows the card with only a value for the energy, and returns the part next to the macronutrients. */
function renderEnergy(kcal: Progress) {
  const { container } = render(<DailyStack day={{ kcal, protein: NOTHING, carbs: NOTHING, fat: NOTHING }} />);
  return { header: container.querySelector("header")!, energy: screen.getByLabelText("Macronutrients").previousElementSibling! };
}

const ring = () => screen.getByRole("progressbar", { name: "Energy" });
/** How much of the ring is filled, as "of 100". Null if nothing is drawn. */
const filled = () => ring().querySelector("[pathLength='100']")?.getAttribute("stroke-dasharray") ?? null;

describe("with a target", () => {
  it("shows what is left, and the percentage of the API as a ring", () => {
    const { header, energy } = renderEnergy({ consumed: 1450, target: 2200, remaining: 750, percent: 66 });
    expect(text(header)).toBe("Daily stack1,450 of 2,200 kcal eaten66% used");
    expect(text(energy)).toBe("750 kcal left");
    expect(ring().getAttribute("aria-valuenow")).toBe("66");
    expect(ring().getAttribute("aria-valuetext")).toBe("66%");
    expect(filled()).toBe("66 100");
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
    const { energy } = renderEnergy({ consumed: 2200, target: 2200, remaining: 0, percent: 100 });
    expect(text(energy)).toBe("0 kcal left");
    expect(energy.querySelector("p svg")).toBeNull();
    expect(filled()).toBe("100 100");
  });

  it("draws nothing at 0%", () => {
    const { energy } = renderEnergy({ consumed: 0, target: 2200, remaining: 2200, percent: 0 });
    expect(text(energy)).toBe("2,200 kcal left");
    expect(ring().getAttribute("aria-valuenow")).toBe("0");
    expect(ring().getAttribute("aria-valuetext")).toBe("0%");
    expect(filled()).toBeNull();
  });

  it("fills the ring once at 250%, and says so in words with an icon", () => {
    const { header, energy } = renderEnergy({ consumed: 5000, target: 2000, remaining: -3000, percent: 250 });
    expect(text(header)).toContain("250%");
    expect(text(energy)).toBe("3,000 kcal over");
    expect(energy.querySelectorAll("p svg")).toHaveLength(1);
    expect(ring().getAttribute("aria-valuenow")).toBe("100");
    expect(ring().getAttribute("aria-valuetext")).toBe("250%");
    expect(filled()).toBe("100 100");
  });
});

describe("without a target", () => {
  it("shows only what was eaten", () => {
    const { container } = render(
      <Macro name="Fat" value={{ consumed: 48.2, target: null, remaining: null, percent: null }} />,
    );
    expect(text(container)).toBe("Fat48.2 g eaten");
    expect(screen.queryByRole("progressbar")).toBeNull();
  });

  it("shows no ring and no percentage", () => {
    const { header, energy } = renderEnergy({ consumed: 1111, target: null, remaining: null, percent: null });
    expect(text(header)).toBe("Daily stack");
    expect(text(energy)).toBe("1,111 kcal eaten");
    expect(screen.queryByRole("progressbar")).toBeNull();
  });
});
