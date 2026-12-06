# Using Specmorrow from Claude or Codex (MCP)

Specmorrow serves your project's baseline specifications to an AI client over the Model Context Protocol (MCP). You discuss a change in your own Claude or Codex client. The client
asks Specmorrow for exactly the requirements it needs and checks the draft for conflicts. Specmorrow calls no language model and stores no conversation.

The endpoint is `https://<your Specmorrow host>/mcp`. It uses the same Keycloak sign-in and the same project access rules as the web app (sp-017, sp-027).

## Tools

| Tool                  | What it does                                                                                                     |
|-----------------------|------------------------------------------------------------------------------------------------------------------|
| `list_projects`       | The projects you can ask about, with their reference and the commit of their latest indexed baseline. Start here |
| `catalogue`           | Every capability with path, label, purpose and requirement count                                                 |
| `search_requirements` | Words or an exact requirement ID, optionally under a capability prefix. Up to 25 results, 10 by default          |
| `get_requirement`     | Up to 20 requirements in full, each by ID or by capability and title                                             |
| `read_spec`           | One capability in document order. Long ones come in parts: call again with `from` set to `next`                  |
| `related`             | Requirements that mention, or are mentioned by, one requirement, up to depth 2                                   |
| `open_changes`        | Open change pull requests and the requirements each touches                                                      |
| `check_conflicts`     | Structural conflicts of an open pull request or of draft delta text (at most 256 KB)                             |
| `get_change_request`  | One change request raised in Specmorrow, by its number such as `CR-0042`, with the requirement, quote, suggestion, replies and status |

Every answer comes from the project's latest fully indexed baseline and names its source commit. A response is cut at about 100,000 characters; when it is, it says `partial` and
gives the position to continue from. People who hold only the external reviewer role get requirement text without scenarios.

`check_conflicts` reports `UNKNOWN_TARGET`, `ALREADY_EXISTS`, `DUPLICATE_ID` and `DANGLING_REFERENCE` (these would block a proposal), and `CONCURRENT_CHANGE` and
`UNADDRESSED_DEPENDENT` (advisory).

Send specification text only. Do not paste health, member, claims or other restricted data into a conversation with these tools.

## Propose a change

One more tool writes: `propose_change` turns an agreed draft into a pull request in the project's repository. The `propose-change` prompt guides the conversation. In Claude Code,
run `/mcp__specmorrow__propose-change`; in other clients pick the prompt from the prompt list.

### Start from a change request

A reviewer who requested a change in Specmorrow can turn it into a proposal. The thread shows the change request's number, for example `CR-0042`, and Turn into a change proposal shows the command:

```sh
/mcp__specmorrow__propose-change CR-0042
```

The first argument of the prompt is the change request number, the second an optional first description of the idea. The prompt carries only the number. The assistant reads the change request itself with `get_change_request`, which checks your access, and starts the interview from what the reviewer wrote. It tells you when the requirement has changed since the request or the request is no longer open. When it calls `propose_change` it passes the number: the pull request description names the change request, and the thread lists the pull request. The thread stays open; a person moves its status. Without a number the prompt works as before. A first argument that is not a change request number is refused.

1. The assistant interviews you about why, scope, affected requirements and open questions, and keeps asking until nothing is unclear.
2. It finds the affected requirements, drafts `proposal.md`, optionally `design.md` and `tasks.md`, and one delta spec per capability, then runs `check_conflicts`.
3. It shows you the change name, the files and the findings, and asks you to confirm.
4. After you confirm it calls `propose_change`. Specmorrow opens a pull request against the default branch that adds only `openspec/changes/<name>/`. Its description names you by
   display name and lists the advisory findings. Specmorrow never merges.

The change name is lowercase words joined by hyphens, at most 64 characters. The files are `proposal.md` (required), `design.md`, `tasks.md` and at least one
`specs/<capability>/spec.md`, at most 256 KB in all. Any other path is refused.

- A blocking finding (`UNKNOWN_TARGET`, `ALREADY_EXISTS`, `DUPLICATE_ID`, `DANGLING_REFERENCE`) stops the proposal. Fix the draft and send it again. Advisory findings go into the
  pull request.
- Sending the same files again returns the same pull request. A name already used by another proposal, or by a branch or change folder in the repository, is refused: choose another
  name.
- If GitHub fails after the branch was made, Specmorrow deletes the branch and says the proposal can be sent again.
- Only the project's owner or a member may propose. An administrator who has not joined the project, and anyone who holds only the external reviewer role, may not.
- The pull request is opened by the project's GitHub App, so GitHub does not let the App approve it. A person with write access approves it on GitHub, under the repository's branch
  protection. Specmorrow still shows and records the decisions on its requirements.

The files must contain specification text only: no health, member, claims or other restricted data, credentials or personal details.

**GitHub App permission.** Before the first proposal in a repository, the owner of the App installation must accept **Contents: read and write** and **Pull requests: read and
write** (see [GitHub OpenSpec connections](github-openspec.md#change-proposals)). Until then `propose_change` answers that the repository connection is not set up for proposals,
and nothing is created. The read tools keep working.

## Connect a client

The sign-in uses the public Keycloak client `specmorrow-mcp` (authorization code with PKCE). Keycloak must have it, with the `specmorrow-api` audience mapper: the bundled realm
import creates both, and [Running Specmorrow in production](production.md#upgrade-and-roll-back) says how to add them to an existing realm.

**Claude Code**

```sh
claude mcp add --transport http --client-id specmorrow-mcp --callback-port 8765 specmorrow https://specmorrow.example.com/mcp
```

Claude Code does not register itself with Keycloak, so it needs the client ID and a fixed callback port. Keycloak must allow `http://localhost:8765/callback` on `specmorrow-mcp`;
the bundled realm import does. Run `/mcp` in Claude Code and choose **Authenticate**. To use another port, add `http://localhost:<port>/callback` to **Valid redirect URIs** of
`specmorrow-mcp` and pass the same port to `--callback-port`.

**Codex**: add `https://specmorrow.example.com/mcp` as a streamable HTTP MCP server in your Codex configuration and sign in when asked.

**claude.ai**: an organization owner adds a custom connector with the same URL. The connector's redirect address must be allowed on the `specmorrow-mcp` client. That address is not
set up yet.

The client commands above follow the clients' documentation and have not been checked against every client version. If the browser sign-in ends with an invalid redirect address,
add the address your client shows to **Valid redirect URIs** of `specmorrow-mcp`.

## Check it works

1. Ask the assistant to list your projects. You should see every project you own or joined, with a baseline commit.
2. Ask for the catalogue of one of them.
3. Ask it to check a small draft, for example one that modifies a requirement ID that does not exist. It should report `UNKNOWN_TARGET`.
4. Optional, against a test repository: start the `propose-change` prompt, describe a small change, confirm, and check that the pull request appears in the repository and, after
   the next discovery, in Specmorrow.

## Settings

| Variable                         | Effect                                                                                      |
|----------------------------------|---------------------------------------------------------------------------------------------|
| `SPECMORROW_MCP_ENABLED`         | `false` turns the endpoint off. Default `true`                                              |
| `SPECMORROW_MCP_PROPOSE_ENABLED` | `false` turns off only `propose_change` and its prompt. The read tools stay. Default `true` |
| `KEYCLOAK_AUDIENCE`              | The audience tokens must carry. Default `specmorrow-api`                                    |
