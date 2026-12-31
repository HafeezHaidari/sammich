# Connect an AI app

Sammich works with every app that speaks MCP over HTTPS, whatever model it uses. The app reads your nutrition labels and logs your meals through Sammich.

**You need:** a running installation with its public address, see [self-hosting](self-hosting.md). In this guide, the address is `https://sammich.example.com`. The app always gets it **with `/mcp` at the end**:

```text
https://sammich.example.com/mcp
```

## Two ways

| | A token that you enter | Login with OAuth |
|---|---|---|
| For | apps with a field for a token, an API key or a header | apps that offer nothing else, such as ChatGPT and Gemini |
| You do | create a token and paste it | log in to Sammich and choose **Allow** |
| Valid | until you revoke it | for one year, then the app asks again |
| Needs | nothing else | `SAMMICH_PUBLIC_URL` in `.env` |

Both ways give the same access: reading and changing meals, products and targets, but not your tokens or your password. Every access is in the list under **Tokens** in the dashboard and can be revoked there.

**Barcodes:** the app can look up the number under a barcode in [Open Food Facts](https://world.openfoodfacts.org) (licence: [ODbL](https://opendatacommons.org/licenses/odbl/1-0/)). Everybody can edit this database, so compare the name and the values with the package before you let the app save them.

## Allow an app with OAuth

1. In the app, enter the address and start connecting. The app opens a page of Sammich in the browser.
2. Log in with the owner password, unless you are logged in already.
3. The page shows in large letters **where the access goes to**, for example `chatgpt.com`. Below it is the name that the app gives itself. **The name proves nothing**, because every app can choose any name. Only the address counts.
4. Choose **Allow** or **Refuse**. Both work after one second, so that a double click cannot allow anything by accident. The browser then returns to the app.

- **Only allow what you have just started yourself.** If the page appears without that, choose **Refuse**.
- "This is a program on this device" is right for apps on your computer, such as Claude Code. For a website, it is not.
- You have 10 minutes to decide. After that, start again in the app.

## Which app

Taken from the official pages on 2026-12-30. **Only Claude was tested with a real account,** with a token and with OAuth. The others were tested with the official test programs of MCP, not with the apps themselves. Providers change their buttons and rules often, so the linked page counts.

| App | Way | What the provider demands |
|---|---|---|
| [Claude](#claude) | token, or OAuth | every plan. Free plans have one custom connector. |
| [Mistral](#mistral) | token, or OAuth | you must be the administrator, which you are in your own account |
| [ChatGPT](#chatgpt) | only OAuth | the help page names only the plans Business, Enterprise and Edu. In the browser. |
| [Gemini](#gemini) | only OAuth | 18 or older, in the USA, personal account, English. **Nobody has tested it with Sammich**, see below. |
| [Other apps](#other-apps) | token, or OAuth | depends on the app |
| [Local models](#local-models) | token | an app with MCP |

## Create a token

On the page **Tokens** of the dashboard, choose the kind **AI app** and enter the name of the app. Or on the server, in the folder with `sammich.sh`:

```bash
./sammich.sh token ASSISTANT "Mistral"
```

The token appears only once. Treat it like a password: whoever has it can read and change your diary. Use one token per app, so that you can revoke them separately.

## Claude

**With a token:** see [Connect Claude](self-hosting.md#connect-claude).

**With OAuth:** open [claude.ai/customize/connectors](https://claude.ai/customize/connectors), choose **Add**, then **Add custom connector**. Enter the address and choose **Continue**. Under **Sign-in method**, choose **OAuth**, and as client **Automatic registration (DCR)**. Choose **Add**, then **Connect**, and [allow it](#allow-an-app-with-oauth).

Claude reaches only servers on port 443. Source: [Get started with custom connectors](https://support.claude.com/en/articles/11175166-get-started-with-custom-connectors-using-remote-mcp).

## Mistral

1. Open the page **Connectors** and choose **+ Add Connector**, then the tab **Custom MCP Connector**.
2. Enter a name without spaces, such as `sammich`, and the address.
3. Choose **Connect**. Mistral finds out by itself how to log in. For the way with a token, use **HTTP Bearer Token**.

Mistral describes no way to choose between the two if a server offers both. If it starts OAuth, [allow it](#allow-an-app-with-oauth).

Source: [MCP Connectors](https://docs.mistral.ai/vibe/work/web/connectors/mcp-connectors).

## ChatGPT

Only with OAuth. **Not tested** with ChatGPT itself.

1. Open [chatgpt.com/plugins](https://chatgpt.com/plugins) in a browser, choose the plus button, then **Add custom MCP server**.
2. Enter a name. Under **Connection**, enter the address.
3. Set the authentication to OAuth. If it asks how to register, choose dynamic registration (DCR).
4. Read the warning, choose **I understand and want to continue**, then **Create as a plugin**. When the page of Sammich appears, [allow it](#allow-an-app-with-oauth).
5. In a new chat, type `@` and choose Sammich.

- **Plan:** the help page says that custom MCP servers are available for Business, Enterprise and Edu. It does not mention Free, Plus and Pro.
- **Region and age:** no limit by region. The page names no age.
- **Only in the browser**, not in the app on the phone.

Sources: [Connecting custom MCP servers](https://help.openai.com/en/articles/12584461-developer-mode-and-mcp-apps-in-chatgpt), [Connect and test](https://developers.openai.com/plugins/deploy/connect-chatgpt).

## Gemini

Only with OAuth.

1. Open [gemini.google.com](https://gemini.google.com) in a browser, then **Settings** and **Connected Apps**.
2. Under **Custom apps**, enter the address, or choose **Add a custom app** first.
3. Choose **Next** and follow the instructions. When the page of Sammich appears, [allow it](#allow-an-app-with-oauth). Afterwards, it also works in the app on the phone.
4. In a chat, type `@` and choose Sammich.

- **Conditions:** 18 or older, in the USA, a personal Google account, **History** on, and only in English.
- **Not tested:** Sammich accepts the six addresses that Gemini registers at once, but it was not tested with Gemini. In the report of a user linked below, another server accepted all six too, but Gemini never exchanged the code, so the connection failed.

Sources: [Custom apps for Gemini](https://support.google.com/gemini/answer/17209137?hl=en), [report of a user](https://discuss.ai.google.dev/t/gemini-app-spark-custom-apps-mcp-oauth-never-exchanges-the-code-cannot-complete-request-on-oauth-redirect-googleusercontent-com/186405), not confirmed by Google.

## Other apps

The app must support **remote MCP servers over Streamable HTTP**. The older transport SSE does not work.

| What the app asks for | What you enter |
|---|---|
| address or URL | `https://sammich.example.com/mcp` |
| transport | Streamable HTTP, often just "HTTP" |
| token or API key | the token |
| header | name `Authorization`, value `Bearer`, a space, and the token |

Many apps read a file such as this one. The names of the fields differ, so look at the page of your app:

```json
{
  "mcpServers": {
    "sammich": {
      "url": "https://sammich.example.com/mcp",
      "headers": {"Authorization": "Bearer YOUR_TOKEN"}
    }
  }
}
```

**If the app runs in a browser** and calls Sammich from there, its address must be in `SAMMICH_ALLOWED_ORIGINS` in `.env`. Even then, the browser may refuse, because Sammich does not send the headers for other websites (CORS). Apps on a computer, a phone or a server need nothing.

## Local models

A model alone cannot use Sammich. It needs an app with MCP, and a model that can call tools.

**Example LM Studio**, from version 0.3.17: on the right, open the tab **Program**, choose **Install**, then **Edit mcp.json**, and add the lines above. Source: [MCP in LM Studio](https://lmstudio.ai/docs/app/mcp), read on 2026-12-30. Not tested.

- **Small models make more mistakes.** They choose the wrong tool or invent values. Check what was logged, and start with a model that its maker recommends for tools.
- **For photos of labels**, the model must understand pictures.
- **Your meals stay at home** only if the model runs at home. All other apps send what you write, and the answers of Sammich, to their provider.

## If it does not work

| Problem | What helps |
|---|---|
| The app does not find the server | The address must start with `https://` and end with `/mcp`. Open it without `/mcp` in a browser: the dashboard must appear. |
| 401, "unauthorized" | The token is wrong or revoked. Create a new one. |
| 403, "forbidden" | The token has another kind than `ASSISTANT`, or the app runs in a browser, see [Other apps](#other-apps). |
| "There is nothing to decide" | The request is older than 10 minutes, was already decided, or its address is not complete. Start again in the app. |
| "No clear answer came from the server" | The connection was lost while you decided, or the server has a problem. The app has no access. Start again in the app. |
| "Too many failed attempts from your network" | Wait for the time that the page names. |
| "This browser did not keep the login" | Open Sammich with `https://`. |
| You have allowed it, but the app is not connected | The app must fetch its access within one minute. Start again in the app. |
| "Too many registrations" | Wait one hour. |
| "Too many apps are waiting" | Many apps are just asking for access. Try again in 10 minutes. Connected apps are not affected. |
| "is not a registered app" | An app that is not connected within a day is forgotten, and earlier if many others register. Remove Sammich in the app and add it again. |

**Disconnect:** revoke the access under **Tokens** in the dashboard, and remove Sammich in the app. Revoking works at once, whatever the app does.
