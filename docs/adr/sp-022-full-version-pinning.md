# ADR sp-022: Pin full dependency and image versions

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-14

Technical Story: Make builds and deployed images reproducible and control when dependencies are upgraded.

## Context and Problem Statement

Floating or partial versions can resolve to different artifacts over time, reducing reproducibility and increasing supply-chain risk. Full version pinning improves reproducibility and upgrade control.

## Decision Drivers

* Reproduce builds from the same source and dependency declarations.
* Control and review dependency and base-image upgrades.

## Decision Outcome

All dependency and container image versions SHALL be pinned to full version numbers. Version updates SHALL be made as explicit reviewed changes; automated update tooling may propose them. Dynamic versions such as `latest`, major-only tags, and version ranges SHALL NOT be used for production dependencies or images.

## Consequences

* Dependency upgrades require explicit version changes.
* Build configuration remains reproducible and upgrades are reviewable.
