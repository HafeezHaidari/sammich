// The shortcuts for the iPhone are built by hand from docs/guides/quick-logging.md. These tests read the texts and
// patterns of the guide, so that nobody copies something that the server refuses. They do not test the app Shortcuts.
"use strict"

const assert = require("node:assert/strict")
const { readFileSync } = require("node:fs")
const { join } = require("node:path")
const { test } = require("node:test")

const guide = readFileSync(join(__dirname, "../../../docs/guides/quick-logging.md"), "utf8")
const iphone = guide.slice(guide.indexOf("\n## iPhone"), guide.indexOf("\n## Android"))
const blocks = (language) => [...iphone.matchAll(new RegExp("```" + language + "\\n([^]*?)```", "g"))].map(([, text]) => text)

const [errorTexts, meal, fixedMeal] = blocks("json")
const pattern = new RegExp(blocks("text")[0].trim())
const ID = "c0a4d6de-91a7-4f0b-8a44-5a3f6c1b7d20"
// Format Date with yyyyMMddHHmmssSSS, a hyphen, and a random number with six digits.
const KEY = "20261229184200123-483920"

/** Steps 27 and 28: the amount as it is put into the meal, or null if the shortcut stops. */
function amountOf(typed) {
  const replaced = typed.replaceAll(",", ".")
  return pattern.test(replaced) ? replaced : null
}

const fill = (template, amount) => template.replace("KEY", KEY).replace("AMOUNT", amount).replace(/(FIRST |SECOND )?ID"/g, `${ID}"`)

for (const [typed, amount] of [["250", 250], ["1,5", 1.5], ["1.5", 1.5], ["0,01", 0.01], ["12.50", 12.5], ["10000", 10000]]) {
  test(`the amount "${typed}" becomes the number ${amount}`, () => {
    assert.deepEqual(JSON.parse(fill(meal, amountOf(typed))), { idempotencyKey: KEY, items: [{ productId: ID, amount }] })
  })
}

for (const typed of [
  "1.234,5", "1,234.5", "1.234", "1,234", "1.000", "", " ", "text", "250 g", "-5", "1e3", "0x10", "1 000", "0250", ".5", "5.",
  "123456", "1.5\n", '250}, {"productId": "x"',
]) {
  test(`the amount ${JSON.stringify(typed)} stops the shortcut`, () => {
    // In Shortcuts, $ also matches before a line break at the end. The question allows only one line.
    assert.equal(amountOf(typed), null)
  })
}

test("the fixed meal is valid, with numbers as amounts and a key of the right length", () => {
  const value = JSON.parse(fill(fixedMeal))
  assert.deepEqual(Object.keys(value), ["idempotencyKey", "items"])
  assert.ok(value.idempotencyKey.length >= 8 && value.idempotencyKey.length <= 100)
  assert.deepEqual(value.items, [{ productId: ID, amount: 250 }, { productId: ID, amount: 1.5 }])
})

test("there is a text for every error that a shortcut can cause", () => {
  const texts = JSON.parse(errorTexts)
  assert.deepEqual(Object.keys(texts), ["UNAUTHORIZED", "FORBIDDEN", "RATE_LIMITED", "VALIDATION_FAILED", "INTERNAL_ERROR"])
  for (const [code, text] of Object.entries(texts)) {
    assert.match(text, code === "INTERNAL_ERROR" ? /may have been stored/ : /Nothing was logged/)
  }
})

test("a negative value becomes 'over', all others stay", () => {
  const [, find, replacement] = iphone.match(/\| Replace Text \| Replace `(-[^`]+)` with `([^`]+)`/)
  const lines = "kcal: -50 left\nprotein: -0.5 left\ncarbs: 160 eaten\nfat: 21.8 left"
  assert.equal(lines.replace(new RegExp(find, "g"), replacement), "kcal: 50 over\nprotein: 0.5 over\ncarbs: 160 eaten\nfat: 21.8 left")
})

test("the pattern in the table is the one to copy, and the steps have no gaps", () => {
  assert.ok(iphone.includes(`Match \`${pattern.source.replace("|", "\\|")}\` in [27]`))
  const steps = [...iphone.matchAll(/^\| (\d+) \|/gm)].map(([, step]) => Number(step))
  assert.deepEqual(steps, [...Array(24).keys()].map((i) => i + 1).concat([...Array(35).keys()].map((i) => i + 23)))
})

test("the guide has no real address, token or ID", () => {
  assert.doesNotMatch(guide, /sammich_[A-Za-z0-9_-]{20,}/)
  assert.doesNotMatch(guide, /[0-9a-f]{8}-[0-9a-f]{4}-/)
  const hosts = [...guide.matchAll(/https:\/\/([^/\s)`]+)/g)].map(([, host]) => host)
  assert.deepEqual([...new Set(hosts)].sort(), ["github.com", "http-shortcuts.rmy.ch", "sammich.example.com"])
})
