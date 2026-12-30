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

it("compares only with targets that are up to date, also if the same value is pasted", async () => {
  const current = { effectiveFrom: "2026-12-29", kcal: null, protein: 150, carbs: null, fat: null };
  const targets = { current, upcoming: [] };
  const onSave = vi.fn(async (): Promise<SavedTargets> => ({ targets: current, warnings: [] }));
  const { rerender } = render(<TargetsForm targets={targets} isUpToDate onSave={onSave} />);
  const field = screen.getByLabelText("Protein in g");
  const submit = () => act(async () => void fireEvent.submit(field.closest("form")!));

  fireEvent.input(field, { target: { value: "150" } });
  await submit();
  expect(screen.getByRole("status").textContent).toBe("Nothing was changed.");
  expect(onSave).not.toHaveBeenCalled();

  rerender(<TargetsForm targets={targets} isUpToDate={false} onSave={onSave} />);
  await submit();
  expect(onSave).toHaveBeenCalledExactlyOnceWith({ kcal: null, protein: 150, carbs: null, fat: null });
  expect(screen.getByRole("status").textContent).not.toContain("Nothing was changed.");
});

it("sends no old targets that nobody has edited", async () => {
  const current = { effectiveFrom: "2026-12-29", kcal: null, protein: 150, carbs: null, fat: null };
  const onSave = vi.fn();
  render(<TargetsForm targets={{ current, upcoming: [] }} isUpToDate={false} onSave={onSave} />);
  await act(async () => void fireEvent.submit(screen.getByLabelText("Protein in g").closest("form")!));
  expect(onSave).not.toHaveBeenCalled();
  expect(screen.getByRole("status").textContent).toBe("You have not edited anything, so nothing was sent.");
});
