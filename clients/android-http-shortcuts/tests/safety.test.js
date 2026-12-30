// The token and meals stay where they belong, one tap logs at most one meal, and only documented functions are used.
"use strict"

const assert = require("node:assert/strict")
const { test } = require("node:test")
const h = require("./helpers.js")
const { DOCUMENTATION, SOURCES } = require("./http-shortcuts.js")

const forms = (text) => [text, encodeURIComponent(text), btoa(text)]
const containsToken = (text) => forms(h.TOKEN).some((form) => text.includes(form))

/** Fails if the token is anywhere except in the header, or a meal is anywhere except in the body and the dialogs. */
function assertClean(result) {
  const withoutHeader = result.given.map(({ name, values }) => {
    if (name !== "sendHttpRequest") {
      return { name, values }
    }
    const [url, { headers, ...options }] = values
    const { Authorization, ...others } = headers
    assert.equal(Authorization, `Bearer ${h.TOKEN}`)
    return { name, values: [url, { ...options, headers: others }] }
  })
  assert.ok(!containsToken(JSON.stringify(withoutHeader)), "The script gave the token to a function")
  const seen = JSON.stringify([result.dialogs, result.questions, result.selections, result.clipboard])
  assert.ok(!containsToken(seen), "The token was shown")
  for (const { url, headers } of result.requests) {
    assert.ok([`products?limit=20`, "meals", "summary/today"].some((path) => url === `${h.ADDRESS}/api/v1/${path}`), url)
    assert.ok(!/Skyr|250/.test(JSON.stringify(headers)))
  }
}

const ECHO = { code: h.TOKEN, detail: `Bearer ${h.TOKEN}`, errors: [{ field: h.TOKEN, message: h.TOKEN }] }
const NAMED = [h.product({ name: h.TOKEN, brand: `x${h.TOKEN}` })]
const ANSWERS = {
  "normal answers": {},
  "400 that repeats the token": { all: h.json(400, ECHO) },
  401: { all: h.failure(401, "UNAUTHORIZED") },
  403: { all: h.failure(403, "FORBIDDEN") },
  "429 with the token as Retry-After": { all: h.failure(429, "RATE_LIMITED", { "Retry-After": h.TOKEN }) },
  500: { all: { status: 500, body: h.TOKEN } },
  "a redirect": { all: { status: 302, headers: { Location: `https://other.example.com/?t=${h.TOKEN}` } } },
  // The replacement returns an error that contains the whole request.
  "no answer": { all: { fails: true } },
  "a product named like the token": { products: h.json(200, { candidates: NAMED }) },
  "a product named like the variable": {
    products: h.json(200, { candidates: [h.product({ name: "{{sammich_token}} {{{sammich_token}}}", brand: "{{sammich_token}}" })] }),
  },
}

const ALL = { "log-product.js": h.logProduct, "fixed-meal.js": h.fixedMeal, "today.js": h.today, "product-id.js": h.productId }

for (const [name, { all, ...some }] of Object.entries(ANSWERS)) {
  test(`the token stays secret: ${name}`, () => {
    for (const options of [some, { ...some, meal: all, today: all }, { products: all, meal: all, today: all }]) {
      const given = Object.fromEntries(Object.entries(options).filter(([, value]) => value))
      for (const start of Object.values(ALL)) {
        const answers = given.products && given.products === all ? { answers: [] } : {}
        assertClean(start({ respond: h.server(given), ...answers }))
      }
    }
  })
}

test("the token stays secret if it was entered as the address, or a wrong token was entered", () => {
  for (const variables of [
    { sammich_address: h.TOKEN, sammich_token: h.TOKEN },
    { sammich_address: `${h.ADDRESS}/${h.TOKEN}`, sammich_token: h.TOKEN },
    { sammich_address: h.ADDRESS, sammich_token: `${h.TOKEN} x` },
  ]) {
    assertClean(h.fixedMeal({ variables }))
  }
})

test("the search notices scripts that show, send or copy the token", () => {
  for (const [from, to] of [
    ["const lines = answer.status === 200 ? dayLines(answer.body) : null", "$&; showDialog(connection.token)"],
    ["/summary/today\"", "/summary/today?t=\" + connection.token"],
    ["const answer = send(connection, \"GET\", \"/summary/today\")", "$&; copyToClipboard(connection.token)"],
  ]) {
    const change = (source) => {
      assert.ok(source.includes(from))
      return source.replace(from, to)
    }
    const respond = () => h.json(200, h.day())
    assert.throws(() => assertClean(h.today({ change, respond })), /token/)
  }
})

test("names of products appear only as text, never as HTML or as a variable", () => {
  const name = `<img src="https://other.example.com/x"> & 'b' {{sammich_token}}`
  const respond = h.server({ products: h.json(200, { candidates: [h.product({ name })] }) })
  const { dialogs } = h.productId({ respond })
  assert.doesNotMatch(dialogs[0].html, /<(?!br>)/)
  assert.ok(!containsToken(dialogs[0].html))
})

test("the result of logging names no product and no amount", () => {
  for (const result of [h.logProduct(), h.fixedMeal()]) {
    assert.doesNotMatch(h.shown(result), /Skyr|250/)
    assert.deepEqual(result.clipboard, [])
  }
})

test("every tap has a new key that the server accepts, and sends at most one meal", () => {
  const keys = new Set()
  for (let i = 0; i < 50; i++) {
    for (const result of [h.logProduct(), h.fixedMeal()]) {
      assert.equal(h.posts(result).length, 1)
      const { idempotencyKey } = h.bodyOf(result)
      assert.ok(idempotencyKey.length >= 8 && idempotencyKey.length <= 100)
      keys.add(idempotencyKey)
    }
  }
  assert.equal(keys.size, 100)
})

test("the scripts use only functions with a documentation, and each of them is used", () => {
  const code = Object.values(SOURCES).join("\n").replace(/^\s*(\/\/|\/?\*).*$/gm, "").replace(/"[^"\n]*"/g, '""')
  for (const [name, page] of Object.entries(DOCUMENTATION)) {
    assert.ok(new RegExp(`\\b${name}\\(`).test(code), `${name} is not used`)
    assert.match(page, /^https:\/\/http-shortcuts\.rmy\.ch\/scripting#[a-z0-9-]+$/)
  }
  const forbidden = /\b(logEvent|showToast|showNotification|setVariable|shareText|openUrl|console|eval|enqueueShortcut|executeShortcut|wait)\(/
  assert.doesNotMatch(code, forbidden)
})
