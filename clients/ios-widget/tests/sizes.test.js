"use strict"

const assert = require("node:assert/strict")
const { test } = require("node:test")
const h = require("./helpers.js")
const { elementsOf } = require("./scriptable.js")

const { goal, noGoal } = h

const CASES = {
  "all targets": {
    values: { kcal: goal(1450, 2200, 750, 66), protein: goal(98.5, 150, 51.5, 66), carbs: goal(160, 200, 40, 80), fat: goal(48.2, 70, 21.8, 69) },
    small: "750\nkcal left\n[linear 66%]\nProtein 51.5 g left\nCarbs 40 g left\nFat 21.8 g left",
    medium:
      "750\nkcal left\n[linear 66%]\n1,450 of 2,200 kcal eaten\nProtein 51.5 g left\n[linear 66%]\n" +
      "Carbs 40 g left\n[linear 80%]\nFat 21.8 g left\n[linear 69%]",
    accessoryCircular: "[circular 66%]\nTue\n750\nleft",
    accessoryRectangular: "750 kcal left\n[linear 66%]\nProtein 51.5 g left",
    accessoryInline: "750 kcal left",
  },
  "no targets": {
    values: { kcal: noGoal(1450), protein: noGoal(98.5), carbs: noGoal(160), fat: noGoal(48.2), targetsSet: false },
    small: "1,450\nkcal eaten\nProtein 98.5 g eaten\nCarbs 160 g eaten\nFat 48.2 g eaten",
    medium: "1,450\nkcal eaten\nProtein 98.5 g eaten\nCarbs 160 g eaten\nFat 48.2 g eaten",
    accessoryCircular: "Tue\n1,450\neaten",
    accessoryRectangular: "1,450 kcal eaten\nProtein 98.5 g eaten",
    accessoryInline: "1,450 kcal eaten",
  },
  "only protein": {
    values: { kcal: noGoal(1450), protein: goal(98.5, 150, 51.5, 66), carbs: noGoal(160), fat: noGoal(48.2) },
    small: "1,450\nkcal eaten\nProtein 51.5 g left\nCarbs 160 g eaten\nFat 48.2 g eaten",
    medium: "1,450\nkcal eaten\nProtein 51.5 g left\n[linear 66%]\nCarbs 160 g eaten\nFat 48.2 g eaten",
    accessoryCircular: "Tue\n1,450\neaten",
    accessoryRectangular: "1,450 kcal eaten\nProtein 51.5 g left",
    accessoryInline: "1,450 kcal eaten",
  },
  "over the target": {
    values: { kcal: goal(2380, 2200, -180, 108), protein: goal(150.5, 150, -0.5, 100), carbs: goal(200, 200, 0, 100), fat: goal(75, 70, -5, 107) },
    small: "180\nkcal over\n[linear 100%]\nProtein 0.5 g over\nCarbs 0 g left\nFat 5 g over",
    medium:
      "180\nkcal over\n[linear 100%]\n2,380 of 2,200 kcal eaten\nProtein 0.5 g over\n[linear 100%]\n" +
      "Carbs 0 g left\n[linear 100%]\nFat 5 g over\n[linear 100%]",
    accessoryCircular: "[circular 100%]\nTue\n180\nover",
    accessoryRectangular: "180 kcal over\n[linear 100%]\nProtein 0.5 g over",
    accessoryInline: "180 kcal over",
  },
  "nothing eaten": {
    values: { kcal: goal(0, 2200, 2200, 0), protein: goal(0, 150, 150, 0), carbs: noGoal(0), fat: noGoal(0) },
    small: "2,200\nkcal left\n[linear 0%]\nProtein 150 g left\nCarbs 0 g eaten\nFat 0 g eaten",
    medium:
      "2,200\nkcal left\n[linear 0%]\n0 of 2,200 kcal eaten\nProtein 150 g left\n[linear 0%]\n" +
      "Carbs 0 g eaten\nFat 0 g eaten",
    accessoryCircular: "[circular 0%]\nTue\n2,200\nleft",
    accessoryRectangular: "2,200 kcal left\n[linear 0%]\nProtein 150 g left",
    accessoryInline: "2,200 kcal left",
  },
  "five digits": {
    values: { kcal: goal(34567, 12345, -22222, 280), protein: goal(12345.6, 99999.9, 87654.3, 12), carbs: noGoal(23456.7), fat: goal(98765.4, 10000, -88765.4, 988) },
    small: "22,222\nkcal over\n[linear 100%]\nProtein 87,654.3 g left\nCarbs 23,456.7 g eaten\nFat 88,765.4 g over",
    medium:
      "22,222\nkcal over\n[linear 100%]\n34,567 of 12,345 kcal eaten\nProtein 87,654.3 g left\n[linear 12%]\n" +
      "Carbs 23,456.7 g eaten\nFat 88,765.4 g over\n[linear 100%]",
    accessoryCircular: "[circular 100%]\nTue\n22,222\nover",
    accessoryRectangular: "22,222 kcal over\n[linear 100%]\nProtein 87,654.3 g left",
    accessoryInline: "22,222 kcal over",
  },
}

for (const [name, { values, ...texts }] of Object.entries(CASES)) {
  for (const size of h.SIZES) {
    test(`${size}: ${name}`, async () => {
      const phone = await h.connectedPhone()
      const result = await h.refresh(phone, size, h.ok(values))
      const time = { accessoryCircular: "", accessoryInline: " · Tue 18:42" }[size] ?? "\nAs of Tue 18:42"
      assert.equal(h.shown(result), texts[size] + time)
      if (size === "accessoryInline") {
        assert.deepEqual(result.widget.children.map(({ kind }) => kind), ["text"])
        return
      }
      // Long numbers must become smaller instead of being cut off.
      for (const text of elementsOf(result.widget).filter(({ kind }) => kind === "text")) {
        assert.equal(text.lineLimit, 1)
        assert.equal(text.minimumScaleFactor, 0.5)
      }
    })
  }
}

test("numbers and times follow the language of the iPhone, texts stay English", async () => {
  const phone = await h.connectedPhone()
  const respond = h.ok({ kcal: goal(1450, 13795.5, 12345.5, 11) })
  const text = async (languages) =>
    h.shown(await h.refresh(phone, "accessoryInline", respond, h.NOW, { languages }))
  assert.equal(await text(["de-DE", "en-DE"]), "12.345,5 kcal left · Tue 18:42")
  assert.equal(await text(["en-US"]), "12,345.5 kcal left · Tue 6:42 PM")
  // Anything unusable falls back to the default.
  for (const languages of [[], null, ["not a language"]]) {
    assert.match(await text(languages), /kcal left · Tue /)
  }
})

test("the colours of old values are not those of new ones", async () => {
  const phone = await h.connectedPhone()
  const colorOf = (result) => elementsOf(result.widget).find(({ text }) => text === "750").textColor.hex
  assert.notEqual(
    colorOf(await h.refresh(phone, "small", h.ok())),
    colorOf(await h.refresh(phone, "small", h.offline)),
  )
})
