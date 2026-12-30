---
name: "Lumis Aero"
description: "A futuristic, neat, and subtly Frutiger Aero design system for Lumis, a daily calorie, hydration, and activity tracker."
---

## Overview

Lumis blends futuristic precision with a clean, optimistic Frutiger Aero sensibility: airy ice-white surfaces, luminous azure and aqua accents, subtle translucent glass panels, and crisp geometric typography. The interface feels weightless, hygienic, and motivating—never cluttered or heavy. Every metric (calories, water intake, and active movement) is presented with clear hierarchy, generous breathing room, and tactile, capsule-shaped controls.

## Colors

The palette anchors on a luminous sky-azure primary (`#005E96` / `#0277BD` container) paired with cool slate-blue neutrals, crisp ice-white surfaces (`#F7F9FF` / `#FFFFFF`), and fresh aqua and citrus-amber status accents for hydration, activity, and nutrition rings.

- **Primary (Azure):** Drives primary actions, active rings, and focus states.
- **Secondary (Cool Slate):** Supports secondary controls, navigation states, and subtle badges.
- **Tertiary (Warm Amber):** Highlights active energy burn and macro balance accents.
- **Aqua & Mint Accents:** Mode-agnostic tokens (`aqua`, `sky-glow`, `aero-mint`) for hydration progress, glossy highlights, and positive completion states.

```yaml
colors:
  aqua: "#0284C7"
  sky-glow: "#5FB1FB"
  aero-mint: "#0D9488"
  success: "#0F766E"
  warning: "#B45309"
  light:
    primary: "#005E96"
    on-primary: "#FFFFFF"
    primary-container: "#0277BD"
    on-primary-container: "#F7F9FF"
    secondary: "#45617D"
    on-secondary: "#FFFFFF"
    secondary-container: "#C0DDFE"
    on-secondary-container: "#15324C"
    tertiary: "#8A4900"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#AE5D00"
    on-tertiary-container: "#FFF7F3"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#93000A"
    background: "#F7F9FF"
    on-background: "#181C20"
    surface: "#F7F9FF"
    surface-dim: "#D7DAE0"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F1F3FA"
    surface-container: "#EBEEF4"
    surface-container-high: "#E6E8EE"
    surface-container-highest: "#E0E2E9"
    on-surface: "#181C20"
    surface-variant: "#DCE3EE"
    on-surface-variant: "#404751"
    outline: "#707882"
    outline-variant: "#C0C7D2"
    inverse-surface: "#2D3136"
    inverse-on-surface: "#EEF1F7"
    inverse-primary: "#99CBFF"
  dark:
    primary: "#99CBFF"
    on-primary: "#003355"
    primary-container: "#0277BD"
    on-primary-container: "#F7F9FF"
    secondary: "#ADC9EA"
    on-secondary: "#15324C"
    secondary-container: "#2D4964"
    on-secondary-container: "#CFE5FF"
    tertiary: "#FFB77E"
    on-tertiary: "#4D2600"
    tertiary-container: "#AE5D00"
    on-tertiary-container: "#FFF7F3"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
    background: "#101418"
    on-background: "#E0E2E9"
    surface: "#101418"
    surface-dim: "#101418"
    surface-bright: "#36393E"
    surface-container-lowest: "#0B0F13"
    surface-container-low: "#181C20"
    surface-container: "#1C2024"
    surface-container-high: "#272A2F"
    surface-container-highest: "#31353A"
    on-surface: "#E0E2E9"
    surface-variant: "#404751"
    on-surface-variant: "#C0C7D2"
    outline: "#8A919C"
    outline-variant: "#404751"
    inverse-surface: "#E0E2E9"
    inverse-on-surface: "#2D3136"
    inverse-primary: "#00629E"
```

## Typography

Lumis uses **Alata** for geometric, futuristic-clean display and section headings, **Instrument Sans** for crisp, legible UI and body copy, and **Spline Sans Mono** for tabular calorie counts, hydration milliliters, and timestamps. All numeric metrics use `tabular-nums` for steady alignment.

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

Depth combines **tonal surface layering** with **light Frutiger Aero glassmorphism**. Cards sit on `surface-container-lowest` (`#FFFFFF`) or translucent frosted surfaces (`bg-light-surface-container-lowest/80 backdrop-blur-md`) framed by crisp `1px` `outline-variant/60` borders and soft sky-tinted ambient shadows (`shadow-sm` / `shadow-md`). Primary buttons and progress pills feature a subtle top specular sheen to evoke clean, glossy aero tactility without heavy drop shadows or visual noise.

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
