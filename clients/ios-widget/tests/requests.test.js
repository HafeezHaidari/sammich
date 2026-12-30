// The table "Requests" of docs/ARCHITECTURE.md, for every size.
"use strict"

const assert = require("node:assert/strict")
const { test } = require("node:test")
const h = require("./helpers.js")

const NORMAL = {
  small: "750\nkcal left\n[linear 66%]\nProtein 51.5 g left\nCarbs 160 g eaten\nFat 21.8 g left\nAs of Tue 18:42",
  medium:
    "750\nkcal left\n[linear 66%]\n1,450 of 2,200 kcal eaten\n" +
    "Protein 51.5 g left\n[linear 66%]\nCarbs 160 g eaten\nFat 21.8 g left\n[linear 69%]\nAs of Tue 18:42",
  accessoryCircular: "[circular 66%]\nTue\n750\nleft",
  accessoryRectangular: "750 kcal left\n[linear 66%]\nProtein 51.5 g left\nAs of Tue 18:42",
  accessoryInline: "750 kcal left · Tue 18:42",
}

/** The same values, marked as old. */
const old = (size, reason) =>
  ({
    small: NORMAL.small.replace("As of", "Old:"),
    medium: `${NORMAL.medium.replace("As of", "Old:")} · ${reason}`,
    accessoryCircular: NORMAL.accessoryCircular.replace("Tue", "Old Tue"),
    accessoryRectangular: NORMAL.accessoryRectangular.replace("As of", "Old:"),
    accessoryInline: `Old: ${NORMAL.accessoryInline}`,
  })[size]

const REFUSED = {
  401: {
    small: "Token does not work\nCreate a new token. Then run this script in Scriptable and choose Change connection.",
    accessoryCircular: "New\ntoken\nneeded",
    accessoryRectangular: "Token does not work\nEnter a new one in Scriptable.",
    accessoryInline: "Sammich: new token needed",
  },
  403: {
    small:
      "Token is not allowed\n" +
      "Create one of the kind WIDGET. Then run this script in Scriptable and choose Change connection.",
    accessoryCircular: "New\ntoken\nneeded",
    accessoryRectangular: "Token is not allowed\nEnter one of the kind WIDGET.",
    accessoryInline: "Sammich: new token needed",
  },
}

for (const size of h.SIZES) {
  test(`${size}: 200 shows the answer and keeps it`, async () => {
    const phone = await h.connectedPhone({ kcal: h.noGoal(1) })
    const result = await h.refresh(phone, size, h.ok())
    assert.equal(h.shown(result), NORMAL[size])
    assert.equal(result.completed, true)
    assert.equal(result.widget.url, h.ADDRESS)
    assert.deepEqual(result.requests, [
      {
        url: `${h.ADDRESS}/api/v1/summary/today`,
        method: "GET",
        headers: { Accept: "application/json", Authorization: `Bearer ${h.TOKEN}` },
        timeoutInterval: 10,
      },
    ])
    assert.equal(h.shown(await h.refresh(phone, size, h.offline)), old(size, "No connection"))
  })

  for (const status of [401, 403]) {
    test(`${size}: ${status} stops all requests until a token is entered`, async () => {
      const text = REFUSED[status][size] ?? REFUSED[status].small
      const phone = await h.connectedPhone()
      const first = await h.refresh(phone, size, h.status(status))
      assert.equal(first.requests.length, 1)
      assert.equal(h.shown(first), text)
      // Every run starts without memory, so each of them is also a restart. Days later it is the same.
      for (let i = 1; i <= 10; i++) {
        const next = await h.refresh(phone, size, h.noRequest, h.NOW + i * 7 * 60 * h.MINUTE)
        assert.equal(next.requests.length, 0)
        assert.equal(h.shown(next), text)
        assert.equal(next.widget.url, h.ADDRESS)
      }
      await h.connect(phone, { before: ["Change connection"], token: h.OTHER_TOKEN })
      const after = await h.refresh(phone, size, h.ok())
      assert.equal(after.requests.length, 1)
      assert.equal(after.requests[0].headers.Authorization, `Bearer ${h.OTHER_TOKEN}`)
      assert.equal(h.shown(after), NORMAL[size])
    })
  }

  test(`${size}: 429 sends nothing until Retry-After is over`, async () => {
    const phone = await h.connectedPhone()
    const first = await h.refresh(phone, size, h.status(429, { "Retry-After": "600" }))
    assert.equal(first.requests.length, 1)
    assert.equal(h.shown(first), old(size, "Paused until Tue 18:52"))
    for (const passed of [0, 1, 5 * h.MINUTE, 10 * h.MINUTE - 1]) {
      const next = await h.refresh(phone, size, h.noRequest, h.NOW + passed)
      assert.equal(h.shown(next), old(size, "Paused until Tue 18:52"))
    }
    const after = await h.refresh(phone, size, h.ok(), h.NOW + 10 * h.MINUTE)
    assert.equal(after.requests.length, 1)
    assert.equal(h.shown(after), NORMAL[size])
  })

  for (const [name, respond, reason] of [
    ["no answer", h.offline, "No connection"],
    ["500", h.status(500), "Server error 500"],
    ["404", h.status(404), "Server error 404"],
    ["a redirect", () => ({ redirect: "https://other.example.com/" }), "Server error 302"],
    ["200 with a login page", () => ({ status: 200, body: "<html>Hotel</html>" }), "Unusable answer"],
    ["200 with other JSON", () => ({ status: 200, body: `{"date":"2026-12-29"}` }), "Unusable answer"],
    ["200 that breaks off", () => ({ status: 200, fails: true }), "Unusable answer"],
  ]) {
    test(`${size}: ${name} shows the last answer, and the next refresh asks again`, async () => {
      const phone = await h.connectedPhone()
      const result = await h.refresh(phone, size, respond)
      assert.equal(h.shown(result), old(size, reason))
      assert.equal(result.requests.length, 1)
      const next = await h.refresh(phone, size, h.ok())
      assert.equal(h.shown(next), NORMAL[size])
    })
  }

  test(`${size}: not set up`, async () => {
    const result = await h.refresh(h.createPhone(), size, h.noRequest)
    assert.match(h.shown(result), /not\s+set up/i)
    assert.equal(result.widget.url, undefined)
  })
}

test("other sizes get the layout of medium", async () => {
  const phone = await h.connectedPhone()
  for (const size of ["large", "extraLarge", "extraLargePortrait", "a size of the future"]) {
    assert.equal(h.shown(await h.refresh(phone, size, h.ok())), NORMAL.medium)
  }
})

for (const [name, headers, minutes] of [
  ["missing", {}, 15],
  ["empty", { "Retry-After": "" }, 15],
  ["negative", { "Retry-After": "-5" }, 15],
  ["zero", { "Retry-After": "0" }, 15],
  ["text", { "Retry-After": "soon" }, 15],
  ["too large for a date", { "Retry-After": "9".repeat(400) }, 15],
  ["a date in the past", { "Retry-After": "Tue, 29 Dec 2026 17:00:00 GMT" }, 15],
  ["a date", { "Retry-After": "Tue, 29 Dec 2026 18:12:00 GMT" }, 30],
  ["lower-case", { "retry-after": "120" }, 2],
  ["a number", { "Retry-After": 180 }, 3],
]) {
  test(`429 with Retry-After: ${name}`, async () => {
    const phone = await h.connectedPhone()
    await h.refresh(phone, "small", h.status(429, headers))
    await h.refresh(phone, "small", h.noRequest, h.NOW + minutes * h.MINUTE - 1)
    const after = await h.refresh(phone, "small", h.ok(), h.NOW + minutes * h.MINUTE)
    assert.equal(after.requests.length, 1)
  })
}

test("401 and 429 count even if the body cannot be read", async () => {
  const refused = await h.connectedPhone()
  await h.refresh(refused, "small", () => ({ status: 401, fails: true }))
  await h.refresh(refused, "small", h.noRequest)
  const blocked = await h.connectedPhone()
  await h.refresh(blocked, "small", () => ({ status: 429, headers: { "Retry-After": "60" }, fails: true }))
  await h.refresh(blocked, "small", h.noRequest)
})

test("redirects are stopped, so the token reaches only the saved address", async () => {
  for (const target of ["https://other.example.com/", `${h.ADDRESS}/elsewhere`]) {
    const phone = await h.connectedPhone()
    const result = await h.refresh(phone, "small", () => ({ redirect: target }))
    assert.deepEqual(result.requests.map(({ url }) => url), [`${h.ADDRESS}/api/v1/summary/today`])
  }
})

test("the test above notices a script that follows redirects", async () => {
  const phone = await h.connectedPhone()
  const result = await h.refresh(
    phone,
    "small",
    ({ url }) => (url.startsWith(h.ADDRESS) ? { redirect: "https://other.example.com/" } : h.ok()()),
    h.NOW,
    { change: (source) => source.replace("request.onRedirect = () => null", "") },
  )
  assert.equal(result.requests[1].url, "https://other.example.com/")
  assert.equal(result.requests[1].headers.Authorization, `Bearer ${h.TOKEN}`)
})

test("a widget that was still running cannot stop a new token", async () => {
  const phone = await h.connectedPhone()
  await h.refresh(phone, "small", async () => {
    await h.connect(phone, { before: ["Change connection"], token: h.OTHER_TOKEN })
    return { status: 401 }
  })
  const next = await h.refresh(phone, "small", h.ok())
  assert.equal(next.requests[0].headers.Authorization, `Bearer ${h.OTHER_TOKEN}`)
})

test("if the stop cannot be saved, the refused token is not sent again", async () => {
  const phone = await h.connectedPhone()
  await h.refresh(phone, "small", h.status(401), h.NOW, { broken: ["Keychain.set"] })
  await h.refresh(phone, "small", h.noRequest)
})

test("a Keychain that cannot be read sends nothing and removes nothing", async () => {
  const phone = await h.connectedPhone()
  for (const size of h.SIZES) {
    const locked = await h.refresh(phone, size, h.noRequest, h.NOW, { broken: ["Keychain.get"] })
    assert.match(h.shown(locked), /locked|unlock/i)
  }
  assert.equal((await h.refresh(phone, "small", h.ok())).requests.length, 1)
})

test("a damaged entry in the Keychain means not set up", async () => {
  for (const value of ["", "{", "null", "5", "{}", `{"id":"1","address":"${h.ADDRESS}"}`]) {
    const phone = h.createPhone()
    phone.keychain.set("sammich.connection", value)
    assert.match(h.shown(await h.refresh(phone, "small", h.noRequest)), /^Not set up/)
  }
})
