// The script uses only what the documentation of Scriptable lists. While it runs, the replacements check this.
"use strict"

const assert = require("node:assert/strict")
const { readFileSync } = require("node:fs")
const { test } = require("node:test")
const h = require("./helpers.js")
const { API } = require("./scriptable.js")

const source = readFileSync(require.resolve("../Sammich.js"), "utf8")
const code = source.replace(/^\s*(\/\/|\/?\*).*$/gm, "")

test("every member of a global exists, also in lines that no test runs", () => {
  const members = [...code.matchAll(/(?<![\w.])([A-Za-z]+)\.([A-Za-z]+)/g)].filter(([, type]) => Object.hasOwn(API, type))
  assert.ok(members.some(([text]) => text === "Keychain.set"))
  for (const [text, type, name] of members) {
    assert.ok(API[type].static?.includes(name), `${text} is not in the documentation`)
  }
  const builtIn = ["Date"]
  for (const [, type] of code.matchAll(/new ([A-Z][A-Za-z]+)\(/g)) {
    assert.ok(builtIn.includes(type) || API[type]?.new, `new ${type}() is not in the documentation`)
  }
})

test("loads no code and logs nothing", () => {
  assert.doesNotMatch(code, /\b(importModule|require|eval|Function|console|iCloud|WebView)\b/)
})

for (const [name, addition] of [
  ["a method", "widget.addChart()"],
  ["a property", "widget.colour = SURFACE"],
  ["a static method", "Color.accent()"],
  ["reading a property", "void widget.width"],
  ["a read-only property", "SURFACE.hex = '#000000'"],
  ["an option", "widget.addProgress(5, { style: 'linear', colour: SURFACE })"],
  ["a global", "void new URL('https://sammich.example.com')"],
  ["console", "console.info('x')"],
]) {
  test(`the replacements refuse what does not exist: ${name}`, async () => {
    const phone = await h.connectedPhone()
    const line = "widget.refreshAfterDate = nextRefresh(state.timezone)"
    const change = (text) => text.replace(line, `${line}\n${addition}`)
    assert.notEqual(change(source), source)
    await assert.rejects(h.refresh(phone, "small", h.ok(), h.NOW, { change }), /documentation|Unknown|not defined/)
  })
}
