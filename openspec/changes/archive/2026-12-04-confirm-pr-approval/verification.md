# Verification: confirm-pr-approval

`SP-RV-0058` is frontend behaviour. Its tests are in `frontend/src/app/project-overview/project-overview.spec.ts`, describe block "PR approval confirmation and GitHub status (SP-RV-0058, SP-RV-0059)". They open PR 42's requirement page from a bookmark, with two changes in the PR, and record decisions through the stubbed `ReviewApi`.

| `SP-RV-0058` scenario | Test |
|---|---|
| Last requirement of the PR approved | "Last requirement of the PR approved: confirms on the page without moving and shows Sending" |
| Back to changes | "Back to changes: opens the Changes section and removes the confirmation" |
| PR not yet fully approved | "PR not yet fully approved: shows no confirmation" |
| PR already fully approved | "PR already fully approved: approving again shows no confirmation" |
| Baseline decision | "Baseline decision: shows no confirmation" |

`SP-RV-0059` API scenarios have endpoint tests in `src/itest/java/com/specmorrow/review/GetPullRequestApprovalTest.java`, nested `getPullRequestApproval`. These tests import PR 1 from the WireMock GitHub, record decisions through the API, wait for the approval listener, and then read the status. The page texts are covered by the frontend specs.

| `SP-RV-0059` scenario | Test |
|---|---|
| Approval accepted by GitHub | itest `submitted`; spec "GitHub status SUBMITTED: the PR change page shows \"Approved on GitHub\"" |
| Approval refused | itest `refused` (GitHub 403); spec "GitHub status REFUSED…" |
| Sending after the completing decision | spec "Last requirement of the PR approved…" (status line), "Dismiss: removes the confirmation and reads the GitHub status again" |
| Head commit without an attempt | itest `noneForNewHead`; spec "GitHub status NONE without a completing decision: the PR change page shows no status" |
| Approval withdrawn after submission | itest `keepsSubmittedAfterWithdrawal` |
| Unauthorized or unknown PR source | itest `hidesUnknownScopes` (non-member, unknown snapshot, unknown PR) |

The requirement text also names `SKIPPED`. It is covered by itest `skipped` (PR closed on GitHub before the approval) and spec "GitHub status SKIPPED…".
