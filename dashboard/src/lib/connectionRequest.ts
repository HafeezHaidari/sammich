/** The server also reads other texts as an ID, and a path such as "../tokens/…" would lead to another endpoint. */
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** The ID of the request in the address of the page, or null if there is not exactly one that can be valid. */
export function connectionRequestId(search: string): string | null {
  const ids = new URLSearchParams(search).getAll("request");
  return ids.length === 1 && UUID.test(ids[0]!) ? ids[0]! : null;
}
