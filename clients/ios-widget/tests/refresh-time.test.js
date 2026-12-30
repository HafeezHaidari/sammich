"use strict"

const assert = require("node:assert/strict")
const { test } = require("node:test")
const h = require("./helpers.js")

for (const [name, timezone, date, now, expected] of [
  ["during the day", "Europe/Berlin", "2026-12-29", "2026-12-29T17:42:00Z", "2026-12-29T17:57:00Z"],
  ["16 minutes before midnight", "Europe/Berlin", "2026-12-29", "2026-12-29T22:44:00Z", "2026-12-29T22:59:00Z"],
  ["15 minutes before midnight", "Europe/Berlin", "2026-12-29", "2026-12-29T22:45:00Z", "2026-12-29T23:00:00Z"],
  ["5 minutes before midnight", "Europe/Berlin", "2026-12-29", "2026-12-29T22:55:00Z", "2026-12-29T23:00:00Z"],
  ["1 ms before midnight", "Europe/Berlin", "2026-12-29", "2026-12-29T22:59:59.999Z", "2026-12-29T23:00:00Z"],
  ["at midnight", "Europe/Berlin", "2026-12-30", "2026-12-29T23:00:00Z", "2026-12-29T23:15:00Z"],
  ["before the day the clock goes forward", "Europe/Berlin", "2027-03-27", "2027-03-27T22:50:00Z", "2027-03-27T23:00:00Z"],
  ["on the day the clock goes forward", "Europe/Berlin", "2027-03-28", "2027-03-28T21:50:00Z", "2027-03-28T22:00:00Z"],
  ["at the change itself", "Europe/Berlin", "2027-03-28", "2027-03-28T00:55:00Z", "2027-03-28T01:10:00Z"],
  ["before the day the clock goes back", "Europe/Berlin", "2027-10-30", "2027-10-30T21:50:00Z", "2027-10-30T22:00:00Z"],
  ["on the day the clock goes back", "Europe/Berlin", "2027-10-31", "2027-10-31T22:50:00Z", "2027-10-31T23:00:00Z"],
  // In Santiago, the clock changes at midnight: this day starts at 01:00.
  ["when midnight does not exist", "America/Santiago", "2026-09-05", "2026-09-06T03:50:00Z", "2026-09-06T04:00:00Z"],
  // And this day has the hour from 23:00 twice.
  ["in the first hour from 23:00", "America/Santiago", "2026-04-04", "2026-04-05T02:50:00Z", "2026-04-05T03:05:00Z"],
  ["in the second hour from 23:00", "America/Santiago", "2026-04-04", "2026-04-05T03:50:00Z", "2026-04-05T04:00:00Z"],
  ["with half an hour of difference", "Asia/Kolkata", "2026-12-29", "2026-12-29T18:20:00Z", "2026-12-29T18:30:00Z"],
]) {
  test(`refreshAfterDate ${name}`, async () => {
    const updatedAt = now.replace(/\.\d+/, "")
    const respond = h.ok({ timezone, date, updatedAt })
    const phone = await h.connectedPhone({}, Date.parse(now))
    for (const size of h.SIZES) {
      const { widget } = await h.refresh(phone, size, respond, Date.parse(now))
      assert.equal(new Date(widget.refreshAfterDate).toISOString(), new Date(expected).toISOString())
      assert.match(h.shown({ widget }), /750/)
    }
    // The same without a connection, with the timezone of the last answer.
    const { widget } = await h.refresh(phone, "small", h.offline, Date.parse(now))
    assert.equal(new Date(widget.refreshAfterDate).toISOString(), new Date(expected).toISOString())
  })
}

test("refreshAfterDate without a known timezone is in 15 minutes", async () => {
  const { widget } = await h.refresh(h.createPhone(), "small", h.noRequest)
  assert.equal(widget.refreshAfterDate.getTime(), h.NOW + 15 * h.MINUTE)
})
