import { useSyncExternalStore } from "react";

const neverChanges = () => () => {};

/** The query of the address. Null in the first render, because the page is built without an address. */
export function useSearch(): string | null {
  return useSyncExternalStore(neverChanges, () => location.search, () => null);
}
