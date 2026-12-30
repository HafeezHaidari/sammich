"use strict"

const assert = require("node:assert/strict")
const { afterEach, test } = require("node:test")
const h = require("./helpers.js")

const deviceTimezone = process.env.TZ
afterEach(() => {
  if (deviceTimezone === undefined) {
    delete process.env.TZ
  } else {
    process.env.TZ = deviceTimezone
  }
})

const isWithoutValues = (text) => {
  assert.doesNotMatch(text, /750|51\.5|160|21\.8|1,450/)
  assert.match(text, /no\s+values/i)
}

for (const size of h.SIZES) {
  test(`${size}: values of another day are not shown, wherever the iPhone is`, async () => {
    const midnight = Date.parse("2026-12-29T23:00:00Z")
    for (const timezone of ["Europe/Berlin", "Pacific/Kiritimati", "Pacific/Pago_Pago"]) {
      process.env.TZ = timezone
      assert.equal(new Intl.DateTimeFormat().resolvedOptions().timeZone, timezone)
      const phone = await h.connectedPhone()
      for (const respond of [h.offline, h.status(500)]) {
        const before = h.shown(await h.refresh(phone, size, respond, midnight - 1))
        assert.match(before, /750/)
        assert.match(before, /Old/)
        isWithoutValues(h.shown(await h.refresh(phone, size, respond, midnight)))
        isWithoutValues(h.shown(await h.refresh(phone, size, respond, midnight + 30 * 24 * 60 * h.MINUTE)))
      }
      // A clock that was set back.
      isWithoutValues(h.shown(await h.refresh(phone, size, h.offline, h.NOW - 24 * 60 * h.MINUTE)))
    }
  })

  test(`${size}: an answer that arrives after midnight is not shown as today`, async () => {
    const phone = await h.connectedPhone()
    const clock = { now: Date.parse("2026-12-29T22:59:59Z") }
    const result = await h.refresh(
      phone,
      size,
      () => {
        clock.now += 2000
        return h.ok()()
      },
      clock,
    )
    isWithoutValues(h.shown(result))
  })

  test(`${size}: no last answer`, async () => {
    const phone = await h.connectedPhone()
    phone.files.clear()
    isWithoutValues(h.shown(await h.refresh(phone, size, h.offline)))
    isWithoutValues(h.shown(await h.refresh(phone, size, h.status(429))))
  })
}

test("the time is that of the server's timezone, with the day", async () => {
  process.env.TZ = "America/New_York"
  const phone = await h.connectedPhone()
  assert.match(h.shown(await h.refresh(phone, "small", h.ok())), /As of Tue 18:42$/)
})

test("timezones as Java writes them", async () => {
  for (const [timezone, time] of [["Z", "17:42"], ["UTC+02:00", "19:42"], ["GMT-03:30", "14:12"], ["+01:00", "18:42"]]) {
    const phone = await h.connectedPhone({ timezone })
    assert.ok(h.shown(await h.refresh(phone, "small", h.ok({ timezone }))).endsWith(`As of Tue ${time}`))
  }
})

test("a damaged last answer causes no error", async () => {
  const phone = await h.connectedPhone()
  const [[path, content]] = phone.files
  const stored = JSON.parse(content)
  const change = (changes) => JSON.stringify({ ...stored, summary: { ...stored.summary, ...changes } })
  for (const damaged of [
    "",
    "null",
    "[]",
    "5",
    "\u0000",
    content.slice(0, -10),
    JSON.stringify({ connection: stored.connection }),
    change({ kcal: null }),
    change({ kcal: { consumed: "1", target: null, remaining: null, percent: null } }),
    change({ fat: { consumed: 1, target: 2, remaining: null, percent: null } }),
    change({ timezone: "Nowhere/City" }),
    change({ timezone: null }),
    change({ date: 5 }),
    change({ updatedAt: "yesterday" }),
  ]) {
    phone.files.set(path, damaged)
    for (const size of h.SIZES) {
      isWithoutValues(h.shown(await h.refresh(phone, size, h.offline)))
    }
  }
  assert.match(h.shown(await h.refresh(phone, "small", h.ok())), /750/)
})

test("storage that does not work causes no error", async () => {
  const phone = await h.connectedPhone()
  const all = ["libraryDirectory", "joinPath", "fileExists", "readString", "writeString"]
  for (const name of all) {
    const broken = [`FileManager.${name}`]
    assert.match(h.shown(await h.refresh(phone, "small", h.ok(), h.NOW, { broken })), /750/)
    const later = h.shown(await h.refresh(phone, "small", h.offline, h.NOW, { broken }))
    assert.match(later, name === "writeString" ? /Old: / : /No values/)
  }
})

test("the last answer of another server is never shown", async () => {
  const phone = await h.connectedPhone()
  const [[path, content]] = phone.files
  await h.connect(phone, { before: ["Change connection"], address: "https://second.example.com" })
  phone.files.set(path, content)
  isWithoutValues(h.shown(await h.refresh(phone, "small", h.offline)))
})

test("only the fields that are shown are kept, in one local file", async () => {
  const phone = await h.connectedPhone({ secret: "not for the file" })
  assert.deepEqual([...phone.files.keys()], ["/local/library/sammich-last-answer.json"])
  const { summary } = JSON.parse([...phone.files.values()][0])
  assert.deepEqual(Object.keys(summary).sort(), ["carbs", "date", "fat", "kcal", "protein", "timezone", "updatedAt"])
})
