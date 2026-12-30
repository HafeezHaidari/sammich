// Every answer that is not the expected one.
"use strict"

const assert = require("node:assert/strict")
const { test } = require("node:test")
const h = require("./helpers.js")

const NOTHING = /Nothing was logged\./
const UNCLEAR = /The meal may have been stored\. Look at your dashboard before you tap again/

const invalid = h.json(400, {
  code: "VALIDATION_FAILED",
  detail: "The request is not valid.",
  errors: [{ field: "items[0].amount", message: "is required" }, { field: null, message: "An invented rule." }],
})

// name, answer, text, whether the meal may have been stored
const ANSWERS = [
  ["400", invalid, /^Not accepted\n[^]*items\[0\]\.amount: is required\nAn invented rule\./, false],
  ["400 without a list", h.failure(400, "VALIDATION_FAILED"), /^Not accepted\n[^]*Invented reason for 400\./, false],
  ["401", h.failure(401, "UNAUTHORIZED"), /^Token does not work\n[^]*kind SHORTCUT/, false],
  ["401 without JSON", { status: 401, body: "" }, /^Token does not work\n/, false],
  ["403", h.failure(403, "FORBIDDEN"), /^Token is not allowed\n[^]*kind SHORTCUT/, false],
  ["409", h.failure(409, "IDEMPOTENCY_CONFLICT"), /^Not accepted\n/, false],
  ["429", h.failure(429, "RATE_LIMITED", { "Retry-After": "600" }), /^Too many failed attempts\n[^]*Wait 10 minutes/, false],
  ["500", h.failure(500, "INTERNAL_ERROR"), /^Server error 500\n/, true],
  ["502 of a proxy", { status: 502, body: "<html>Bad gateway</html>" }, /^Server error 502\n/, true],
  ["404 of a proxy", { status: 404, body: "<html>Nothing here</html>" }, /^Server error 404\n/, true],
  ["a redirect", { status: 302, headers: { Location: "https://other.example.com/" } }, /^Server error 302\n/, true],
  ["200 that is not JSON", { status: 200, body: "<html>Hotel</html>" }, /^Unusable answer\n/, true],
  ["200 with other JSON", h.json(200, { day: { kcal: 5 } }), /^Unusable answer\n/, true],
  ["200 with a list", h.json(200, []), /^Unusable answer\n/, true],
  ["200 with null", h.json(200, null), /^Unusable answer\n/, true],
  ["no answer", { fails: true }, /^No answer\n/, true],
]

for (const [name, answer, text, isUnclear] of ANSWERS) {
  test(`${name} for the meal: says what happened and sends nothing more`, () => {
    const respond = h.server({ meal: answer })
    for (const result of [h.logProduct({ respond }), h.fixedMeal({ respond })]) {
      assert.match(h.shown(result), text)
      assert.match(h.shown(result), isUnclear ? UNCLEAR : NOTHING)
      assert.doesNotMatch(h.shown(result), isUnclear ? NOTHING : UNCLEAR)
      assert.equal(h.posts(result).length, 1)
      assert.equal(result.requests.at(-1).method, "POST")
    }
  })

  test(`${name} for the products or the day: says what happened, sends nothing more`, () => {
    const respond = h.server({ products: answer, today: answer })
    for (const result of [h.logProduct({ respond, answers: [] }), h.productId({ respond, answers: [] }), h.today({ respond })]) {
      assert.match(h.shown(result), text)
      assert.equal(result.requests.length, 1)
      assert.equal(h.posts(result).length, 0)
      assert.doesNotMatch(h.shown(result), UNCLEAR)
    }
  })
}

for (const [name, headers, text] of [
  ["one second", { "Retry-After": "1" }, "Wait 1 minute,"],
  ["61 seconds", { "Retry-After": "61" }, "Wait 2 minutes,"],
  ["lower-case, as in HTTP/2", { "retry-after": "120" }, "Wait 2 minutes,"],
  ["missing", {}, "Wait 15 minutes,"],
  ["empty", { "Retry-After": "" }, "Wait 15 minutes,"],
  ["negative", { "Retry-After": "-5" }, "Wait 15 minutes,"],
  ["a date", { "Retry-After": "Tue, 29 Dec 2026 18:12:00 GMT" }, "Wait 15 minutes,"],
  ["too large", { "Retry-After": "9".repeat(400) }, "Wait 15 minutes,"],
]) {
  test(`429 with Retry-After: ${name}`, () => {
    const result = h.fixedMeal({ respond: h.server({ meal: h.failure(429, "RATE_LIMITED", headers) }) })
    assert.ok(h.shown(result).includes(text), h.shown(result))
  })
}

const noRequest = () => assert.fail("No request was expected")

for (const address of [
  "", "http://sammich.example.com", "sammich.example.com", `${h.ADDRESS}/targets`, `${h.ADDRESS}?a=b`, `${h.ADDRESS}#a`,
  "https://user:word@example.com", "https://", "https://sammich.example.com x", "https://a\\b",
]) {
  test(`the address "${address}" is refused before anything is sent`, () => {
    const variables = { ...h.VARIABLES, sammich_address: address }
    for (const start of [h.logProduct, h.productId, h.fixedMeal, h.today]) {
      assert.match(h.shown(start({ variables, respond: noRequest, answers: [] })), /^Check the address\n/)
    }
  })
}

for (const token of ["", "Bearer sammich_abc", "sammich_", "sammich_a b", "sammich_a\nb", "other"]) {
  test(`the token ${JSON.stringify(token)} is refused before anything is sent`, () => {
    const variables = { ...h.VARIABLES, sammich_token: token }
    for (const start of [h.logProduct, h.productId, h.fixedMeal, h.today]) {
      assert.match(h.shown(start({ variables, respond: noRequest, answers: [] })), /^Check the token\n/)
    }
  })
}

test("spaces around the values and a slash after the address do no harm", () => {
  const variables = { sammich_address: ` ${h.ADDRESS}/ `, sammich_token: `${h.TOKEN}\n` }
  const result = h.logProduct({ variables })
  assert.equal(result.requests[0].headers.Authorization, `Bearer ${h.TOKEN}`)
  assert.equal(h.shown(result), `Logged\n${h.NORMAL_TEXT}`)
})

test("a missing variable stops the script before anything is sent", () => {
  assert.throws(() => h.fixedMeal({ variables: {}, respond: noRequest }), /sammich_address does not exist/)
})
