// Invented data and short ways to run the script.
"use strict"

const { inspect } = require("node:util")
const { createPhone, run, textOf } = require("./scriptable.js")

const ADDRESS = "https://sammich.example.com"
const TOKEN = "sammich_invented-token-for-tests_0000000000000000"
const OTHER_TOKEN = "sammich_another-token-for-tests_1111111111111111"
const SIZES = ["small", "medium", "accessoryCircular", "accessoryRectangular", "accessoryInline"]
const MINUTE = 60 * 1000

/** Tuesday, 2026-12-29, 18:42 in Berlin. */
const NOW = Date.parse("2026-12-29T17:42:00Z")

const goal = (consumed, target, remaining, percent) => ({ consumed, target, remaining, percent })
const noGoal = (consumed) => goal(consumed, null, null, null)

/** An answer of the API, calculated at `now`. */
function summary(changes = {}) {
  return {
    date: "2026-12-29",
    timezone: "Europe/Berlin",
    updatedAt: "2026-12-29T17:42:00Z",
    kcal: goal(1450, 2200, 750, 66),
    protein: goal(98.5, 150, 51.5, 66),
    carbs: noGoal(160),
    fat: goal(48.2, 70, 21.8, 69),
    targetsSet: true,
    entryCount: 5,
    estimatedCount: 1,
    ...changes,
  }
}

const ok = (changes) => () => ({ status: 200, body: JSON.stringify(summary(changes)) })
const status = (code, headers) => () => ({ status: code, headers, body: `{"code":"INVENTED"}` })
const offline = () => ({ fails: true })
const noRequest = () => {
  throw new Error("No request was expected")
}

/** Enters a connection inside of the app. */
const connect = (phone, { now = NOW, respond = ok(), address = ADDRESS, token = TOKEN, before = [] } = {}) =>
  run({ phone, now, respond, answers: [...before, ["Connect", address, token], "OK"] })

/** A phone with a connection whose last answer is `changes`. */
async function connectedPhone(changes, now = NOW) {
  const phone = createPhone()
  await connect(phone, { now, respond: ok(changes) })
  return phone
}

const refresh = (phone, family, respond, now = NOW, options = {}) => run({ phone, family, respond, now, ...options })

/** The text of the widget, with normal spaces. Node uses narrow ones before "PM". */
const shown = (result) => textOf(result.widget).replaceAll("\u202f", " ")

/**
 * Everything the script gave to the replacements, without the two places where the token belongs: the entry in the
 * Keychain and the header of a request.
 */
function givenOutsideOfTheKeychain(result) {
  const isAllowed = ({ member, values }) => member === "Keychain.set" && values[0] === "sammich.connection"
  const given = result.given.filter((entry) => !isAllowed(entry))
  const withoutHeader = given.map((entry) =>
    entry.member === "Request.headers"
      ? { ...entry, values: entry.values.map(({ Authorization, ...others }) => others) }
      : entry,
  )
  const { requests, alerts, widget, previews } = result
  const urls = requests.map(({ url }) => url)
  return inspect({ withoutHeader, urls, alerts, widget, previews }, { depth: Infinity, maxStringLength: null, maxArrayLength: null })
}

module.exports = {
  ADDRESS,
  MINUTE,
  NOW,
  OTHER_TOKEN,
  SIZES,
  TOKEN,
  connect,
  connectedPhone,
  createPhone,
  givenOutsideOfTheKeychain,
  goal,
  noGoal,
  noRequest,
  offline,
  ok,
  refresh,
  run,
  shown,
  status,
  summary,
}
