import { expect, it } from "vitest";
import { connectionRequestId } from "./connectionRequest";

const ID = "f4bc8fc7-d7f2-4c7f-964d-79961efe6c3a";

it("finds the ID", () => {
  expect(connectionRequestId(`?request=${ID}`)).toBe(ID);
  expect(connectionRequestId(`?other=1&request=${ID.toUpperCase()}`)).toBe(ID.toUpperCase());
});

it.each([
  "",
  "?",
  "?request",
  "?request=",
  "?Request=" + ID,
  `?request=${ID}&request=${ID}`,
  `?request=${ID}&request=`,
  `?request=${ID}&%72equest=${ID}`,
  "?request=1-1-1-1-1",
  `?request=${ID}0`,
  `?request=${ID}/`,
  `?request=${ID}%0A`,
  `?request=%20${ID}`,
  `?request={${ID}}`,
  `?request=../tokens/${ID}`,
  `?request=..%2Ftokens%2F${ID}`,
  `?request=%2e%2e%2ftokens%2f${ID}`,
  `?request=%252e%252e%252ftokens%252f${ID}`,
  `?request=..\\tokens\\${ID}`,
  `?request=${ID}%2F..%2F..%2Ftokens`,
  `?request=${ID}?x=1`,
  `?request=${ID}%23`,
])("refuses %s", (search) => {
  expect(connectionRequestId(search)).toBeNull();
});
