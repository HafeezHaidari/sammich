# Hosting options

> **Superseded.** Decided on 2026-12-30: option A with Tailscale Funnel. The setup itself works with any of them. See "Hosting" and "Deployment" in [DECISIONS.md](DECISIONS.md), and the [guide](guides/self-hosting.md). This page is only the basis of the decision, with facts checked on that day.

**What Sammich needs:** 1 GB of memory at least, 2 GB is comfortable. Highest measured use under heavy load: app 382 MiB, database 207 MiB. Also about 10 GB of disk, 24/7 operation, and an HTTPS address on port 443 that Anthropic's servers can reach.

| | A: own device at home | B: small server in the EU |
|---|---|---|
| Example | mini PC or Raspberry Pi with 2 GB or more that is always on | Hetzner CX23, 2 CPUs, 4 GB |
| Cost | electricity only | about 6 € per month plus VAT, with an IPv4 address. From secondary sources; check the price when ordering. |
| Data | at home | at the hosting company |
| Depends on | power and internet at home | the hosting company |
| Care | your own updates and hardware | your own updates |

**Address, for both:**

| | Tailscale Funnel | Own domain |
|---|---|---|
| Cost | free for personal use | about 10 € per year |
| Address | `name.tailnet-name.ts.net` | your choice |
| Port at the router | none has to be opened | A: with Cloudflare Tunnel none. B: 443 is open on the server. |
| Limits | bandwidth limit without a published number, needs an account | needs an account at the registrar, and at Cloudflare for its tunnel |

**Recommendation:** A with Tailscale Funnel if there is already a device that is always on. It costs nothing, and the data stays at home. Otherwise B with Tailscale Funnel, and a domain later if wanted.

A laptop is not suitable, because it sleeps and travels. It can be the second device for the nightly backup in both cases.

Sources: [Tailscale Funnel](https://tailscale.com/docs/features/tailscale-funnel), [Hetzner prices](https://costgoat.com/pricing/hetzner), measurements in [the report of task 012](reports/012-memory-and-test-setup.md)
