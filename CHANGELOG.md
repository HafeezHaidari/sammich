# Changelog

## 1.0.0 (not released yet)

First version.

- A self-hosted nutrition tracker for one user
- AI apps log meals through MCP, with a token or with OAuth
- Products with the values of their labels, estimates, and barcode lookup in Open Food Facts
- Daily targets, with suggestions that are saved only when you agree
- Dashboard with today, history, targets and tokens, installable as an app
- Widget for the iPhone, and shortcuts for iPhone and Android
- REST API for the dashboard, widget and shortcuts
- Installation with Docker, a public address, nightly backups and updates

### Known limits

- Only Claude was tested with a real account, with a token.
- The dashboard, widget and shortcuts were not tested on real phones or Macs. Android Chrome and macOS Safari were not tested.
- Products cannot be deleted.
- A search for one short word with a typo finds nothing.
- Entries in Open Food Facts can be wrong.
- iOS decides when the widget refreshes. That can take hours.
- A stolen token works until it is revoked, and nothing reports its use.
- Anyone who can reach a public address can try passwords, 10 per address in 15 minutes.
- Backups are not encrypted.
