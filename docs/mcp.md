# Using Specmorrow from Claude or Codex (MCP)

Specmorrow serves your project's baseline specifications to an AI client over the Model Context Protocol (MCP). You discuss a change in your own Claude or Codex client. The client asks Specmorrow for exactly the requirements it needs and checks the draft for conflicts. Specmorrow calls no language model and stores no conversation.

The endpoint is `https://<your Specmorrow host>/mcp`. It uses the same Keycloak sign-in and the same project access rules as the web app (sp-017, sp-027).

## Tools

| Tool | What it does |
| --- | --- |
| `list_projects` | The projects you can ask about, with their reference and the commit of their latest indexed baseline. Start here |
| `catalogue` | Every capability with path, label, purpose and requirement count |
| `search_requirements` | Words or an exact requirement ID, optionally under a capability prefix. Up to 25 results, 10 by default |
| `get_requirement` | Up to 20 requirements in full, each by ID or by capability and title |
| `read_spec` | One capability in document order. Long ones come in parts: call again with `from` set to `next` |
| `related` | Requirements that mention, or are mentioned by, one requirement, up to depth 2 |
| `open_changes` | Open change pull requests and the requirements each touches |
| `check_conflicts` | Structural conflicts of an open pull request or of draft delta text (at most 256 KB) |

Every answer comes from the project's latest fully indexed baseline and names its source commit. A response is cut at about 100,000 characters; when it is, it says `partial` and gives the position to continue from. People who hold only the external reviewer role get requirement text without scenarios.

`check_conflicts` reports `UNKNOWN_TARGET`, `ALREADY_EXISTS`, `DUPLICATE_ID` and `DANGLING_REFERENCE` (these would block a proposal), and `CONCURRENT_CHANGE` and `UNADDRESSED_DEPENDENT` (advisory).

Send specification text only. Do not paste health, member, claims or other restricted data into a conversation with these tools.

## Connect a client

The sign-in uses the public Keycloak client `specmorrow-mcp` (authorization code with PKCE). Keycloak must have it, with the `specmorrow-api` audience mapper: the bundled realm import creates both, and [Running Specmorrow in production](production.md#upgrade-and-roll-back) says how to add them to an existing realm.

**Claude Code**

```sh
claude mcp add --transport http specmorrow https://specmorrow.example.com/mcp
```

Run `/mcp` in Claude Code and choose **Authenticate**. If your Claude Code version asks for a client, use `specmorrow-mcp`.

**Codex**: add `https://specmorrow.example.com/mcp` as a streamable HTTP MCP server in your Codex configuration and sign in when asked.

**claude.ai**: an organization owner adds a custom connector with the same URL. The connector's redirect address must be allowed on the `specmorrow-mcp` client. That address is not set up yet.

The client commands above follow the clients' documentation and have not been checked against every client version. If the browser sign-in ends with an invalid redirect address, add the address your client shows to **Valid redirect URIs** of `specmorrow-mcp`.

## Check it works

1. Ask the assistant to list your projects. You should see every project you own or joined, with a baseline commit.
2. Ask for the catalogue of one of them.
3. Ask it to check a small draft, for example one that modifies a requirement ID that does not exist. It should report `UNKNOWN_TARGET`.

## Settings

| Variable | Effect |
| --- | --- |
| `SPECMORROW_MCP_ENABLED` | `false` turns the endpoint off. Default `true` |
| `KEYCLOAK_AUDIENCE` | The audience tokens must carry. Default `specmorrow-api` |
