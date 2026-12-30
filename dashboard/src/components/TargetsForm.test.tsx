import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import type { SavedTargets } from "@/lib/api";
import { TargetsForm } from "./TargetsForm";

afterEach(cleanup);

it("sends nothing between the answer and the next render", async () => {
  const targets = { effectiveFrom: "2026-12-29", kcal: null, protein: 150, carbs: null, fat: null };
  const onSave = vi.fn(async (): Promise<SavedTargets> => ({ targets, warnings: [] }));
  render(<TargetsForm targets={{ current: null, upcoming: [] }} onSave={onSave} />);
  const field = screen.getByLabelText("Protein in g");
  fireEvent.change(field, { target: { value: "150" } });

  // React renders only at the end of "act", like a browser that handles a repeated Enter first.
  await act(async () => {
    for (let press = 0; press < 20; press++) {
      fireEvent.submit(field.closest("form")!);
      await Promise.resolve();
    }
  });

  expect(onSave).toHaveBeenCalledTimes(1);
  expect(screen.getByRole("status").textContent).toContain("The targets were saved.");
});
