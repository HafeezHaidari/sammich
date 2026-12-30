# Task 010: MCP server

You are a worker on Sammich, a self-hosted nutrition tracker. All services, REST endpoints and the protection of `/mcp` exist. This task adds the seven MCP tools, so that Claude can log meals.

## 1. Goal and context

Claude connects to `/mcp` with a bearer token and calls the tools. Each tool is a thin adapter over an existing service, with the same strict input rules as REST.

Read first:

1. `CLAUDE.md`
2. `docs/ARCHITECTURE.md`: "MCP tools", "Shared JSON", "Authentication", "Protection against abuse", "Errors"
3. `docs/DECISIONS.md`: "MCP and authentication" and "MCP tools"
4. `docs/reports/007-edit-entries.md`, section "For milestone 3", and `docs/reports/008-authentication.md`, section "How it works"
5. The Spring AI 2.1 reference: [stateless MCP server](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-stateless-server-boot-starter-docs.html) and [server annotations](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-annotations-server.html)
6. The [tool specification of MCP 2025-11-25](https://modelcontextprotocol.io/specification/2025-11-25/server/tools)

## 2. Scope

You may create or change only:

- `backend/pom.xml`, only to add the Spring AI 2.1.1 BOM and `spring-ai-starter-mcp-server-webmvc`
- `backend/src/main/**` and `backend/src/test/**`, without new migrations
- `docs/reports/010-mcp-server.md`

Build the following.

**Server**
- Streamable HTTP at `/mcp` with `spring.ai.mcp.server.protocol=STATELESS`, synchronous. The default protocol of Spring AI is the deprecated SSE, so set it explicitly.
- Only tools are offered: no resources, prompts or completions.
- Name `sammich`, the application's version, and short server instructions as described under "MCP tools".

**Tools**
- The seven tools with the names, inputs, outputs and hints of the architecture document. Every tool has a title. `openWorldHint` is false.
- Input schemas list every field with type, meaning, unit, allowed values and whether it is required, and set `additionalProperties` to false on every level.
- Descriptions follow the points in the architecture document.

**Input**
- The same rules as REST: unknown fields and wrong types are rejected on every level, and all errors come together with their paths. Reuse `JsonFields`.
- Numbers must arrive exactly. By default, the MCP SDK reads decimals into `Double`, which loses digits before our code sees them. Find a way that never creates a `Double`.

**Results**
- Success: one text content with the JSON from the architecture document, written like the REST responses. No structured content and no output schema.
- Errors: a tool result with `isError` true, as described under "Errors". Spring AI passes messages of runtime exceptions on to the model by default. No SQL, class name, stack trace or message of an unexpected exception may reach the client. Unexpected errors are logged like in `ApiExceptionHandler`.

**Targets**
- `TargetService` gets a method for `set_targets`: given values change, omitted ones stay as they are for today. Two simultaneous calls that change different values both take effect.

**Credential**
- `log_meal` stores the ID of the token that was used.

## 3. Contracts

- `docs/ARCHITECTURE.md`, the sections above. Names, fields, limits and error codes are binding.
- `CLAUDE.md`, all rules

## 4. Non-goals

- No OAuth, SSE, sessions, resources, prompts, interactive UI or file transfer
- No new business rules in tools. If a rule is missing in a service, it goes into the service.
- No tunnel and no test with Claude. Task 011 does that.
- No community module for MCP security

**Existing tests:** `PermissionTests` may be extended for the new endpoint and for router functions. No existing expectation may become weaker.

## 5. Acceptance criteria

1. `./mvnw verify` passes. Apart from the extension above, the existing 776 tests are unchanged.
2. Tests use a real MCP client over HTTP with a token: initialize, list the tools, and call each tool successfully.
3. A test compares the complete tool list, with schemas, titles, hints and descriptions, with a file in the test resources. A change to the interface is therefore always visible in a review.
4. For each tool, a test shows that its result has the same content as the REST response for the same data, except for the documented differences.
5. A test logs 0.33333333333333333333 (20 decimals) servings of 150 g through MCP and gets 50 g. With 21 decimals the call is rejected. A search for `Double`, `Float`, `double` and `float` in `backend/src` finds nothing.
6. Tests show for every tool: an unknown field, a wrong type and a missing required field are rejected with the path of the field, also inside `items` and `estimate`.
7. Tests cover every error code a tool can return, with `isError` and the documented JSON. An unexpected exception with recognisable text in its message gives `INTERNAL_ERROR` without this text, for the client and in the log.
8. Tests show `save_product` with `status` `SAVED` and `DUPLICATE`, `search_products` with and without `query`, `get_day` with and without `date`, and `log_meal` with a key, without a key, as a replay and as a possible duplicate.
9. Tests show that `set_targets` keeps omitted values, also when the current targets started on an earlier day, that a call without any value is rejected, and that two simultaneous calls with different fields both take effect, 20 times.
10. Tests show that `/mcp` answers 401 without a token and 403 for every other kind of credential and for a wrong `Origin`, before any tool runs, and that a logged meal has the ID of the token.
11. Tests send these raw requests and get a quick, valid answer, never a 500 or a hanging connection: a method the server does not know, `server/discover` with the header `MCP-Protocol-Version: 2026-07-28`, an unknown tool, malformed JSON, an empty body, and `GET` and `DELETE` on `/mcp`. The report lists the answers.
12. The mapping test in `PermissionTests` covers router functions and still fails if an unprotected one is added.
13. The log hygiene tests cover successful and failing tool calls, including unknown tools and malformed requests. No name, value, key or token appears in the log.
14. In Compose, the MCP Inspector lists the tools and logs a meal: `npx @modelcontextprotocol/inspector --cli <url> --transport http --header "Authorization: Bearer <token>"`. The summary through REST shows the meal.

## 6. Branch and commands

Work in the main checkout on branch `task/010-mcp-server`, created from `main`. Commit all your work there, including the report. Do not merge or push.

Before finishing, run:

```bash
cd backend && ./mvnw verify
```

```bash
docker compose up --build -d --wait
```

Create the tokens with `scripts/create-token.sh`. Generate the passwords for your local `.env` yourself and never print them or a token. Afterwards remove the stack, the volume you created and your `.env`.

## 7. Report

Write `docs/reports/010-mcp-server.md` and commit it on your branch. Do not ask the user questions: choose the safest option within scope and record it, or document the blocker. The report contains:

1. **Changes:** files with one line each
2. **How it works:** in at most ten lines, the path of a tool call, and how numbers stay exact
3. **Tool texts:** the server instructions and the description of each tool, in full
4. **Test output:** the final lines of `./mvnw verify`
5. **Raw answers** for criterion 11: status and body
6. **Size and memory:** image size before and after, and memory of the app container after start
7. **Acceptance criteria:** each number with pass or fail and how you checked it
8. **Deviations**
9. **Open problems**, especially anything that could differ with Claude's own client

If something does not work, say so. Do not weaken a test or criterion to make it pass. End your reply to the user with one line: `010 done` or `010 blocked: <reason>`.
