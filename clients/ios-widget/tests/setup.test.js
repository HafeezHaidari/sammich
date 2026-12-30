"use strict"

const assert = require("node:assert/strict")
const { test } = require("node:test")
const h = require("./helpers.js")

/** Tries to connect once and cancels. Returns the result with the message of the failure. */
async function fail(phone, address, token, respond, before = [], now = h.NOW) {
  const answers = [...before, ["Connect", address, token], "Cancel"]
  const result = await h.run({ phone, now, respond, answers })
  assert.equal(result.alerts.at(-1).title, "Not connected")
  return { ...result, message: result.alerts.at(-1).message }
}

for (const [address, message] of [
  ["", /Enter the address/],
  ["   ", /Enter the address/],
  ["http://sammich.example.com", /must start with https/],
  ["sammich.example.com", /must start with https/],
  ["ftp://sammich.example.com", /must start with https/],
  ["https:/sammich.example.com", /must start with https/],
  [h.TOKEN, /must start with https/],
  ["https://sammich.example.com/mcp", /must not contain a path/],
  ["https://sammich.example.com//", /must not contain a path/],
  ["https://sammich.example.com#top", /must not contain a path/],
  ["https://sammich.example.com?a=b", /must not contain a query/],
  ["https://sammich.example.com/?", /must not contain a query/],
  ["https://sammich.example.com/path?a=b", /must not contain a query/],
  ["https://user@sammich.example.com", /user name/],
  ["https://user:invented@sammich.example.com/", /user name/],
  ["https://", /not valid/],
  ["https:///", /not valid|path/],
  ["https://sammich .example.com", /not valid/],
  ["https://sammich.example.com:port", /not valid/],
  ["https://sammich.example.com\\other", /not valid/],
  ["https://sammich..example.com", /not valid/],
  ["https://sammich.example.com\nhttps://b.example.com", /not valid|path/],
]) {
  test(`refuses the address ${JSON.stringify(address === h.TOKEN ? "(a token)" : address)}`, async () => {
    const phone = h.createPhone()
    const result = await fail(phone, address, h.TOKEN, h.noRequest)
    assert.match(result.message, message)
    assert.equal(phone.keychain.size + phone.files.size, 0)
  })
}

for (const [name, token, message] of [
  ["empty", "", /Enter a token/],
  ["only spaces", " \n ", /Enter a token/],
  ["another kind of text", "invented", /not a token of Sammich/],
  ["with a line break inside", `${h.TOKEN}\nX-Other: 1`, /not a token of Sammich/],
  ["with Bearer", `Bearer ${h.TOKEN}`, /not a token of Sammich/],
]) {
  test(`refuses a token: ${name}`, async () => {
    const phone = h.createPhone()
    const result = await fail(phone, h.ADDRESS, token, h.noRequest)
    assert.match(result.message, message)
    assert.equal(phone.keychain.size + phone.files.size, 0)
  })
}

for (const [address, saved] of [
  [`  ${h.ADDRESS}  `, h.ADDRESS],
  [`${h.ADDRESS}/`, h.ADDRESS],
  [` ${h.ADDRESS}/ \n`, h.ADDRESS],
  ["Https://Sammich.Example.com", h.ADDRESS],
  ["https://sammich.example.com:8443/", "https://sammich.example.com:8443"],
  ["https://192.0.2.1", "https://192.0.2.1"],
  ["https://[2001:db8::1]:8443", "https://[2001:db8::1]:8443"],
  ["https://küche.example.com", "https://küche.example.com"],
]) {
  test(`accepts the address ${JSON.stringify(address)}`, async () => {
    const phone = h.createPhone()
    const result = await h.connect(phone, { address, token: `  ${h.TOKEN}\n` })
    assert.equal(result.requests.length, 1)
    assert.equal(result.requests[0].url, `${saved}/api/v1/summary/today`)
    assert.equal(result.requests[0].headers.Authorization, `Bearer ${h.TOKEN}`)
    const { address: stored, token } = JSON.parse(phone.keychain.get("sammich.connection"))
    assert.deepEqual([stored, token], [saved, h.TOKEN])
  })
}

for (const [name, respond, message] of [
  ["no answer", h.offline, /did not answer/],
  ["401", h.status(401), /token does not work/],
  ["403", h.status(403), /kind WIDGET/],
  ["429", h.status(429, { "Retry-After": "600" }), /too many failed attempts.* after \w{3} \d/],
  ["500", h.status(500), /error 500/],
  ["204", h.status(204), /error 204/],
  ["a redirect", () => ({ redirect: "https://other.example.com/" }), /leads to another one.*not sent there/],
  ["200 of another service", () => ({ status: 200, body: "<html></html>" }), /cannot be used/],
]) {
  test(`saves nothing after ${name}, and an existing connection stays`, async () => {
    const empty = h.createPhone()
    const first = await fail(empty, h.ADDRESS, h.TOKEN, respond)
    assert.match(first.message, message)
    assert.equal(first.requests.length, 1)
    assert.equal(empty.keychain.size + empty.files.size, 0)

    const phone = await h.connectedPhone()
    const stored = [[...phone.keychain], [...phone.files]]
    const second = await fail(phone, "https://second.example.com", h.OTHER_TOKEN, respond, ["Change connection"])
    assert.match(second.message, /existing connection was not changed/)
    assert.deepEqual([[...phone.keychain], [...phone.files]], stored)
    const next = await h.refresh(phone, "small", h.ok())
    assert.equal(next.requests[0].url, `${h.ADDRESS}/api/v1/summary/today`)
  })
}

test("a new connection that fails does not end the stop of the old one", async () => {
  const phone = await h.connectedPhone()
  await h.refresh(phone, "small", h.status(401))
  await fail(phone, h.ADDRESS, h.OTHER_TOKEN, h.status(401), ["Change connection"])
  await h.refresh(phone, "small", h.noRequest)
})

test("the end of a wait is shown in the timezone of the iPhone", async () => {
  const deviceTimezone = process.env.TZ
  try {
    for (const [timezone, time] of [["Europe/Berlin", "Tue 18:52"], ["Pacific/Auckland", "Wed 6:52"]]) {
      process.env.TZ = timezone
      const { message } = await fail(h.createPhone(), h.ADDRESS, h.TOKEN, h.status(429, { "Retry-After": "600" }))
      assert.ok(message.endsWith(`after ${time}.`), message)
    }
  } finally {
    if (deviceTimezone === undefined) {
      delete process.env.TZ
    } else {
      process.env.TZ = deviceTimezone
    }
  }
})

test("the setup also waits after a 429", async () => {
  const phone = await h.connectedPhone()
  await h.refresh(phone, "small", h.status(429, { "Retry-After": "600" }))
  const during = await fail(phone, h.ADDRESS, h.TOKEN, h.noRequest, ["Change connection"], h.NOW + 9 * h.MINUTE)
  assert.match(during.message, /too many failed attempts/)
  await h.connect(phone, { before: ["Change connection"], now: h.NOW + 10 * h.MINUTE })

  let sent = 0
  const answers = [["Connect", h.ADDRESS, h.TOKEN], "Try again", ["Connect", h.ADDRESS, h.TOKEN], "Cancel"]
  await h.run({ phone: h.createPhone(), now: h.NOW, answers, respond: () => (sent++, { status: 429 }) })
  assert.equal(sent, 1)
})

test("trying again keeps a valid address, but never the token or an invalid address", async () => {
  const form = (address, token) => ["Connect", address, token]
  const answers = [form(h.ADDRESS, h.TOKEN), "Try again", form(h.TOKEN, h.TOKEN), "Try again", "Cancel"]
  const { alerts } = await h.run({ phone: h.createPhone(), now: h.NOW, respond: h.status(401), answers })
  const forms = alerts.filter(({ title }) => title === "Connect to Sammich")
  assert.deepEqual(forms.map(({ fields }) => fields), [["", ""], [h.ADDRESS, ""], ["", ""]])
})

test("a Keychain that cannot be written is explained", async () => {
  const phone = h.createPhone()
  const answers = [["Connect", h.ADDRESS, h.TOKEN], "Cancel"]
  const { alerts } = await h.run({ phone, now: h.NOW, respond: h.ok(), answers, broken: ["Keychain.set"] })
  assert.match(alerts.at(-1).message, /could not be saved/)
  assert.equal(phone.files.size, 0)
})

test("later starts say whether the token works", async () => {
  const phone = await h.connectedPhone()
  const start = () => h.run({ phone, now: h.NOW, respond: h.noRequest, answers: ["Cancel"] })
  const [menu] = (await start()).alerts
  assert.equal(menu.message, `Connected to ${h.ADDRESS}`)
  assert.deepEqual(menu.actions, ["Preview", "Change connection", "Remove everything"])
  await h.refresh(phone, "small", h.status(401))
  assert.match((await start()).alerts[0].message, /token does not work/)
})

test("previews each size with one request", async () => {
  const phone = await h.connectedPhone()
  const titles = ["Small", "Medium", "Lock Screen: circular", "Lock Screen: rectangular", "Lock Screen: inline"]
  for (const [index, title] of titles.entries()) {
    const result = await h.run({ phone, now: h.NOW, respond: h.ok(), answers: ["Preview", title] })
    assert.deepEqual(result.previews.map(({ family }) => family), [h.SIZES[index]])
    assert.equal(result.requests.length, 1)
    const widget = await h.refresh(phone, h.SIZES[index], h.ok())
    assert.equal(h.shown({ widget: result.previews[0].widget }), h.shown(widget))
  }
  const cancelled = await h.run({ phone, now: h.NOW, respond: h.noRequest, answers: ["Preview", "Cancel"] })
  assert.equal(cancelled.previews.length, 0)
})

test("removes everything only after a confirmation", async () => {
  const phone = await h.connectedPhone()
  await h.refresh(phone, "small", h.status(401))
  const remove = (...answers) =>
    h.run({ phone, now: h.NOW, respond: h.noRequest, answers: ["Remove everything", ...answers] })
  await remove("Cancel")
  assert.deepEqual([phone.keychain.size, phone.files.size], [2, 1])
  const failed = await h.run({
    phone,
    now: h.NOW,
    respond: h.noRequest,
    answers: ["Remove everything", "Remove", "OK"],
    broken: ["FileManager.remove"],
  })
  assert.equal(failed.alerts.at(-1).title, "Not everything was removed")
  await remove("Remove", "OK")
  assert.deepEqual([phone.keychain.size, phone.files.size], [0, 0])
})

test("cancelling the setup sends and saves nothing", async () => {
  const phone = h.createPhone()
  await h.run({ phone, now: h.NOW, respond: h.noRequest, answers: ["Cancel"] })
  assert.equal(phone.keychain.size + phone.files.size, 0)
})

test("a locked Keychain is explained inside of the app", async () => {
  const phone = await h.connectedPhone()
  const result = await h.run({ phone, now: h.NOW, respond: h.noRequest, answers: ["OK"], broken: ["Keychain.get"] })
  assert.equal(result.alerts[0].title, "Cannot read the Keychain")
})
