# Sammich

Sammich is an open-source, self-hosted nutrition tracker for **one person**. It is for people who can follow steps in a terminal and want to keep their nutrition data on their own server.

You tell an AI app what you ate, or show it a nutrition label. The app logs the meal through Sammich. A dashboard and a widget show what is left for today.

<p>
  <img src="docs/images/today-phone-light.png" width="250" alt="Today on a phone, light mode: 1,089 kcal left, bars for protein, carbs and fat, and the first meal of the day">
  <img src="docs/images/today-phone-dark.png" width="250" alt="The same day on a phone in dark mode">
</p>
<p>
  <img src="docs/images/today-computer.png" width="640" alt="Today on a computer: calories and macronutrients left above a list of five meals, two of them marked as estimates">
</p>

The pictures show invented data.

## What it can do

- Log meals with an AI app that speaks MCP, from saved products or as a marked estimate
- Save products with the values of their labels, and look up barcodes
- Suggest daily targets for calories, protein, carbs and fat. Nothing is saved until you agree.
- Show today and past days in a dashboard that you can install like an app
- Show what is left in an iPhone widget
- Log repeated meals with a few taps on an iPhone or Android phone

## What it does not do

- **It gives no medical advice.** All values and suggested targets are estimates. Ask a professional, above all during pregnancy or breastfeeding, or with an illness or eating disorder.
- It has no accounts for several people. One installation is for one user.
- It does not call an AI model itself. You bring your own AI app.
- It cannot delete products.
- Its search finds nothing for one short word with a typo.

## How it fits together

- **AI app** → **server** (through MCP): logs meals and reads your day. Sammich converts and calculates the values.
- **Server:** one application and a PostgreSQL database, both in Docker.
- **Dashboard** → **server:** you see and edit your day in the browser.
- **Widget and shortcuts** → **server:** they read the day or log meals.

## Install

You need a machine that is always on, Docker, and about 30 minutes. Follow [Install Sammich on your own machine](docs/guides/self-hosting.md). It includes a public address, nightly backups and updates. To try it on your own computer first, see [CONTRIBUTING.md](CONTRIBUTING.md#start-from-the-source).

## Guides

| Guide | What it is for |
|---|---|
| [Install Sammich on your own machine](docs/guides/self-hosting.md) | permanent installation, tokens, backups and updates |
| [Connect an AI app](docs/guides/connect-ai-apps.md) | let Claude or another app with MCP log your meals |
| [Install the dashboard as an app](docs/guides/install-dashboard.md) | put it on your home screen, Dock or taskbar |
| [Add the widget to your iPhone](docs/guides/ios-widget.md) | see what is left on the Home or Lock Screen |
| [Log repeated meals from your phone](docs/guides/quick-logging.md) | shortcuts for iPhone and Android |

Barcode values come from [Open Food Facts](https://world.openfoodfacts.org), a public database that everybody can edit, under the [Open Database License (ODbL)](https://opendatacommons.org/licenses/odbl/1-0/). Compare them with the package.

## Privacy and security

- Your data is stored on your server. **Your AI app sees what it reads and logs,** so the rules of its provider apply to that.
- For a barcode lookup, only the barcode is sent to Open Food Facts.
- Every client has its own token, which you can revoke. Nothing reports when a stolen token is used.
- With a public address, everybody on the internet can reach the login page. Keep the long generated passwords.
- Backups are not encrypted.

To report a security problem, see [SECURITY.md](SECURITY.md).

## Tested platforms

Tested in December 2026 with invented data. After the release, the maintainer also tried it on a real iPhone and a Mac. **Android was not tested on a real phone or in an emulator.**

- **AI apps:** only Claude was tested with a real account, with a token and with OAuth. ChatGPT, Gemini and Mistral were not.
- **Dashboard:** iOS Safari 26.3 and 18.6 in Apple's simulator, and Chromium 156 on Debian 13 in a container ([report](docs/reports/027-four-platforms.md)). Also on a real iPhone, and in Safari on a Mac. Not tested: Android Chrome, iPad. Automatic tests use Chromium and WebKit from Playwright, which are not the same as Chrome and Safari.
- **Widget:** on a real iPhone
- **Shortcuts:** on a real iPhone, and in Apple's simulator (iOS 26.3). Android scripts not on an Android phone.
- **Server:** tested mostly in containers on a Mac, not on real devices. See [what was tested](docs/guides/self-hosting.md#what-was-tested).

## Development

See [CONTRIBUTING.md](CONTRIBUTING.md), the [architecture](docs/ARCHITECTURE.md) and [all documents](docs/INDEX.md). Changes are listed in [CHANGELOG.md](CHANGELOG.md).

## Licence

[AGPL-3.0](LICENSE)
