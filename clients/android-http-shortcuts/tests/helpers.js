// Invented data and short ways to run the scripts.
"use strict"

const { CANCEL, SOURCES, run, textOf } = require("./http-shortcuts.js")

const ADDRESS = "https://sammich.example.com"
const TOKEN = "sammich_invented-token-for-tests_0000000000000000"
const VARIABLES = { sammich_address: ADDRESS, sammich_token: TOKEN }
const ID = "c0a4d6de-91a7-4f0b-8a44-5a3f6c1b7d20"
const OTHER_ID = "0b8f7c52-6f0e-4c43-9d55-0f6b5a0c9e11"
const DRINK_ID = "7d1f0f0e-2b7c-4f43-8a35-0c6f1c1f9a10"

const goal = (consumed, target, remaining, percent) => ({ consumed, target, remaining, percent })
const noGoal = (consumed) => goal(consumed, null, null, null)

const day = (changes = {}) => ({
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
})
const NO_TARGETS = { kcal: noGoal(1450), protein: noGoal(98.5), carbs: noGoal(160), fat: noGoal(48.2), targetsSet: false }
const OVER = { kcal: goal(2250, 2200, -50, 102), fat: goal(70.5, 70, -0.5, 101) }

const NORMAL_TEXT = "kcal: 750 left\nProtein: 51.5 g left\nCarbs: 160 g eaten\nFat: 21.8 g left"
const NO_TARGETS_TEXT = "kcal: 1450 eaten\nProtein: 98.5 g eaten\nCarbs: 160 g eaten\nFat: 48.2 g eaten"
const OVER_TEXT = "kcal: 50 over\nProtein: 51.5 g left\nCarbs: 160 g eaten\nFat: 0.5 g over"

const product = (changes = {}) => ({
  id: ID,
  name: "Skyr Natur",
  brand: "Example Dairy",
  basis: "G",
  per100: { kcal: 63, protein: 11, carbs: 4, fat: 0.2, fibre: null, polyols: null },
  servingSize: 150,
  lastLoggedAt: "2026-12-28T07:15:00Z",
  lastAmount: 250,
  ...changes,
})
const PRODUCTS = [
  product(),
  product({ id: OTHER_ID, brand: "Other Dairy", lastAmount: null, lastLoggedAt: null }),
  product({ id: DRINK_ID, name: "Oat Drink", brand: null, basis: "ML", lastAmount: 12.5 }),
]

const json = (status, value, headers) => ({ status, headers, body: JSON.stringify(value) })
const failure = (status, code, headers) => json(status, { title: "Invented", status, detail: `Invented reason for ${status}.`, code }, headers)
const logged = (changes = {}, summary = {}) =>
  json(201, { mealLogId: OTHER_ID, replayed: false, possibleDuplicateOf: null, entries: [], day: day(summary), ...changes })

/** A server with invented answers. Each can be replaced. */
const server =
  ({ products = json(200, { candidates: PRODUCTS }), meal = logged(), today = json(200, day()) } = {}) =>
  ({ url, method }) => {
    const path = url.replace(ADDRESS, "")
    if (method === "POST" && path === "/api/v1/meals") {
      return meal
    }
    if (method === "GET" && path === "/api/v1/products?limit=20") {
      return products
    }
    if (method === "GET" && path === "/api/v1/summary/today") {
      return today
    }
    throw new Error(`Unexpected request: ${method} ${path}`)
  }

/** The script of the guide with real IDs instead of the placeholders. */
const FIXED_MEAL = SOURCES["fixed-meal.js"].replace("PASTE THE FIRST ID HERE", ID).replace("PASTE THE SECOND ID HERE", OTHER_ID)

const start = (options) => run({ variables: VARIABLES, respond: server(), ...options })
const logProduct = (options = {}) => start({ script: "log-product.js", answers: [0, "250"], ...options })
const fixedMeal = (options = {}) => start({ source: FIXED_MEAL, ...options })
const today = (options = {}) => start({ script: "today.js", ...options })
const productId = (options = {}) => start({ script: "product-id.js", answers: [0], ...options })

const posts = (result) => result.requests.filter(({ method }) => method === "POST")
const bodyOf = (result) => JSON.parse(posts(result)[0].body)
/** Title and text of the only dialog that was shown. */
function shown(result) {
  if (result.dialogs.length !== 1) {
    throw new Error(`Expected one dialog, not ${result.dialogs.length}`)
  }
  return `${result.dialogs[0].title}\n${textOf(result.dialogs[0])}`
}

module.exports = {
  ADDRESS, CANCEL, DRINK_ID, FIXED_MEAL, ID, NORMAL_TEXT, NO_TARGETS, NO_TARGETS_TEXT, OTHER_ID, OVER, OVER_TEXT,
  PRODUCTS, TOKEN, VARIABLES, bodyOf, day, failure, fixedMeal, json, logProduct, logged, posts, product, productId,
  run, server, shown, start, today,
}
