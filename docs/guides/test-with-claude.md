# Test with the Claude app

Task 013. Takes about 15 minutes. It uses a separate stack with its own passwords, so nothing here touches real data. Use invented data only: everybody with the address can send requests, although only the token opens the door.

> **On hold since 2026-12-30:** Cloudflare's temporary addresses do not work at the moment. The test will run on the home device with Tailscale Funnel. Steps 2 to 4 stay the same.

## 1. Start (Mac)

Docker must be running. In the project folder:

```bash
scripts/claude-test.sh start
```

Type `yes`. After a few minutes the script prints the address for the connector, and the token is in your clipboard. Keep the Mac awake until the end of the test.

## 2. Connect Claude (browser on the Mac)

1. Open [claude.ai/customize/connectors](https://claude.ai/customize/connectors) and choose **Add**, then **Add custom connector**.
2. Enter the address from the script, ending in `/mcp`. Name: `Sammich`.
3. Choose **API key**, paste the token, and select **Authorization: Bearer** under **Send as**.
   If there is no **API key**: choose **No sign-in**, open **Request headers**, select `authorization`, and enter `Bearer `, a space, and the token.
4. Choose **Add**. The connector should show nine tools.

The free plan allows one custom connector.

## 3. Test (Claude app on the iPhone)

Start a new chat, tap **+**, and turn on Sammich under **Connectors**. When Claude asks for permission for a tool, choose **Always allow**.

| # | Do this | Expected |
|---|---|---|
| 1 | "What have I eaten today?" | nothing yet, no targets |
| 2 | Photo of a nutrition label: "Save this and log 150 g." | the values of the label, kcal and not kJ, then the day |
| 3 | "I also had a banana." | logged as an estimate, and Claude says so |
| 4 | "Make the first one 200 g." | new values, same day |
| 5 | "Delete the banana." | gone, new total |
| 6 | "I want to set targets." | Claude asks for the missing details, shows the result with its assumptions, and saves only after you agree. Use invented body data. |
| 7 | Turn off Wi-Fi. "The same as before, 100 g." | found and logged over mobile data |

## 4. Report

Leave everything running and tell the overseer "013 done", with whatever failed or felt wrong or slow. The overseer reads the technical part with `scripts/claude-test.sh status`.

## 5. Remove (after the overseer has looked at it)

```bash
scripts/claude-test.sh stop
```

Then remove the connector in Claude.
