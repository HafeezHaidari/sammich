// Invented replacements for the functions of the app HTTP Shortcuts that the scripts use. They accept only what the
// documentation describes and record everything that a script gives to them.
"use strict"

const { randomUUID } = require("node:crypto")
const { readFileSync } = require("node:fs")
const { join } = require("node:path")
const vm = require("node:vm")

const PAGE = "https://http-shortcuts.rmy.ch/scripting"

/** Every function that has a replacement, with its documentation. Read on 2026-12-30, for version 4.10.0 of the app. */
const DOCUMENTATION = {
  copyToClipboard: `${PAGE}#copy-to-clipboard`,
  getVariable: `${PAGE}#get-variable`,
  htmlEncode: `${PAGE}#html-encode`,
  prompt: `${PAGE}#prompt-confirm`,
  sendHttpRequest: `${PAGE}#send-http-request`,
  showDialog: `${PAGE}#show-dialog`,
  showSelection: `${PAGE}#show-selection`,
  uuidv4: `${PAGE}#uuid-v4`,
}

const FOLDER = join(__dirname, "..")
const FILES = ["shared.js", "log-product.js", "fixed-meal.js", "today.js", "product-id.js"]
const SOURCES = Object.fromEntries(FILES.map((name) => [name, readFileSync(join(FOLDER, name), "utf8")]))

/** Stands for closing a dialog without an answer. */
const CANCEL = Symbol("cancel")

function check(isValid, message) {
  if (!isValid) {
    throw new Error(message)
  }
}

/**
 * Runs one shortcut: first shared.js as "Global Scripting", then the script itself, like the app.
 *
 * - `script`: name of the file, or `source` with its text
 * - `variables`: the global variables
 * - `respond(request)`: returns `{ status, headers, body }` or `{ fails: true }`, also as a promise
 * - `answers`: one for each dialog that asks: a text for `prompt`, a label for `showSelection`, or `CANCEL`
 * - `change(source)`: changes shared.js, only to prove that a test notices a mistake
 */
function run({ script, source = SOURCES[script], variables, respond, answers = [], change = (text) => text }) {
  const result = { requests: [], dialogs: [], questions: [], selections: [], clipboard: [], given: [] }
  const open = [...answers]

  /** The app replaces {{name}} in the texts of dialogs, see its class Variables. */
  const resolve = (text) => text.replace(/\{\{([A-Za-z0-9_]{1,30})\}\}/g, (match, name) => variables[name] ?? match)

  const next = (description) => {
    check(open.length > 0, `No answer for: ${description}`)
    return open.shift()
  }

  const functions = {
    copyToClipboard(text) {
      check(typeof text === "string", "copyToClipboard needs a text")
      result.clipboard.push(text)
    },
    getVariable(name) {
      check(Object.hasOwn(variables, name), `The variable ${name} does not exist`)
      return String(variables[name])
    },
    htmlEncode(text) {
      check(typeof text === "string", "htmlEncode needs a text")
      const codes = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }
      return text.replace(/[&<>"']/g, (character) => codes[character])
    },
    prompt(message, prefill = "") {
      check(typeof message === "string" && message !== "", "prompt needs a message")
      check(typeof prefill === "string", "The suggestion must be a text")
      result.questions.push({ message: resolve(message), prefill })
      const answer = next(message)
      return answer === CANCEL ? null : answer
    },
    sendHttpRequest(url, options = {}) {
      const known = ["method", "headers", "body", "formData", "charset", "followRedirects"]
      for (const name of Object.keys(options)) {
        check(known.includes(name), `sendHttpRequest has no option ${name}`)
      }
      const { method = "GET", headers = {}, body, followRedirects = true } = options
      check(typeof url === "string" && /^https:\/\/[^\s/]+\//.test(url), "Invalid URL")
      check(body === undefined || typeof body === "string", "The body must be a text")
      check(Object.values(headers).every((value) => typeof value === "string"), "A header must be a text")
      const request = { url, method, headers: { ...headers }, body, followRedirects }
      result.requests.push(request)
      const answer = respond(request)
      if (answer.fails) {
        // As unpleasant as possible: a real error could contain the request.
        return { status: "networkError", networkError: JSON.stringify(request), response: null }
      }
      const { status, headers: received = {}, body: text = "" } = answer
      const lists = Object.fromEntries(Object.entries(received).map(([name, value]) => [name, [value]]))
      return {
        status: status < 400 ? "success" : "httpError",
        response: { statusCode: status, headers: lists, cookies: {}, body: text },
      }
    },
    showDialog(message, title = "", options) {
      check(typeof message === "string" && message !== "", "Without a message, no dialog is shown")
      check(typeof title === "string" && options === undefined, "Only a message and a title are expected")
      result.dialogs.push({ title, html: resolve(message) })
      return { result: "ok" }
    },
    showSelection(options, title = "") {
      check(Object.values(options).every((label) => typeof label === "string"), "Every label must be a text")
      check(Object.keys(options).length > 0, "Nothing to choose")
      result.selections.push({ title, labels: Object.values(options) })
      const answer = next(title)
      if (answer === CANCEL) {
        return null
      }
      const chosen = typeof answer === "number" ? Object.keys(options)[answer] : null
      check(chosen, `There is no option ${String(answer)}`)
      return chosen
    },
    uuidv4: () => randomUUID(),
  }

  const globals = {}
  for (const name of Object.keys(DOCUMENTATION)) {
    globals[name] = (...values) => {
      result.given.push({ name, values: structuredClone(values) })
      return functions[name](...values)
    }
  }
  // The new context has only the language itself and these functions: no `console`, `fetch`, `URL` or `require`.
  const context = vm.createContext(globals)
  vm.runInContext(change(SOURCES["shared.js"]), context, { filename: "shared.js" })
  vm.runInContext(source, context, { filename: script ?? "script.js" })
  check(open.length === 0, "The script asked less often than expected")
  return result
}

/** The text that somebody sees in a dialog. */
const textOf = ({ html }) =>
  html
    .replace(/<br>/g, "\n")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&amp;/g, "&")

module.exports = { CANCEL, DOCUMENTATION, SOURCES, run, textOf }
