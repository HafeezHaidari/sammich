// Invented replacements for the globals of Scriptable. They accept only what its documentation lists, see
// scriptable-api.json, and record everything that the script gives to them.
"use strict"

const { randomUUID } = require("node:crypto")
const { readFileSync } = require("node:fs")
const { join } = require("node:path")
const vm = require("node:vm")
const API = require("./scriptable-api.json")

const SCRIPT_PATH = join(__dirname, "..", "Sammich.js")
// Scriptable also runs a script as the body of an asynchronous function. Lines keep their numbers.
const compile = (source) => new vm.Script(`(async () => {${source}\n})()`, { filename: SCRIPT_PATH })
const source = readFileSync(SCRIPT_PATH, "utf8")
const script = compile(source)

/** Members of Scriptable that the script has used in any run: "Type.member" to the page of the documentation. */
const usedMembers = new Map()

/** What stays on the iPhone between two runs. */
function createPhone() {
  return { keychain: new Map(), files: new Map() }
}

/**
 * Runs the real script once.
 *
 * - `phone`: storage from `createPhone`
 * - `now`: time in milliseconds, or an object with `now` that can change while the script runs
 * - `family`: size of the widget. Without it, the script runs inside of the app.
 * - `respond(request)`: returns `{ status, headers, body }`, `{ redirect }` or `{ fails }`, also as a promise
 * - `answers`: for each alert, the title of the chosen action, or `[title, ...texts of the fields]`
 * - `broken`: members such as "Keychain.set" that throw
 * - `change(source)`: runs a changed script, only to prove that a test notices a mistake
 */
async function run(options) {
  const { phone, now, family = null, respond, answers = [], languages = ["en-GB"], broken = [], change } = options
  const clock = typeof now === "object" ? now : { now }
  const result = { requests: [], alerts: [], previews: [], given: [], widget: null, completed: false }
  const openAnswers = [...answers]

  const targets = new WeakMap()

  const give = (member, values) => result.given.push({ member, values })

  /** Wraps an object, so that only documented members work. */
  function guard(type, target, isStatic = false) {
    const api = API[type]
    const callable = (isStatic ? api.static : api.methods) ?? []
    const writable = isStatic ? [] : (api.properties ?? [])
    const readable = [...writable, ...(isStatic ? [] : (api.readOnly ?? []))]
    const guarded = new Proxy(target, {
      get(object, name) {
        if (typeof name === "symbol") {
          return object[name]
        }
        const member = `${type}.${name}`
        if (!callable.includes(name) && !readable.includes(name)) {
          throw new Error(`${member} is not in the documentation of Scriptable`)
        }
        usedMembers.set(member, api.page)
        if (readable.includes(name) || type === "config") {
          return object[name]
        }
        if (typeof object[name] !== "function") {
          throw new Error(`${member} has no replacement in the tests`)
        }
        return (...values) => {
          give(member, values)
          if (broken.includes(member)) {
            throw new Error(`${member} is broken`)
          }
          return object[name](...values)
        }
      },
      set(object, name, value) {
        const member = `${type}.${name}`
        if (!writable.includes(name)) {
          throw new Error(`${member} cannot be set according to the documentation of Scriptable`)
        }
        usedMembers.set(member, api.page)
        give(member, [value])
        object[name] = value
        return true
      },
    })
    targets.set(guarded, target)
    return guarded
  }

  /** A global that can be called with `new` only if the documentation says so. */
  function globalClass(type, create, statics = {}) {
    const guarded = guard(type, statics, true)
    return new Proxy(function () {}, {
      get: (_, name) => guarded[name],
      set: (_, name) => {
        throw new Error(`${type}.${String(name)} cannot be set`)
      },
      construct(_, values) {
        if (!API[type].new || !create) {
          throw new Error(`new ${type}() is not in the documentation of Scriptable`)
        }
        usedMembers.set(`new ${type}`, API[type].page)
        give(`new ${type}`, values)
        return create(...values)
      },
      apply() {
        throw new Error(`${type} needs "new"`)
      },
    })
  }

  // Widgets

  function check(isValid, message) {
    if (!isValid) {
      throw new Error(message)
    }
  }

  const isLength = (value) => Number.isFinite(value) && value >= 0

  function container(type, kind) {
    const node = { kind, children: [], isVertical: kind === "widget" }
    const add = (child) => {
      node.children.push(child)
      return child
    }
    return Object.assign(node, {
      addText(text) {
        check(typeof text === "string" && text !== "", "addText needs a text")
        return guard("WidgetText", add({ kind: "text", text }))
      },
      addStack: () => guard("WidgetStack", add(container("WidgetStack", "stack"))),
      addSpacer(length) {
        check(length === null || isLength(length), "addSpacer needs a length or null")
        return guard("WidgetSpacer", add({ kind: "spacer", length }))
      },
      addProgress(value, options = {}) {
        check(Number.isFinite(value), "addProgress needs a number")
        for (const name of Object.keys(options)) {
          check(["style", "progressColor", "trackColor", "thickness"].includes(name), `Unknown option ${name}`)
        }
        check(["circular", "linear"].includes(options.style), "Unknown style")
        const stack = container("WidgetStack", "progress")
        return guard("WidgetStack", add(Object.assign(stack, { value: Math.min(100, Math.max(0, value)), options })))
      },
      setPadding(...sides) {
        check(sides.length === 4 && sides.every(isLength), "setPadding needs four numbers")
        node.padding = sides
      },
      layoutVertically() {
        check(type === "WidgetStack", "Only stacks can change their layout")
        node.isVertical = true
      },
      centerAlignContent() {},
    })
  }

  const present = (family) =>
    async function () {
      result.previews.push({ family, widget: this })
    }

  const ListWidget = globalClass("ListWidget", () => {
    const node = container("ListWidget", "widget")
    return guard(
      "ListWidget",
      Object.assign(node, {
        presentSmall: present("small").bind(node),
        presentMedium: present("medium").bind(node),
        presentAccessoryCircular: present("accessoryCircular").bind(node),
        presentAccessoryRectangular: present("accessoryRectangular").bind(node),
        presentAccessoryInline: present("accessoryInline").bind(node),
      }),
    )
  })

  function createColor(hex, alpha = 1) {
    check(/^#[0-9a-f]{6}$/.test(hex) && alpha >= 0 && alpha <= 1, "Invalid colour")
    return guard("Color", { hex, alpha })
  }
  const Color = globalClass("Color", createColor, {
    white: () => createColor("#ffffff"),
    dynamic: (light, dark) => guard("Color", { hex: `${light.hex}/${dark.hex}`, alpha: 1 }),
  })
  const createFont = (style) => (size) => {
    check(size > 0, "Invalid size of a font")
    return guard("Font", { style, size })
  }
  const Font = globalClass("Font", null, { systemFont: createFont("normal"), boldSystemFont: createFont("bold") })
  const Size = globalClass("Size", (width, height) => guard("Size", { width, height }))

  // Requests

  const ALLOW_REDIRECT = (request) => request

  function createRequest(url) {
    check(/^https:\/\/[^\s/]+\//.test(url), "Invalid URL")
    const target = { url, method: "GET", headers: {}, timeoutInterval: 60, onRedirect: ALLOW_REDIRECT }
    const request = guard("Request", target)
    target.loadString = async () => {
      let sent = request
      while (true) {
        const { url, method, headers, timeoutInterval } = sent
        result.requests.push({ url, method, headers: { ...headers }, timeoutInterval })
        const answer = await respond({ url, method, headers: { ...headers }, timeoutInterval })
        if (answer.redirect) {
          const next = createRequest(answer.redirect)
          next.headers = headers
          const allowed = target.onRedirect(next)
          if (allowed) {
            sent = allowed
            continue
          }
        }
        const status = answer.redirect ? 302 : answer.status
        if (status !== undefined) {
          target.response = { url, statusCode: status, headers: answer.headers ?? {} }
        }
        if (answer.fails) {
          // As unpleasant as possible: real errors can also contain the request.
          throw new Error(`Failed: ${url} ${JSON.stringify(headers)}`)
        }
        return answer.body ?? ""
      }
    }
    return request
  }

  // Dialogs

  const Alert = globalClass("Alert", () => {
    const actions = []
    const fields = []
    const addField = (isSecure) => (placeholder, text) => {
      check(typeof placeholder === "string" && typeof text === "string", "A field needs two texts")
      const field = { placeholder, text, isSecure, setURLKeyboard() {} }
      fields.push(field)
      return guard("TextField", field)
    }
    const alert = {
      addAction: (title) => void actions.push({ title }),
      addDestructiveAction: (title) => void actions.push({ title }),
      addCancelAction: (title) => void (alert.cancel = title),
      addTextField: addField(false),
      addSecureTextField: addField(true),
      textFieldValue: (index) => fields[index].text,
      async presentAlert() {
        const shown = {
          title: alert.title,
          message: alert.message,
          actions: actions.map(({ title }) => title),
          fields: fields.map(({ text }) => text),
        }
        result.alerts.push(shown)
        check(openAnswers.length > 0, `No answer for the alert "${alert.title}": ${alert.message}`)
        const [choice, ...texts] = [openAnswers.shift()].flat()
        texts.forEach((text, index) => {
          fields[index].text = text
        })
        if (choice === alert.cancel) {
          return -1
        }
        const index = shown.actions.indexOf(choice)
        check(index >= 0, `The alert "${alert.title}" has no action "${choice}"`)
        return index
      },
    }
    return guard("Alert", alert)
  })

  // Storage

  const { keychain, files } = phone
  const Keychain = globalClass("Keychain", null, {
    contains: (key) => keychain.has(key),
    get(key) {
      check(keychain.has(key), "No such key")
      return keychain.get(key)
    },
    set(key, value) {
      check(typeof key === "string" && typeof value === "string", "The Keychain stores only texts")
      keychain.set(key, value)
    },
    remove: (key) => void keychain.delete(key),
  })
  const localFiles = guard("FileManager", {
    libraryDirectory: () => "/local/library",
    joinPath: (left, right) => `${left}/${right}`,
    fileExists: (path) => files.has(path),
    readString(path) {
      check(files.has(path), "No such file")
      return files.get(path)
    },
    writeString(path, content) {
      check(typeof content === "string", "Only texts can be written")
      files.set(path, content)
    },
    remove(path) {
      check(files.has(path), "No such file")
      files.delete(path)
    },
  })

  // Everything else

  const log = (...values) => void values
  const globals = {
    Alert,
    Color,
    Font,
    Keychain,
    ListWidget,
    Request: globalClass("Request", createRequest),
    Size,
    FileManager: globalClass("FileManager", null, { local: () => localFiles }),
    Device: globalClass("Device", null, { preferredLanguages: () => languages }),
    UUID: globalClass("UUID", null, { string: () => randomUUID() }),
    Script: globalClass("Script", null, {
      setWidget: (widget) => void (result.widget = targets.get(widget)),
      complete: () => void (result.completed = true),
    }),
    config: guard("config", { runsInApp: family === null, runsInWidget: family !== null, widgetFamily: family }, true),
    console: guard("console", { log, warn: log, error: log, logError: log }, true),
    clock,
  }
  // The new context has only the language itself: no `URL`, `fetch`, `process` or `require`, like Scriptable.
  const context = vm.createContext(globals)
  vm.runInContext(
    `{
      const clock = globalThis.clock
      delete globalThis.clock
      globalThis.Date = class extends Date {
        constructor(...values) {
          super(...(values.length > 0 ? values : [clock.now]))
        }
        static now() {
          return clock.now
        }
      }
    }`,
    context,
  )
  await (change ? compile(change(source)) : script).runInContext(context)
  check(openAnswers.length === 0, "The script showed fewer alerts than expected")
  return result
}

/** The widget as text: one line per row, progress as "[linear 66%]". */
function textOf(node) {
  if (node.kind === "text") {
    return node.text
  }
  if (node.kind === "spacer") {
    return ""
  }
  const children = node.children.map(textOf).filter((text) => text !== "")
  if (node.kind === "progress") {
    children.unshift(`[${node.options.style} ${node.value}%]`)
  }
  const isRow = !node.isVertical && children.every((text) => !text.includes("\n"))
  return children.join(isRow ? " " : "\n")
}

/** All elements of a widget in their order. */
function elementsOf(node) {
  return [node, ...(node.children ?? []).flatMap(elementsOf)]
}

module.exports = { API, createPhone, elementsOf, run, textOf, usedMembers }
