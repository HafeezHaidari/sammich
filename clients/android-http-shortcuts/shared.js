// Sammich: shared functions for the app HTTP Shortcuts on Android.
// Paste this whole text into "Global Scripting" in the settings of the app. See docs/guides/quick-logging.md.
//
// It only defines "sammich" and does nothing by itself, so it does not change your other shortcuts.

const sammich = (() => {
  const MAY_BE_STORED =
    "The meal may have been stored. Look at your dashboard before you tap again, otherwise it could be logged twice."
  const NOTHING_LOGGED = "Nothing was logged."

  // Texts

  /**
   * The app replaces {{name}} in dialogs with the value of a variable, also if it is in the name of a product.
   * Without two braces next to each other, it finds nothing to replace.
   */
  const plain = (text) => String(text).replace(/\{(?=\{)/g, "{ ")

  /** Dialogs read their text as HTML, but names and messages are only text. */
  function show(title, lines) {
    showDialog(lines.map((line) => htmlEncode(plain(line))).join("<br>"), title)
  }

  const isObject = (value) => typeof value === "object" && value !== null && !Array.isArray(value)

  function parse(text) {
    try {
      const value = JSON.parse(text)
      return isObject(value) ? value : null
    } catch (error) {
      return null
    }
  }

  // Connection

  /** Returns the address and the token, or shows what is wrong with them. Never shows their values. */
  function readConnection() {
    const address = getVariable("sammich_address").trim().replace(/\/$/, "")
    const token = getVariable("sammich_token").trim()
    if (!/^https:\/\/[^\s/?#@\\]+$/.test(address)) {
      show("Check the address", [
        "The variable sammich_address must look like https://sammich.example.com, with nothing after the name.",
      ])
      return null
    }
    if (!/^sammich_[A-Za-z0-9_-]+$/.test(token)) {
      show("Check the token", ["The variable sammich_token must contain a whole token. It starts with sammich_."])
      return null
    }
    return { address, token }
  }

  /** Sends one request, and never a second one. Returns `status`, which is null without an answer, `body` and `wait`. */
  function send(connection, method, path, body) {
    const headers = { Accept: "application/json", Authorization: `Bearer ${connection.token}` }
    // A redirect could lead the token to another server.
    const options = { method, headers, followRedirects: false }
    if (body) {
      headers["Content-Type"] = "application/json"
      options.body = JSON.stringify(body)
    }
    const result = sendHttpRequest(`${connection.address}/api/v1${path}`, options)
    if (result.status === "networkError" || !result.response) {
      return { status: null, body: null, wait: null }
    }
    const { statusCode, body: text, headers: received } = result.response
    // Parts of an answer are shown. If something in between repeats the request, the token stays out of it.
    const safeText = String(text).split(connection.token).join("(token)")
    const name = Object.keys(received || {}).find((key) => key.toLowerCase() === "retry-after")
    const seconds = name ? Number([received[name]].flat()[0]) : NaN
    return { status: statusCode, body: parse(safeText), wait: seconds > 0 ? seconds : null }
  }

  // Errors

  function waitingTime(seconds) {
    if (seconds === null || seconds > 24 * 60 * 60) {
      return "Wait 15 minutes"
    }
    const minutes = Math.ceil(seconds / 60)
    return `Wait ${minutes} ${minutes === 1 ? "minute" : "minutes"}`
  }

  /** The server names the fields that it refused. */
  function reasons(body) {
    const errors = body && Array.isArray(body.errors) ? body.errors.filter(isObject) : []
    const lines = errors.map(({ field, message }) => (field ? `${field}: ${message}` : String(message)))
    return lines.length > 0 ? lines : [(body && body.detail) || "The server gave no reason."]
  }

  /** Shows why a request failed. `isLogging` is true if it could have stored a meal. */
  function showFailure({ status, body, wait }, isLogging) {
    const nothing = isLogging ? [NOTHING_LOGGED] : []
    const unclear = isLogging ? [MAY_BE_STORED] : []
    if (status === null) {
      show("No answer", ["Your server did not answer. Check the internet connection of the phone.", ...unclear])
    } else if (status === 401) {
      show("Token does not work", [
        ...nothing,
        "Create a new token of the kind SHORTCUT and enter it in the variable sammich_token.",
        "Do not tap again before that. Repeated attempts block the login.",
      ])
    } else if (status === 403) {
      show("Token is not allowed", [
        ...nothing,
        "It has the wrong kind. Create one of the kind SHORTCUT and enter it in the variable sammich_token.",
      ])
    } else if (status === 429) {
      show("Too many failed attempts", [...nothing, `${waitingTime(wait)}, then check the token.`])
    } else if (status >= 400 && status < 500 && body && body.code) {
      show("Not accepted", [...nothing, ...reasons(body)])
    } else if (status >= 200 && status < 300) {
      show("Unusable answer", ["Something else than Sammich answered, for example the login page of a Wi-Fi.", ...unclear])
    } else {
      show(`Server error ${status}`, ["Your server or something in front of it has a problem.", ...unclear])
    }
  }

  // What is left

  function nutrientLine(label, unit, value) {
    // Only shown, never calculated: the server says what is left.
    if (value.remaining === null) {
      return `${label}: ${value.consumed}${unit} eaten`
    }
    const remaining = String(value.remaining)
    return remaining.startsWith("-")
      ? `${label}: ${remaining.slice(1)}${unit} over`
      : `${label}: ${remaining}${unit} left`
  }

  const NUTRIENTS = [
    ["kcal", "kcal", ""],
    ["Protein", "protein", " g"],
    ["Carbs", "carbs", " g"],
    ["Fat", "fat", " g"],
  ]

  /** One line per nutrient, or null if this is not the summary of a day. */
  function dayLines(day) {
    const isNumber = (value) => typeof value === "number"
    const isValue = (value) =>
      isObject(value) && isNumber(value.consumed) && (value.remaining === null || isNumber(value.remaining))
    if (!isObject(day) || !NUTRIENTS.every(([, name]) => isValue(day[name]))) {
      return null
    }
    return NUTRIENTS.map(([label, name, unit]) => nutrientLine(label, unit, day[name]))
  }

  function today() {
    const connection = readConnection()
    if (!connection) {
      return
    }
    const answer = send(connection, "GET", "/summary/today")
    const lines = answer.status === 200 ? dayLines(answer.body) : null
    if (!lines) {
      showFailure(answer, false)
      return
    }
    show("Today", lines)
  }

  // Logging

  /** Sends one meal. Every call has a new key, and there is only one call per tap. */
  function logItems(connection, items) {
    const answer = send(connection, "POST", "/meals", {
      idempotencyKey: uuidv4(),
      items: items.map(({ productId, amount }) => ({ productId, amount, unit: "BASE" })),
    })
    const isStored = answer.status === 200 || answer.status === 201
    const lines = isStored && answer.body ? dayLines(answer.body.day) : null
    if (!lines) {
      showFailure(answer, true)
      return
    }
    const warning = answer.body.possibleDuplicateOf
      ? [
          "You logged the same less than 10 minutes ago. This meal was stored too.",
          "If that was a mistake, delete one of them in your dashboard.",
          "",
        ]
      : []
    show(warning.length > 0 ? "Logged twice?" : "Logged", [...warning, ...lines])
  }

  /**
   * Reads an amount with at most two decimals, after a comma or a point. Everything else is refused, because
   * 1.234 means different numbers in different languages.
   */
  function parseAmount(text) {
    const typed = text.trim()
    if (!/^[0-9]{1,5}([.,][0-9]{1,2})?$/.test(typed)) {
      return null
    }
    const amount = Number(typed.replace(",", "."))
    return amount > 0 && amount <= 10000 ? amount : null
  }

  const unitOf = (product) => (product.basis === "ML" ? "ml" : "g")

  /** Asks until the amount is clear. Returns null if the dialog was cancelled. */
  function askAmount(product) {
    const question = `How many ${unitOf(product)} of ${product.name}?`
    const help = "Enter a number from 0.01 to 10000, such as 250 or 1.5, without a separator for thousands."
    const suggestion = typeof product.lastAmount === "number" ? String(product.lastAmount) : ""
    let typed = prompt(plain(question), suggestion)
    while (typed !== null) {
      const amount = parseAmount(typed)
      if (amount !== null) {
        return amount
      }
      typed = prompt(plain(`${help}\n\n${question}`), typed)
    }
    return null
  }

  /** Shows the products, the last logged ones first. Returns null if there is nothing to go on with. */
  function chooseProduct(connection) {
    const answer = send(connection, "GET", "/products?limit=20")
    const products = answer.status === 200 && answer.body ? answer.body.candidates : null
    if (!Array.isArray(products)) {
      showFailure(answer, false)
      return null
    }
    if (products.length === 0) {
      show("No products", ["There are no products yet. Save the first one with your AI app."])
      return null
    }
    // The key is the ID, so two products with the same name stay apart.
    const options = {}
    for (const product of products) {
      const brand = product.brand ? ` (${product.brand})` : ""
      const last = typeof product.lastAmount === "number" ? `, last ${product.lastAmount} ${unitOf(product)}` : ""
      options[product.id] = plain(`${product.name}${brand}${last}`)
    }
    const id = showSelection(options, "Which product?")
    return products.find((product) => product.id === id) || null
  }

  function logProduct() {
    const connection = readConnection()
    const product = connection && chooseProduct(connection)
    const amount = product && askAmount(product)
    if (amount) {
      logItems(connection, [{ productId: product.id, amount }])
    }
  }

  function logMeal(items) {
    const isId = (value) => /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(value)
    const isValid = ({ productId, amount }) => isId(productId) && typeof amount === "number" && amount > 0
    if (!Array.isArray(items) || items.length === 0 || !items.every((item) => isObject(item) && isValid(item))) {
      show("Check the script", [
        NOTHING_LOGGED,
        "Every line needs the ID of a product in quotes, and an amount without quotes and with a point: amount: 1.5",
      ])
      return
    }
    const connection = readConnection()
    if (connection) {
      logItems(connection, items)
    }
  }

  /** Copies the ID of a product, for the script of a fixed meal. */
  function copyProductId() {
    const connection = readConnection()
    const product = connection && chooseProduct(connection)
    if (product) {
      copyToClipboard(product.id)
      show("Copied", [`The ID of this product is on the clipboard: ${product.name}`])
    }
  }

  return { copyProductId, logMeal, logProduct, today }
})()
