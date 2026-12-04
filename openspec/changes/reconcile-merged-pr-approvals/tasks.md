## Implementation

- [ ] 1. Extend PR discovery and import. Cover active, archived and moved roots in PR sync, list and review endpoint integration tests.
- [ ] 2. Implement idempotent approval reconciliation for either synchronization order and for later archival. Cover each review scenario in baseline endpoint integration tests, including independent PRs and superseding baseline decisions.
- [ ] 3. Render the approval provenance on the spec and test both layouts through the frontend.
- [ ] 4. Check ADRs sp-025, sp-026, sp-031 and sp-034 and linked decisions. Validate the change and run Gradle check and integrationTest plus frontend test and build before archive.
- [ ] 5. Exercise SP-RV-0062 through PR sync and review endpoints across two heads. Verify original approval attribution before and after merge, including a move with one edited sibling requirement.
