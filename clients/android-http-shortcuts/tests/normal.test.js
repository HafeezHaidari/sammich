// Normal runs, choosing, amounts and cancelling.
"use strict"

const assert = require("node:assert/strict")
const { test } = require("node:test")
const h = require("./helpers.js")

const HEADERS = { Accept: "application/json", Authorization: `Bearer ${h.TOKEN}` }

test("logging a product sends one search and one meal, and shows what is left", () => {
  const result = h.logProduct()
  assert.equal(result.requests.length, 2)
  const [search, meal] = result.requests
  assert.deepEqual(search, {
    url: `${h.ADDRESS}/api/v1/products?limit=20`,
    method: "GET",
    headers: HEADERS,
    body: undefined,
    followRedirects: false,
  })
  assert.equal(meal.url, `${h.ADDRESS}/api/v1/meals`)
  assert.equal(meal.method, "POST")
  assert.equal(meal.followRedirects, false)
  assert.deepEqual(meal.headers, { ...HEADERS, "Content-Type": "application/json" })
  const { idempotencyKey, ...others } = JSON.parse(meal.body)
  assert.match(idempotencyKey, /^[0-9a-f-]{36}$/)
  assert.deepEqual(others, { items: [{ productId: h.ID, amount: 250, unit: "BASE" }] })
  assert.deepEqual(result.questions, [{ message: "How many g of Skyr Natur?", prefill: "250" }])
  assert.equal(h.shown(result), `Logged\n${h.NORMAL_TEXT}`)
})

test("a fixed meal sends one request with all products, and asks nothing", () => {
  const result = h.fixedMeal()
  assert.equal(result.requests.length, 1)
  assert.deepEqual(h.bodyOf(result).items, [
    { productId: h.ID, amount: 250, unit: "BASE" },
    { productId: h.OTHER_ID, amount: 50, unit: "BASE" },
  ])
  assert.equal(result.questions.length + result.selections.length, 0)
  assert.equal(h.shown(result), `Logged\n${h.NORMAL_TEXT}`)
})

test("today sends one request that changes nothing", () => {
  const result = h.today()
  assert.deepEqual(result.requests.map(({ method, url }) => `${method} ${url}`), [`GET ${h.ADDRESS}/api/v1/summary/today`])
  assert.equal(h.shown(result), `Today\n${h.NORMAL_TEXT}`)
})

test("the ID of a product is copied, and nothing is logged", () => {
  const result = h.productId({ answers: [1] })
  assert.deepEqual(result.clipboard, [h.OTHER_ID])
  assert.equal(h.posts(result).length, 0)
})

test("products keep their order, and two with the same name stay apart", () => {
  const result = h.logProduct({ answers: [1, "30"] })
  assert.deepEqual(result.selections[0].labels, [
    "Skyr Natur (Example Dairy), last 250 g",
    "Skyr Natur (Other Dairy)",
    "Oat Drink, last 12.5 ml",
  ])
  assert.equal(result.questions[0].prefill, "", "never logged, so there is no suggestion")
  assert.equal(h.bodyOf(result).items[0].productId, h.OTHER_ID)
})

test("a product in ml asks for ml", () => {
  const result = h.logProduct({ answers: [2, "200"] })
  assert.deepEqual(result.questions, [{ message: "How many ml of Oat Drink?", prefill: "12.5" }])
  assert.deepEqual(h.bodyOf(result).items, [{ productId: h.DRINK_ID, amount: 200, unit: "BASE" }])
})

test("without products, nothing is asked or logged", () => {
  const respond = h.server({ products: h.json(200, { candidates: [] }) })
  for (const result of [h.logProduct({ respond, answers: [] }), h.productId({ respond, answers: [] })]) {
    assert.match(h.shown(result), /^No products\n/)
    assert.equal(result.requests.length, 1)
  }
})

for (const [name, answers] of [
  ["the choice", [h.CANCEL]],
  ["the amount", [0, h.CANCEL]],
  ["the amount after a wrong one", [0, "text", h.CANCEL]],
]) {
  test(`cancelling ${name} logs nothing and says nothing`, () => {
    const result = h.logProduct({ answers })
    assert.equal(h.posts(result).length, 0)
    assert.equal(result.dialogs.length, 0)
  })
}

test("cancelling the choice copies no ID", () => {
  const result = h.productId({ answers: [h.CANCEL] })
  assert.deepEqual([result.clipboard, result.dialogs], [[], []])
})

for (const [typed, amount] of [
  ["250", 250], ["1,5", 1.5], ["1.5", 1.5], [" 250 ", 250], ["0,01", 0.01], ["12.50", 12.5], ["0250", 250], ["10000", 10000],
]) {
  test(`the amount "${typed}" is sent as the number ${amount}`, () => {
    const result = h.logProduct({ answers: [0, typed] })
    assert.equal(h.bodyOf(result).items[0].amount, amount)
    assert.ok(h.posts(result)[0].body.includes(`"amount":${amount},`), "a number, not a text")
  })
}

for (const typed of [
  "1.234,5", "1,234.5", "1.234", "1,234", "1.000", "", " ", "0", "0,00", "text", "250 g", "-5", "+5", "1e3", "0x10", "250d",
  "1 000", "10000.01", "99999", "123456", ".5", "5.", "1,5,", "١٢", "Infinity", "NaN", "null",
]) {
  test(`the amount "${typed}" is refused with a reason, and asked again`, () => {
    const result = h.logProduct({ answers: [0, typed, "30"] })
    assert.equal(result.questions.length, 2)
    assert.match(result.questions[1].message, /^Enter a number from 0\.01 to 10000/)
    assert.match(result.questions[1].message, /without a separator for thousands/)
    assert.equal(result.questions[1].prefill, typed)
    assert.equal(h.bodyOf(result).items[0].amount, 30)
    assert.equal(h.posts(result).length, 1)
  })
}

for (const [name, changes, text] of [
  ["no targets", h.NO_TARGETS, h.NO_TARGETS_TEXT],
  ["over a target", h.OVER, h.OVER_TEXT],
  ["exactly at a target", { kcal: { consumed: 2200, target: 2200, remaining: 0, percent: 100 } }, h.NORMAL_TEXT.replace("750", "0")],
]) {
  test(`${name}: the values of the server are shown`, () => {
    const respond = h.server({ meal: h.logged({}, changes), today: h.json(200, h.day(changes)) })
    assert.equal(h.shown(h.logProduct({ respond })), `Logged\n${text}`)
    assert.equal(h.shown(h.fixedMeal({ respond })), `Logged\n${text}`)
    assert.equal(h.shown(h.today({ respond })), `Today\n${text}`)
  })
}

test("a possible duplicate is shown, together with what is left", () => {
  const respond = h.server({ meal: h.logged({ possibleDuplicateOf: h.ID }) })
  for (const result of [h.logProduct({ respond }), h.fixedMeal({ respond })]) {
    assert.match(h.shown(result), /^Logged twice\?\nYou logged the same less than 10 minutes ago\. This meal was stored too\./)
    assert.ok(h.shown(result).endsWith(h.NORMAL_TEXT))
    assert.equal(h.posts(result).length, 1)
  }
})

test("a repeated answer of the server, with 200, is a success", () => {
  const meal = { ...h.logged({ replayed: true }), status: 200 }
  assert.equal(h.shown(h.fixedMeal({ respond: h.server({ meal }) })), `Logged\n${h.NORMAL_TEXT}`)
})

for (const [name, from, to] of [
  ["the placeholders of the guide", h.ID, "PASTE THE FIRST ID HERE"],
  ["an amount as text", "amount: 250", 'amount: "250"'],
  ["a missing amount", ", amount: 250", ""],
  ["the amount 0", "amount: 250", "amount: 0"],
  ["a negative amount", "amount: 250", "amount: -1"],
  ["no lines", /\[[^]*\]/, "[]"],
]) {
  test(`a fixed meal with ${name} sends nothing`, () => {
    const source = h.FIXED_MEAL.replace(from, to)
    assert.notEqual(source, h.FIXED_MEAL)
    const result = h.fixedMeal({ source })
    assert.equal(result.requests.length, 0)
    assert.match(h.shown(result), /^Check the script\nNothing was logged\./)
  })
}

test("a fixed meal with a decimal comma is a mistake in the script, so nothing is sent", () => {
  assert.throws(
    () => h.fixedMeal({ source: h.FIXED_MEAL.replace("amount: 250", "amount: 1,5"), respond: () => assert.fail() }),
    { name: "SyntaxError" },
  )
})
