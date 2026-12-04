# ADR sp-027: The ADMIN role grants access to and management of every project

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-16

Technical Story: OpenSpec change `manage-project-members`. Administrators need to support and audit every project and to manage its membership from the workspace.

## Context and Problem Statement

Project access was membership-only. `SP-P-0002` stated that a platform role alone never grants project access, so an administrator could not see a project until someone added them. Membership could be changed by the owner or by an administrator who was already a member. Who can see and manage a project they have not joined?

## Decision Drivers

* Administrators must be able to find, support and audit every project.
* Membership must be changeable from the workspace without an existing member's help.
* The audit trail of requirement decisions must only contain people who were on the project.
* One access gate must stay authoritative, keeping sp-019's non-disclosure rules.

## Considered Options

* Membership-only access (status quo).
* `ADMIN` grants read access only.
* `ADMIN` grants read and management access; decisions still require membership.
* `ADMIN` acts as a member of every project.

## Decision Outcome

Chosen option: "`ADMIN` grants read and management access; decisions still require membership". It meets the support and membership drivers without letting people who never joined a project record decisions in its audit trail.

* A caller with the Keycloak `ADMIN` realm role SHALL be able to list, read and manage every non-deleted project and its project-scoped data. Managing covers rename, GitHub connect/disconnect, and membership changes.
* Only callers with the `ADMIN` role SHALL change project membership or rename a project. Ownership alone SHALL NOT grant management rights.
* Recording a requirement decision SHALL require the caller to be the project's owner or an active member, including for administrators.
* No other platform role SHALL grant access to a project the caller has not joined. Such callers keep the non-disclosing not-found response from sp-019.
* `ProjectAccessService` SHALL remain the single gate for project access. It resolves the administrator role from the authenticated principal through `CallerRoles`, so project-scoped services cannot omit the check.
* Project responses SHALL report `canManage` and `member` so clients can show management and decision controls accurately. The service stays authoritative.

### Positive Consequences

* Administrators can support every project and manage membership from the project page.
* Decision history keeps a clear meaning: every decision came from someone on the project.

### Negative Consequences

* Every `ADMIN` can read all project content, including specification and pull-request text. Granting the role is therefore a workspace-wide trust decision.
* Owners without the `ADMIN` role lose rename and membership rights. Only administrators can create projects, so existing owners are expected to hold the role.

## Links

* Amends [sp-019: API access and external identifier handling](sp-019-api-access-and-identifiers.md)
* Relates to [sp-017: Keycloak resource server](sp-017-keycloak-resource-server.md)
* Relates to [sp-025: GitHub App project source snapshots](sp-025-github-app-project-source-snapshots.md)
