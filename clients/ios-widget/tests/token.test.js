// The token appears only in the Keychain and in the header of the request.
"use strict"

const assert = require("node:assert/strict")
const { test } = require("node:test")
const h = require("./helpers.js")

const containsToken = (text) =>
  [h.TOKEN, h.OTHER_TOKEN].some((token) => [token, encodeURIComponent(token), btoa(token)].some((form) => text.includes(form)))

const isClean = (result, phone) => {
  assert.ok(!containsToken(h.givenOutsideOfTheKeychain(result)), "The script gave the token to a replacement")
  assert.ok(!containsToken(JSON.stringify([...phone.files])), "The token is in a file")
  const others = [...phone.keychain].filter(([key]) => key !== "sammich.connection")
  assert.ok(!containsToken(JSON.stringify(others)), "The token is in another entry")
}

const ECHO = JSON.stringify({ ...h.summary(), timezoneNote: h.TOKEN, entries: [h.TOKEN] })

const ANSWERS = {
  200: h.ok(),
  "200 that repeats the token": () => ({ status: 200, body: ECHO, headers: { "X-Echo": h.TOKEN } }),
  "200 with another text": () => ({ status: 200, body: h.TOKEN }),
  401: h.status(401),
  403: h.status(403),
  429: h.status(429, { "Retry-After": h.TOKEN }),
  500: () => ({ status: 500, body: h.TOKEN }),
  "a redirect": () => ({ redirect: `https://other.example.com/?token=${h.TOKEN}` }),
  // The replacement throws an error with the address and all headers.
  "no answer": h.offline,
}

for (const [name, respond] of Object.entries(ANSWERS)) {
  test(`the token stays secret: ${name}`, async () => {
    for (const size of h.SIZES) {
      const phone = await h.connectedPhone()
      isClean(await h.refresh(phone, size, respond), phone)
      // The state that is kept after this answer.
      isClean(await h.refresh(phone, size, h.offline), phone)
      isClean(await h.refresh(phone, size, h.offline, h.NOW + 24 * 60 * h.MINUTE), phone)
    }
    const phone = h.createPhone()
    const works = name === "200" || name === "200 that repeats the token"
    const answers = [["Connect", h.ADDRESS, h.TOKEN], ...(works ? ["OK"] : ["Try again", "Cancel"])]
    isClean(await h.run({ phone, now: h.NOW, respond, answers }), phone)
  })
}

test("the token stays secret in wrong fields, menus and with broken storage", async () => {
  const phone = await h.connectedPhone()
  const inApp = (answers, broken) => h.run({ phone, now: h.NOW, respond: h.ok(), answers, broken })
  for (const address of [h.TOKEN, `https://user:${h.TOKEN}@example.com`, `${h.ADDRESS}/${h.TOKEN}`, `${h.ADDRESS}?${h.TOKEN}`]) {
    isClean(await inApp(["Change connection", ["Connect", address, h.OTHER_TOKEN], "Try again", "Cancel"]), phone)
  }
  isClean(await inApp(["Change connection", ["Connect", h.ADDRESS, `${h.TOKEN} x`], "Cancel"]), phone)
  isClean(await inApp(["Change connection", ["Connect", h.ADDRESS, h.OTHER_TOKEN], "Cancel"], ["Keychain.set"]), phone)
  isClean(await inApp(["Preview", "Medium"]), phone)
  for (const broken of ["Keychain.get", "Keychain.contains", "FileManager.writeString", "FileManager.readString"]) {
    isClean(await h.refresh(phone, "medium", h.offline, h.NOW, { broken: [broken] }), phone)
  }
  isClean(await inApp(["Remove everything", "Remove", "OK"], ["Keychain.remove"]), phone)
  isClean(await inApp(["Remove everything", "Remove", "OK"]), phone)
})

test("the search notices a script that shows, logs or stores the token", async () => {
  const mistakes = [
    ["const answer = await ask(connection.address, connection.token)", "$&; console.log(connection.token)"],
    ["request = new Request(address + PATH)", "request = new Request(address + PATH + '?t=' + token)"],
    ["JSON.stringify({ connection, summary })", "JSON.stringify({ connection, summary, t: Keychain.get('sammich.connection') })"],
    ["widget.url = state.address", "widget.url = state.address + Keychain.get('sammich.connection')"],
  ]
  for (const [from, to] of mistakes) {
    const phone = await h.connectedPhone()
    const change = (source) => {
      assert.ok(source.includes(from))
      return source.replace(from, to)
    }
    const result = await h.refresh(phone, "small", h.ok(), h.NOW, { change })
    assert.throws(() => isClean(result, phone), /token/)
  }
})
