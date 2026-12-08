# Tasks

## 1. Decision record

- [x] 1.1 Write ADR `docs/adr/sp-047-release-commit-on-main.md`, mark sp-042 superseded, and update `docs/adr/README.md`.

## 2. Workflows

- [x] 2.1 `main.yml`: add the `bump` job; run `build`, `publish` and `release` only for the `chore(release):` commit.
- [x] 2.2 Remove `version.yml`, `scripts/check-release-version.sh`, its `build.yml` step, and the `workflow_dispatch` trigger and comment in `build.yml`.

## 3. Guidance and verification

- [x] 3.1 Update the release paragraph in `README.md` and the intro in `CHANGELOG.md`; add the changelog entry.
- [x] 3.2 Run `openspec validate release-commit-on-main`, `scripts/check-spec-conventions.sh`, and a dry run of `scripts/bump-version.sh` with base `HEAD`.
- [ ] 3.3 After merge, verify the first main run releases; archive this change.
