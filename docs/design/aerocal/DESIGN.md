---
name: "Sammich Aero"
description: "A futuristic, dark atmospheric health and nutrition design system for Sammich, pairing deep plum-indigo glass surfaces with luminous lavender-berry progress, emerald mint hydration, and warm peach highlights."
---

## Overview

Sammich pairs a deep, atmospheric plum-indigo dark canvas (`#131027` / `#1B1930`) with crisp frosted-glass widgets, luminous lavender-berry progress (`#C084FC` / `#DDB8FF`), emerald mint hydration (`#00BD85` / `#45DFA4`), and warm peach accents (`#FFB783`). Every screen leads with actionable remaining-calorie clarity, three-tap logging (Scan, Search, Voice), micronutrient depth, and weekly consistency charts.

## Colors

The default theme is **Dark Mode** (`class="dark"` on `<html>`), anchored on deep plum-indigo surfaces (`#131027` / `#1B1930` / `#1F1D34`) with crisp lavender-ivory text (`#E5DEFF`), luminous lavender-berry (`#C084FC` / `#DDB8FF`) for nutrition progress and primary actions, emerald mint (`#00BD85` / `#45DFA4`) for hydration intake, and warm peach (`#FFB783`) for calorie burn and over-target highlights.

```yaml
colors:
  aqua: "#45DFA4"
  sky-glow: "#00BD85"
  aero-mint: "#C084FC"
  honey-gold: "#FFB783"
  success: "#45DFA4"
  warning: "#FFB783"
  light:
    primary: "#7B41B4"
    on-primary: "#FFFFFF"
    primary-container: "#C084FC"
    on-primary-container: "#3B0764"
    secondary: "#006C4B"
    on-secondary: "#FFFFFF"
    secondary-container: "#45DFA4"
    on-secondary-container: "#002B1D"
    tertiary: "#9C4A00"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#FFB783"
    on-tertiary-container: "#3A1900"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#93000A"
    background: "#FBF8FF"
    on-background: "#1C1A26"
    surface: "#FBF8FF"
    surface-dim: "#DCD7E5"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F5F1FC"
    surface-container: "#EFEAF6"
    surface-container-high: "#E9E3F0"
    surface-container-highest: "#E3DDE9"
    on-surface: "#1C1A26"
    surface-variant: "#E7E0EC"
    on-surface-variant: "#494552"
    outline: "#7A7483"
    outline-variant: "#CAC4D2"
    inverse-surface: "#312E3C"
    inverse-on-surface: "#F5F1FC"
    inverse-primary: "#DDB8FF"
  dark:
    primary: "#DDB8FF"
    on-primary: "#3B0764"
    primary-container: "#C084FC"
    on-primary-container: "#3B0764"
    secondary: "#45DFA4"
    on-secondary: "#003825"
    secondary-container: "#00BD85"
    on-secondary-container: "#002B1D"
    tertiary: "#FFB783"
    on-tertiary: "#4F2500"
    tertiary-container: "#EB8530"
    on-tertiary-container: "#3A1900"
    error: "#FFB2B9"
    on-error: "#67001F"
    error-container: "#891933"
    on-error-container: "#FFDADC"
    background: "#131027"
    on-background: "#E5DEFF"
    surface: "#131027"
    surface-dim: "#0E0B22"
    surface-bright: "#39364F"
    surface-container-lowest: "#0E0B22"
    surface-container-low: "#1B1930"
    surface-container: "#1F1D34"
    surface-container-high: "#2A273F"
    surface-container-highest: "#35324B"
    on-surface: "#E5DEFF"
    surface-variant: "#4C4452"
    on-surface-variant: "#CEC3D3"
    outline: "#978D9D"
    outline-variant: "#4C4452"
    inverse-surface: "#E5DEFF"
    inverse-on-surface: "#302D46"
    inverse-primary: "#7B41B4"
```

## Typography

Sammich uses **Alata** for geometric, futuristic-clean display and section headings, **Instrument Sans** for crisp, legible UI and body copy, and **Spline Sans Mono** for tabular calorie counts, hydration milliliters, and timestamps. All numeric metrics use `tabular-nums` for steady alignment.

```yaml
typography:
  display-lg:
    fontFamily: "Alata"
    fontSize: 44px
    fontWeight: 400
    lineHeight: 50px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Alata"
    fontSize: 32px
    fontWeight: 400
    lineHeight: 38px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Alata"
    fontSize: 34px
    fontWeight: 400
    lineHeight: 40px
    letterSpacing: -0.25px
  headline-lg-mobile:
    fontFamily: "Alata"
    fontSize: 26px
    fontWeight: 400
    lineHeight: 32px
    letterSpacing: -0.2px
  headline-md:
    fontFamily: "Alata"
    fontSize: 24px
    fontWeight: 400
    lineHeight: 30px
    letterSpacing: -0.15px
  title-lg:
    fontFamily: "Instrument Sans"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: 0px
  title-md:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.2px
  label-sm:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 14px
    letterSpacing: 0.25px
  mono-lg:
    fontFamily: "Spline Sans Mono"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 30px
    letterSpacing: -0.5px
  mono-md:
    fontFamily: "Spline Sans Mono"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 20px
    letterSpacing: 0px
```

## Layout & Spacing

Mobile screens use a fluid single-column layout (`390px` base) with `16px` page margins and `16px` card gutters. Desktop screens use a centered `1280px` max-width grid with a clean top navigation bar, `24px` gutters, and a balanced multi-column dashboard layout where the calorie budget ring, hydration tracker, and activity summary sit above the meal log. All spacing follows a strict `4px` / `8px` rhythm.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  section: 40px
  page-margin: 24px
```

## Elevation & Depth

Depth combines **tonal surface layering** with **light Frutiger Aero glassmorphism**. Cards sit on `surface-container-lowest` (`#FFFFFF`) or translucent frosted surfaces (`bg-light-surface-container-lowest/80 backdrop-blur-md`) framed by crisp `1px` `outline-variant/60` borders and soft warm sunlit ambient shadows (`shadow-sm` / `shadow-md`). Primary buttons and progress pills feature a subtle top specular sheen to evoke clean, glossy aero tactility without heavy drop shadows or visual noise.

## Shapes

Corners are generously rounded to feel organic, approachable, and futuristic. Interactive buttons, badges, and progress bars use full capsule pills (`full`), cards use `xl` (`24px`) or `lg` (`16px`), and form inputs use `md` (`12px`).

```yaml
rounded:
  sm: 6px
  DEFAULT: 10px
  md: 12px
  lg: 16px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Motion is fluid, buoyant, and responsive—reminiscent of water and light. Button presses and tab switches respond in `120ms`, while cards and modal sheets enter with a smooth `240ms` deceleration curve. Only `transform`, `opacity`, and color properties animate.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 240ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 160ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone of voice:** Calm, encouraging, and crisp—like a smart wellness companion. Avoids guilt-tripping or hype.
- **Capitalisation:** Sentence case for headings, labels, and buttons (`Log meal`, `Daily budget`, `Add 250 ml`).
- **Terminology:** Use `Calories` (`kcal`), `Water` (`ml` or `L`), `Activity` (`min` / `kcal burned`), and `Meals` (`Breakfast`, `Lunch`, `Dinner`, `Snack`).
- **Numbers & units:** Always pair values with units (`1,420 / 2,100 kcal`, `1.75 / 2.5 L`, `42 min`) using `tabular-nums`.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`

## Light mode: Daylight Oat & Matcha

Added by the overseer, and not part of the design system in Stitch. **The light mode uses these values and not the `light` colours above,** because the owner has drawn a complete screen with them, `screens/home-desktop-light.html`. What is missing here, such as `error`, comes from `light` above.

```yaml
light-mode:
  aqua: "#0284C7"
  sky-glow: "#5BB8FE"
  aero-mint: "#2D6A4F"
  honey-gold: "#D97706"
  primary: "#0F5238"
  on-primary: "#FFFFFF"
  primary-container: "#2D6A4F"
  on-primary-container: "#FFFFFF"
  secondary: "#006398"
  on-secondary: "#FFFFFF"
  secondary-container: "#006398"
  on-secondary-container: "#FFFFFF"
  tertiary: "#8A4900"
  on-tertiary: "#FFFFFF"
  tertiary-container: "#D97706"
  on-tertiary-container: "#FFFFFF"
  background: "#FAF6F0"
  on-background: "#1F1B17"
  surface: "#FAF6F0"
  surface-container-lowest: "#FFFFFF"
  surface-container-low: "#F7F1E8"
  surface-container: "#F1E9DD"
  surface-container-high: "#EAE0D2"
  surface-container-highest: "#E2D6C6"
  on-surface: "#1F1B17"
  on-surface-variant: "#4A433B"
  outline: "#70685F"
  outline-variant: "#D6CCBF"
```
