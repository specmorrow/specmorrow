# Tasks

## 1. Implementation

- [x] 1.1 Update the signed-in user on renewal, sign out on a failed renewal, and renew an expired token on page load (`authentication.ts`).
- [x] 1.2 Set the realm and `specmorrow-web` session limits in `realm-specmorrow-prod.json`.
- [x] 1.3 Unit tests for the three web scenarios in `authentication.spec.ts`.
- [x] 1.4 Document the manual realm settings in `docs/production.md` and add the changelog entry.

## 2. Verification

- [x] 2.1 `openspec validate keep-sessions-alive`, `scripts/check-spec-conventions.sh`, `npm test`, `npm run build`.
- [ ] 2.2 Against a running Keycloak, sign in from Claude Code and confirm the MCP session survives past 5 minutes.
- [ ] 2.3 After merge, apply the realm values to the production realm and archive this change.
