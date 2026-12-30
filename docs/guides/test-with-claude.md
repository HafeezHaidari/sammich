# Test with the Claude app

> **History.** Passed on 2026-12-30. The steps still work for another installation, and step 1 also shows what other AI apps send.

Task 013. Takes about 15 minutes, after the [installation](self-hosting.md) with its public address. Do it before the first real meal: use invented data only, and remove it at the end.

## 1. Record what Claude sends (server, optional)

This answers two open questions: what Claude's servers send as `Accept` and `Origin`. In the folder with `sammich.sh`, create `compose.access-log.yaml`:

```yaml
services:
  app:
    environment:
      # Contains neither the query nor other headers, because they can hold search terms and credentials.
      SERVER_TOMCAT_ACCESSLOG_ENABLED: "true"
      SERVER_TOMCAT_ACCESSLOG_DIRECTORY: /dev
      SERVER_TOMCAT_ACCESSLOG_PREFIX: stdout
      SERVER_TOMCAT_ACCESSLOG_SUFFIX: ""
      SERVER_TOMCAT_ACCESSLOG_FILE_DATE_FORMAT: ""
      SERVER_TOMCAT_ACCESSLOG_ROTATE: "false"
      SERVER_TOMCAT_ACCESSLOG_BUFFERED: "false"
      SERVER_TOMCAT_ACCESSLOG_PATTERN: >-
        access method=%m path=%U status=%s duration=%{ms}Tms origin="%{Origin}i" accept="%{Accept}i"
        content-type="%{Content-Type}i" mcp-protocol-version="%{MCP-Protocol-Version}i" user-agent="%{User-Agent}i"
    # The management port has its own log with this name. It would only show the health check of Docker.
    # Not under "devices", which stops the app from starting in an unprivileged LXC container.
    volumes:
      - /dev/null:/dev/management_stdout
```

Add `:compose.access-log.yaml` to the end of `COMPOSE_FILE` in `.env`, then run `./sammich.sh start`.

## 2. Connect Claude

Follow [Connect Claude](self-hosting.md#connect-claude). The connector should show nine tools. The free plan allows one custom connector.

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

Report whatever failed or felt wrong or slow. If you did step 1, look at the output of this command. It contains no meals and no token:

```bash
docker compose logs --no-log-prefix app | grep '^access .*path=/mcp' | tail -n 20
```

## 5. Clean up

1. Remove `:compose.access-log.yaml` from `COMPOSE_FILE`, run `./sammich.sh start`, and delete the file.
2. Ask Claude to delete the test entries. Test targets stay until you set your own. Test products stay, because there is no way to delete products yet.
