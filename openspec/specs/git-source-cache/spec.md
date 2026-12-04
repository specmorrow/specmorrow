---
sidebar_label: Git Source Cache
---

# Git Source Cache Specification

## Purpose

How Specmorrow reads a connected repository's OpenSpec source and history from a private, reusable bare Git cache that the GitHub App authorizes.

## Requirements

### Requirement: App-authorized reusable bare source cache

The backend SHALL acquire committed source through a private bare Git cache scoped by App, installation, and immutable repository identity on each backend instance. It SHALL verify current installation access for every new synchronization and SHALL NOT require a working checkout per file, OpenSpec change, or project user. Credentials SHALL remain ephemeral and absent from persisted cache configuration, process arguments, API responses, and logs. Existing API project authorization SHALL remain required regardless of cached content.

#### Scenario: First and subsequent imports
- **WHEN** an authorized project first synchronizes a verified repository and later synchronizes another revision
- **THEN** the backend creates one bare cache for that scope and incrementally fetches into it on later synchronization

#### Scenario: Installation access is revoked
- **WHEN** a new synchronization cannot verify access despite an existing warm cache
- **THEN** synchronization fails without publishing cached content as a new successful import, and previously saved database snapshots remain governed by existing project access rules

#### Scenario: Different installation scope
- **WHEN** two connections name the same repository through different installations
- **THEN** their Git cache authorization scopes remain separate

#### Scenario: Credential cleanup
- **WHEN** Git acquisition succeeds, fails, times out, or is cancelled
- **THEN** its temporary credentials are removed and no token remains in persisted Git configuration, process arguments, responses, or logs

### Requirement: Exact Git revisions feed immutable database imports

Baseline, archived prior-spec, and PR source import SHALL read exact verified Git commit objects and persist recognized files through existing validation and atomic snapshot/PR revision persistence. Every saved file SHALL retain normalized path, exact UTF-8 content, content hash, and archive classification, with repository and commit provenance on its revision. Existing file-count/byte limits, selected-path behavior, empty-import rules, content hashing, idempotency and source-specific review scopes SHALL be preserved. Recognized non-regular Git entries SHALL be rejected; repository code SHALL NOT execute. No endpoint contract change is introduced.

#### Scenario: Branch moves while reading source
- **WHEN** the default branch advances after the selected source SHA is resolved
- **THEN** all imported files belong to the original selected SHA and the next refresh can import the newer revision

#### Scenario: Persist specs and changes
- **WHEN** a valid revision contains current specs, active changes and archived changes
- **THEN** the complete recognized file set is stored in the database with exact contents and provenance before that revision becomes current

#### Scenario: Invalid source file
- **WHEN** a recognized file violates existing path, UTF-8, size, or collision rules, or is a symlink or submodule
- **THEN** the import fails without replacing the last successful database revision

#### Scenario: PR ref changes or cannot be read
- **WHEN** a fetched PR head differs from the verified metadata SHA or the required head is inaccessible
- **THEN** no mismatched revision is published and the last successful PR collection is retained with existing failure status

#### Scenario: Binding changes during acquisition
- **WHEN** a repository is disconnected or replaced before an in-flight import publishes
- **THEN** the obsolete operation cannot make its content current for the new binding

### Requirement: History acquisition preserves prior-baseline semantics

Archived prior baselines SHALL be derived only from history reachable from the selected source commit, using the archive-introduction commit and its first parent under the agreed sp-028 semantics. Existing saved prior baselines SHALL be reused. Definitive absence SHALL remain distinct from acquisition or traversal failure. Optional history failure SHALL NOT discard a valid baseline import, and missing results SHALL be retried within the agreed bounded history budget on later synchronizations.

#### Scenario: Real prior text
- **WHEN** an archive-introduction commit and its parent baseline file exist in the selected source history
- **THEN** the imported prior spec contains the exact parent file content rather than reconstructed current text

#### Scenario: Definitive absence
- **WHEN** complete inspected history establishes that the introduction has no parent or the parent has no baseline file
- **THEN** the existing unavailable result is stored for that archive/capability

#### Scenario: Incomplete history lookup
- **WHEN** a required object is missing, a fetch fails, or a bounded history lookup expires
- **THEN** no definitive unavailable result is stored for that failure, the valid baseline is retained, and a later sync retries the missing history

### Requirement: Disposable bounded caches preserve saved review evidence

Git operations SHALL have enforced deadlines, bounded output, bounded fetch concurrency, and hard per-cache and aggregate storage limits during acquisition. Unless configured otherwise, a Git fetch process SHALL be limited to 60 seconds, a cache to 256 MiB, and an instance to 2 concurrent fetches, and a cache idle for 7 days SHALL be eligible for eviction. The aggregate storage limit SHALL be configured per deployment. All limits SHALL be positive and validated at startup. Cache mutation, reading and eviction SHALL be serialized per physical cache. Existing logical synchronization/publication locks SHALL remain effective across backend instances. Failed initial acquisition SHALL NOT publish a partial cache. Cache loss, force-push, disconnect, and cleanup SHALL NOT delete persisted snapshots, PR revisions, prior specs or review decisions. Existing read endpoints SHALL serve saved content from the database without requiring Git availability.

#### Scenario: Acquisition exceeds a limit
- **WHEN** a Git process exceeds its deadline or reserved disk capacity
- **THEN** acquisition terminates within the configured bound, partial initial data is cleaned up, and existing successful database content remains readable

#### Scenario: Concurrent refresh and cleanup
- **WHEN** refreshes or eviction target the same physical cache concurrently
- **THEN** they serialize access and an in-use cache is not removed

#### Scenario: Cache is lost
- **WHEN** a cache is deleted or corrupted
- **THEN** database reads continue and the next authorized synchronization rebuilds the cache within the same resource limits

#### Scenario: Source history is rewritten or disconnected
- **WHEN** a previously imported commit becomes unreachable remotely or the project disconnects
- **THEN** its saved database content and decisions remain readable under existing authorization without depending on that Git object remaining cached

