// Sammich: shows what is left today on the Home Screen and the Lock Screen of the iPhone.
//
// Paste this file into a new script of the free app Scriptable (1.8.5 or newer) and run it there once.
// Guide: docs/guides/ios-widget.md
//
// It displays one answer of the server and calculates no nutrition value. The token is only in the Keychain
// and in the header of the request. Never pass it, or the text of an error, to anything else.

const PATH = "/api/v1/summary/today"
const TIMEOUT_SECONDS = 10
const REFRESH_MS = 15 * 60 * 1000
// For a 429 without a usable Retry-After. The server blocks for at most this long.
const DEFAULT_WAIT_MS = 15 * 60 * 1000
const MAX_TIME_MS = 8.64e15

// Two entries, so that a widget that is still running can never write back an old token.
const CONNECTION_KEY = "sammich.connection"
const HOLD_KEY = "sammich.hold"
const LAST_ANSWER_FILE = "sammich-last-answer.json"

const PREVIEWS = [
  ["Small", "small", (widget) => widget.presentSmall()],
  ["Medium", "medium", (widget) => widget.presentMedium()],
  ["Lock Screen: circular", "accessoryCircular", (widget) => widget.presentAccessoryCircular()],
  ["Lock Screen: rectangular", "accessoryRectangular", (widget) => widget.presentAccessoryRectangular()],
  ["Lock Screen: inline", "accessoryInline", (widget) => widget.presentAccessoryInline()],
]

// The colours of the dashboard, see dashboard/src/app/globals.css.
const SURFACE = dynamicColor("#ffffff", "#191919")
const TEXT = dynamicColor("#191919", "#efefef")
const MUTED = dynamicColor("#5c5c5c", "#a8a8a8")
const ACCENT = dynamicColor("#2370cd", "#6aabf1")
const TRACK = dynamicColor("#cce3fd", "#14345f")
const OVER = dynamicColor("#b42526", "#ff8a8a")
const OVER_TRACK = dynamicColor("#f7d5d5", "#552020")

if (config.runsInWidget) {
  Script.setWidget(buildWidget(config.widgetFamily, await load()))
} else {
  await openApp()
}
Script.complete()

// ---- Data ----

/**
 * What the widget shows: `summary` with the values of today or null, and `problem` if they are not new.
 * Sends at most one request.
 */
async function load() {
  let connection
  let hold
  try {
    connection = readConnection()
    hold = readKeychain(HOLD_KEY)
  } catch {
    return { summary: null, problem: "keychain" }
  }
  if (!connection) {
    return { summary: null, problem: "setup" }
  }

  // A hold belongs to one connection, so entering a token ends it.
  if (hold?.connection === connection.id) {
    if (hold.reason === "token" || hold.reason === "kind") {
      return { address: connection.address, summary: null, problem: hold.reason }
    }
    if (hold.until > Date.now()) {
      return withLastAnswer(connection, { problem: "wait", until: hold.until })
    }
  }

  const answer = await ask(connection.address, connection.token)
  if (answer.summary) {
    saveLastAnswer(connection.id, answer.summary)
    const isToday = isCurrent(answer.summary)
    return {
      address: connection.address,
      timezone: answer.summary.timezone,
      summary: isToday ? answer.summary : null,
      problem: isToday ? null : "otherDay",
    }
  }
  if (answer.status === 401 || answer.status === 403) {
    const reason = answer.status === 401 ? "token" : "kind"
    saveHold({ connection: connection.id, reason })
    return { address: connection.address, summary: null, problem: reason }
  }
  if (answer.status === 429) {
    saveHold({ connection: connection.id, reason: "wait", until: answer.until })
    return withLastAnswer(connection, { problem: "wait", until: answer.until })
  }
  return withLastAnswer(connection, { problem: answer.status ? "error" : "noAnswer", status: answer.status })
}

function withLastAnswer(connection, state) {
  const last = readLastAnswer(connection.id)
  return {
    ...state,
    address: connection.address,
    timezone: last?.timezone,
    summary: last && isCurrent(last) ? last : null,
  }
}

/**
 * Sends one request. `status` is missing without an answer, `summary` is null unless the answer can be used,
 * and `until` is the end of the wait after a 429.
 */
async function ask(address, token) {
  let request
  let body
  try {
    request = new Request(address + PATH)
    request.headers = { Accept: "application/json", Authorization: `Bearer ${token}` }
    request.timeoutInterval = TIMEOUT_SECONDS
    // Otherwise the token could reach another server.
    request.onRedirect = () => null
    body = await request.loadString()
  } catch {
    // The error is dropped, because it can contain the request. There can still be a status.
  }
  const response = request?.response
  const status = response?.statusCode
  return {
    status,
    summary: status === 200 ? parseSummary(body) : null,
    until: status === 429 ? endOfWait(response.headers) : undefined,
  }
}

/** Retry-After has seconds or a date. */
function endOfWait(headers) {
  const now = Date.now()
  const name = Object.keys(headers ?? {}).find((key) => key.toLowerCase() === "retry-after")
  const value = name === undefined ? "" : String(headers[name]).trim()
  const until = /^\d+$/.test(value) ? now + Number(value) * 1000 : Date.parse(value)
  return until > now && until <= MAX_TIME_MS ? until : now + DEFAULT_WAIT_MS
}

/** Returns only the fields that are shown, or null if the text is not a day summary. */
function parseSummary(text) {
  try {
    const { date, timezone, updatedAt, kcal, protein, carbs, fat } = JSON.parse(text)
    const nutrients = { kcal, protein, carbs, fat }
    for (const [name, value] of Object.entries(nutrients)) {
      const { consumed, target, remaining, percent } = value
      const goal = [target, remaining, percent]
      if (!Number.isFinite(consumed) || !(goal.every(Number.isFinite) || goal.every((part) => part === null))) {
        return null
      }
      nutrients[name] = { consumed, target, remaining, percent }
    }
    // Throws if the iPhone does not know the timezone.
    dateIn(timezone, Date.now())
    const isValid =
      typeof timezone === "string" &&
      /^\d{4}-\d{2}-\d{2}$/.test(date) &&
      typeof updatedAt === "string" &&
      Number.isFinite(Date.parse(updatedAt))
    return isValid ? { date, timezone, updatedAt, ...nutrients } : null
  } catch {
    return null
  }
}

function isCurrent(summary) {
  return summary.date === dateIn(summary.timezone, Date.now())
}

// ---- Storage ----

/** Returns null if there is no usable entry. Throws if the Keychain cannot be read, for example while locked. */
function readKeychain(key) {
  if (!Keychain.contains(key)) {
    return null
  }
  const value = Keychain.get(key)
  try {
    return JSON.parse(value)
  } catch {
    return null
  }
}

function readConnection() {
  const connection = readKeychain(CONNECTION_KEY)
  const isUsable = ["id", "address", "token"].every((name) => typeof connection?.[name] === "string")
  return isUsable ? connection : null
}

function saveHold(hold) {
  try {
    Keychain.set(HOLD_KEY, JSON.stringify(hold))
  } catch {
    if (hold.reason !== "wait") {
      // Without a note, the next refresh would send the refused token again and block the login.
      try {
        Keychain.remove(CONNECTION_KEY)
      } catch {
        // Nothing else can be done.
      }
    }
  }
}

function lastAnswerFile() {
  // Not in iCloud and not visible in the app Files.
  const files = FileManager.local()
  return { files, path: files.joinPath(files.libraryDirectory(), LAST_ANSWER_FILE) }
}

function saveLastAnswer(connection, summary) {
  try {
    const { files, path } = lastAnswerFile()
    files.writeString(path, JSON.stringify({ connection, summary }))
  } catch {
    // The new values can still be shown.
  }
}

/** Returns null if the file is missing, damaged or from another connection. */
function readLastAnswer(connection) {
  try {
    const { files, path } = lastAnswerFile()
    if (!files.fileExists(path)) {
      return null
    }
    const stored = JSON.parse(files.readString(path))
    return stored.connection === connection ? parseSummary(JSON.stringify(stored.summary)) : null
  } catch {
    return null
  }
}

function removeEverything() {
  // The connection is last, because without it this script offers only the setup and no second try.
  const { files, path } = lastAnswerFile()
  if (files.fileExists(path)) {
    files.remove(path)
  }
  for (const key of [HOLD_KEY, CONNECTION_KEY]) {
    if (Keychain.contains(key)) {
      Keychain.remove(key)
    }
  }
}

// ---- Setup inside of the app ----

async function openApp() {
  let connection
  let hold
  try {
    connection = readConnection()
    hold = readKeychain(HOLD_KEY)
  } catch {
    await tell("Cannot read the Keychain", "Unlock the iPhone and run this script again.")
    return
  }
  if (!connection) {
    await setUp(null, null)
    return
  }

  const isRefused = hold?.connection === connection.id && hold.reason !== "wait"
  const menu = new Alert()
  menu.title = "Sammich"
  menu.message = isRefused
    ? "The token does not work. Choose Change connection and enter a new one."
    : `Connected to ${connection.address}`
  menu.addAction("Preview")
  menu.addAction("Change connection")
  menu.addDestructiveAction("Remove everything")
  menu.addCancelAction("Cancel")
  switch (await menu.presentAlert()) {
    case 0:
      return preview()
    case 1:
      return setUp(connection, hold)
    case 2:
      return confirmRemoval()
  }
}

async function preview() {
  const menu = new Alert()
  menu.title = "Preview"
  menu.message = "The Lock Screen can look different from the preview."
  for (const [title] of PREVIEWS) {
    menu.addAction(title)
  }
  menu.addCancelAction("Cancel")
  const choice = await menu.presentAlert()
  if (choice >= 0) {
    const [, family, present] = PREVIEWS[choice]
    await present(buildWidget(family, await load()))
  }
}

/** Asks until a connection works or the user cancels. The existing connection stays until then. */
async function setUp(connection, hold) {
  let address = connection?.address ?? ""
  const isWaiting = hold && hold.connection === connection?.id && hold.reason === "wait"
  let wait = isWaiting ? { address, until: hold.until } : null

  while (true) {
    const form = new Alert()
    form.title = "Connect to Sammich"
    form.message = "Enter the address of your server and a token of the kind WIDGET."
    form.addTextField("https://sammich.example.com", address).setURLKeyboard()
    form.addSecureTextField("Token", "")
    form.addAction("Connect")
    form.addCancelAction("Cancel")
    if ((await form.presentAlert()) === -1) {
      return
    }

    const input = checkAddress(form.textFieldValue(0))
    const token = form.textFieldValue(1).trim()
    // Only a valid address is shown again. Anything else could be a token in the wrong field.
    address = input.address ?? ""
    let problem = input.problem ?? checkToken(token)
    if (!problem && wait?.address === address && wait.until > Date.now()) {
      problem = waitText(wait.until)
    }
    if (!problem) {
      const answer = await ask(address, token)
      if (answer.summary) {
        problem = saveConnection(address, token, answer.summary)
        if (!problem) {
          await tell("Connected", "Now add the widget to your Home Screen or Lock Screen and choose this script.")
          return
        }
      } else {
        if (answer.status === 429) {
          wait = { address, until: answer.until }
        }
        problem = explain(answer)
      }
    }

    const alert = new Alert()
    alert.title = "Not connected"
    alert.message = connection ? `${problem}\n\nThe existing connection was not changed.` : problem
    alert.addAction("Try again")
    alert.addCancelAction("Cancel")
    if ((await alert.presentAlert()) === -1) {
      return
    }
  }
}

/** Returns `address` or `problem`. The messages never repeat the input, which can contain a password or token. */
function checkAddress(input) {
  const text = input.trim()
  if (text === "") {
    return { problem: "Enter the address of your server." }
  }
  if (!/^https:\/\//i.test(text)) {
    return { problem: "The address must start with https://" }
  }
  const [, server, rest] = /^([^/?#]*)([^]*)$/.exec(text.slice("https://".length))
  if (server.includes("@")) {
    return { problem: "The address must not contain a user name or password." }
  }
  if (rest.includes("?")) {
    return { problem: "The address must not contain a query. Remove the question mark and everything after it." }
  }
  if (rest !== "" && rest !== "/") {
    return { problem: "The address must not contain a path. Remove everything after the name of the server." }
  }
  if (!/^([\p{L}\p{N}_-]+(\.[\p{L}\p{N}_-]+)*\.?|\[[0-9a-f:.]+\])(:\d{1,5})?$/iu.test(server)) {
    return { problem: "The address is not valid. It looks like https://sammich.example.com" }
  }
  return { address: `https://${server.toLowerCase()}` }
}

function checkToken(token) {
  if (token === "") {
    return "Enter a token."
  }
  // Saves a failed attempt, which counts towards the block of the login.
  if (!/^sammich_[A-Za-z0-9_-]+$/.test(token)) {
    return "This is not a token of Sammich. It starts with sammich_ and has no spaces. Copy it again."
  }
  return null
}

function explain({ status, until }) {
  if (status === undefined) {
    return "The server did not answer. Check the address and your connection to the internet."
  }
  if (status === 200) {
    return "The answer of this server cannot be used. Check whether the address belongs to Sammich."
  }
  if (status === 401) {
    return "The token does not work. Check that you copied all of it, or create a new one."
  }
  if (status === 403) {
    return "This token is not allowed to read the day. Create one of the kind WIDGET."
  }
  if (status === 429) {
    return waitText(until)
  }
  if (status >= 300 && status < 400) {
    return "This address leads to another one. For safety, the token was not sent there. Enter the final address."
  }
  return `The server answered with the error ${status}. Try again later.`
}

function waitText(until) {
  return `There were too many failed attempts. The server accepts new ones after ${formatTime(until)}.`
}

/** Returns the problem, if there is one. */
function saveConnection(address, token, summary) {
  const id = UUID.string()
  try {
    Keychain.set(CONNECTION_KEY, JSON.stringify({ id, address, token }))
  } catch {
    return "The connection works, but it could not be saved in the Keychain."
  }
  saveLastAnswer(id, summary)
  return null
}

async function confirmRemoval() {
  const alert = new Alert()
  alert.title = "Remove everything?"
  alert.message =
    "This removes the address, the token and the last answer from this iPhone. " +
    "The token stays valid until you revoke it in Sammich."
  alert.addDestructiveAction("Remove")
  alert.addCancelAction("Cancel")
  if ((await alert.presentAlert()) !== 0) {
    return
  }
  try {
    removeEverything()
  } catch {
    await tell("Not everything was removed", "Run this script again and repeat it.")
    return
  }
  await tell("Removed", "You can now remove the widget and this script.")
}

async function tell(title, message) {
  const alert = new Alert()
  alert.title = title
  alert.message = message
  alert.addAction("OK")
  await alert.presentAlert()
}

// ---- Widget ----

function buildWidget(family, state) {
  const widget = new ListWidget()
  widget.refreshAfterDate = nextRefresh(state.timezone)
  if (state.address) {
    widget.url = state.address
  }
  switch (family) {
    case "accessoryInline":
      buildInline(widget, state)
      break
    case "accessoryCircular":
      buildCircular(widget, state)
      break
    case "accessoryRectangular":
      buildRectangular(widget, state)
      break
    case "small":
      buildSmall(widget, state)
      break
    default:
      buildMedium(widget, state)
  }
  return widget
}

function buildSmall(widget, state) {
  widget.backgroundColor = SURFACE
  widget.setPadding(12, 12, 12, 12)
  if (!state.summary) {
    addProblem(widget, state)
    return
  }
  const { kcal, protein, carbs, fat } = state.summary
  addEnergy(widget, kcal, state, 122)
  widget.addSpacer(null)
  for (const [name, value] of [["Protein", protein], ["Carbs", carbs], ["Fat", fat]]) {
    addMacro(widget, name, value, state)
  }
  widget.addSpacer(null)
  addText(widget, timeOfData(state), 10, state.problem ? TEXT : MUTED)
}

function buildMedium(widget, state) {
  widget.backgroundColor = SURFACE
  widget.setPadding(14, 16, 12, 16)
  if (!state.summary) {
    addProblem(widget, state)
    return
  }
  const { kcal, protein, carbs, fat } = state.summary
  const columns = widget.addStack()
  const left = columns.addStack()
  left.layoutVertically()
  addEnergy(left, kcal, state, 126)
  if (kcal.target !== null) {
    left.addSpacer(4)
    addText(left, `${formatNumber(kcal.consumed)} of ${formatNumber(kcal.target)} kcal eaten`, 10, MUTED)
  }
  columns.addSpacer(16)
  const right = columns.addStack()
  right.layoutVertically()
  right.spacing = 6
  for (const [name, value] of [["Protein", protein], ["Carbs", carbs], ["Fat", fat]]) {
    const macro = right.addStack()
    macro.layoutVertically()
    macro.spacing = 2
    addMacro(macro, name, value, state)
    addBar(macro, value, state, 140, 4)
  }
  widget.addSpacer(null)
  const reason = state.problem ? ` · ${reasonOfProblem(state)}` : ""
  addText(widget, timeOfData(state) + reason, 10, state.problem ? TEXT : MUTED)
}

function buildRectangular(widget, state) {
  widget.setPadding(0, 0, 0, 0)
  if (!state.summary) {
    const { title, short } = describeProblem(state)
    addText(widget, title, 14, null, true)
    addText(widget, short, 12, null).lineLimit = 2
    return
  }
  const { kcal, protein } = state.summary
  addText(widget, sentence(kcal, "kcal"), 15, null, true)
  if (kcal.percent !== null) {
    addLockScreenProgress(widget, kcal.percent, "linear", 4).size = new Size(150, 4)
  }
  addText(widget, `Protein ${sentence(protein, "g")}`, 12, null)
  addText(widget, timeOfData(state), 12, null)
}

/** No space for the time. The day is there, because iOS can leave the widget unchanged over midnight. */
function buildCircular(widget, state) {
  widget.setPadding(0, 0, 0, 0)
  const kcal = state.summary?.kcal
  let circle
  if (kcal && kcal.percent !== null) {
    circle = addLockScreenProgress(widget, kcal.percent, "circular", 5)
  } else {
    widget.addAccessoryWidgetBackground = true
    circle = widget.addStack()
  }
  circle.size = new Size(64, 64)
  circle.layoutVertically()
  circle.setPadding(8, 8, 8, 8)
  circle.addSpacer(null)
  if (kcal) {
    const { amount, word } = describe(kcal)
    const day = formatWeekday(state.summary)
    addCentered(circle, state.problem ? `Old ${day}` : day, 9)
    addCentered(circle, amount, 16, true)
    addCentered(circle, word, 9)
  } else {
    const { circular } = describeProblem(state)
    for (const line of circular) {
      addCentered(circle, line, 11, true)
    }
  }
  circle.addSpacer(null)
}

/** Shows only one text, and iOS cuts off its end. */
function buildInline(widget, state) {
  if (!state.summary) {
    widget.addText(`Sammich: ${describeProblem(state).inline}`)
    return
  }
  const old = state.problem ? "Old: " : ""
  widget.addText(`${old}${sentence(state.summary.kcal, "kcal")} · ${formatTimeOf(state.summary)}`)
}

function addEnergy(parent, kcal, state, width) {
  const { amount, word, isOver } = describe(kcal)
  const color = valueColor(isOver, state)
  addText(parent, amount, 28, color, true)
  addText(parent, `kcal ${word}`, 12, color)
  if (kcal.percent !== null) {
    parent.addSpacer(4)
    addBar(parent, kcal, state, width, 6)
  }
}

function addMacro(parent, name, value, state) {
  const row = parent.addStack()
  row.centerAlignContent()
  addText(row, name, 11, MUTED)
  row.addSpacer(null)
  addText(row, sentence(value, "g"), 11, valueColor(describe(value).isOver, state), true)
}

function addBar(parent, { percent, remaining }, state, width, height) {
  if (percent === null) {
    return
  }
  const isOver = remaining < 0
  const row = parent.addStack()
  row.addProgress(percent, {
    style: "linear",
    progressColor: state.problem ? MUTED : isOver ? OVER : ACCENT,
    trackColor: isOver ? OVER_TRACK : TRACK,
    thickness: height,
  }).size = new Size(width, height)
  row.addSpacer(null)
}

/** iOS replaces colours on the Lock Screen and keeps only how bright and opaque they are. */
function addLockScreenProgress(widget, percent, style, thickness) {
  return widget.addProgress(percent, {
    style,
    progressColor: Color.white(),
    trackColor: new Color("#ffffff", 0.3),
    thickness,
  })
}

function addProblem(widget, state) {
  const { title, text } = describeProblem(state)
  addText(widget, title, 15, TEXT, true).lineLimit = 2
  widget.addSpacer(4)
  addText(widget, text, 12, MUTED).lineLimit = 5
  widget.addSpacer(null)
}

function addText(parent, content, size, color, isBold = false) {
  const text = parent.addText(content)
  text.font = isBold ? Font.boldSystemFont(size) : Font.systemFont(size)
  text.lineLimit = 1
  text.minimumScaleFactor = 0.5
  if (color) {
    text.textColor = color
  }
  return text
}

function addCentered(parent, content, size, isBold = false) {
  const row = parent.addStack()
  row.addSpacer(null)
  addText(row, content, size, null, isBold)
  row.addSpacer(null)
}

function dynamicColor(light, dark) {
  return Color.dynamic(new Color(light), new Color(dark))
}

function valueColor(isOver, state) {
  if (state.problem) {
    return MUTED
  }
  return isOver ? OVER : TEXT
}

// ---- Texts ----

/** The number without a sign, and what it means. */
function describe({ consumed, remaining }) {
  if (remaining === null) {
    return { amount: formatNumber(consumed), word: "eaten", isOver: false }
  }
  const isOver = remaining < 0
  return { amount: formatNumber(remaining), word: isOver ? "over" : "left", isOver }
}

function sentence(value, unit) {
  const { amount, word } = describe(value)
  return `${amount} ${unit} ${word}`
}

function timeOfData(state) {
  return `${state.problem ? "Old:" : "As of"} ${formatTimeOf(state.summary)}`
}

/** Why the values are old, for the line below them. */
function reasonOfProblem(state) {
  switch (state.problem) {
    case "wait":
      return `Paused until ${formatTime(state.until, state.timezone)}`
    case "error":
      return state.status === 200 ? "Unusable answer" : `Server error ${state.status}`
    default:
      return "No connection"
  }
}

/** For states without values. */
function describeProblem(state) {
  switch (state.problem) {
    case "setup":
      return {
        title: "Not set up",
        text: "Open Scriptable and run this script.",
        short: "Run this script in Scriptable.",
        circular: ["Not", "set up"],
        inline: "not set up",
      }
    case "keychain":
      return {
        title: "Cannot read the token",
        text: "Unlock the iPhone and wait for the next refresh.",
        short: "Unlock the iPhone and wait.",
        circular: ["Locked"],
        inline: "locked",
      }
    case "token":
      return {
        title: "Token does not work",
        text: "Create a new token. Then run this script in Scriptable and choose Change connection.",
        short: "Enter a new one in Scriptable.",
        circular: ["New", "token", "needed"],
        inline: "new token needed",
      }
    case "kind":
      return {
        title: "Token is not allowed",
        text: "Create one of the kind WIDGET. Then run this script in Scriptable and choose Change connection.",
        short: "Enter one of the kind WIDGET.",
        circular: ["New", "token", "needed"],
        inline: "new token needed",
      }
    case "otherDay":
      return noValues("The answer was for another day.")
    default:
      return noValues(`${reasonOfProblem(state)}.`)
  }
}

function noValues(reason) {
  return {
    title: "No values for today",
    text: `${reason} The widget tries again by itself.`,
    short: reason,
    circular: ["No", "values"],
    inline: "no values for today",
  }
}

// ---- Numbers and time ----

/** The languages of the iPhone, for numbers and times. Undefined means the default. */
function languages() {
  try {
    return Intl.getCanonicalLocales(Device.preferredLanguages())
  } catch {
    return undefined
  }
}

/** Without a sign, because "over" or "left" follows. */
function formatNumber(value) {
  return new Intl.NumberFormat(languages(), { signDisplay: "never" }).format(value)
}

function formatTimeOf(summary) {
  return formatTime(Date.parse(summary.updatedAt), summary.timezone)
}

function formatWeekday(summary) {
  return weekday(Date.parse(summary.updatedAt), summary.timezone)
}

/** For example "Tue 18:42". Without a timezone, in that of the iPhone. The weekday is English like all texts. */
function formatTime(milliseconds, timezone) {
  const time = new Intl.DateTimeFormat(languages(), {
    timeZone: intlTimezone(timezone),
    hour: "numeric",
    minute: "2-digit",
  }).format(new Date(milliseconds))
  return `${weekday(milliseconds, timezone)} ${time}`
}

function weekday(milliseconds, timezone) {
  return new Intl.DateTimeFormat("en", { timeZone: intlTimezone(timezone), weekday: "short" }).format(
    new Date(milliseconds),
  )
}

/** The day in a timezone, as the API writes it: 2026-12-29. */
function dateIn(timezone, milliseconds) {
  const parts = new Intl.DateTimeFormat("en", {
    timeZone: intlTimezone(timezone),
    calendar: "gregory",
    numberingSystem: "latn",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date(milliseconds))
  const part = (type) => parts.find((candidate) => candidate.type === type).value
  return `${part("year")}-${part("month")}-${part("day")}`
}

/** Java also accepts offsets such as "UTC+02:00" and "Z", which Intl knows only as "+02:00" and "UTC". */
function intlTimezone(timezone) {
  return timezone === "Z" ? "UTC" : timezone?.replace(/^(?:UTC|GMT|UT)(?=[+-])/, "")
}

/** In 15 minutes, or when the next day starts on the server if that is earlier. */
function nextRefresh(timezone) {
  const now = Date.now()
  let after = now + REFRESH_MS
  if (timezone) {
    const today = dateIn(timezone, now)
    if (dateIn(timezone, after) !== today) {
      // Searches for the change of the date, because a day does not always start at 00:00.
      let before = now
      while (after - before > 1) {
        const middle = Math.floor((before + after) / 2)
        if (dateIn(timezone, middle) === today) {
          before = middle
        } else {
          after = middle
        }
      }
    }
  }
  return new Date(after)
}
