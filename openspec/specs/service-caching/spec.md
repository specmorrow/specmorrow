---
sidebar_label: Service Caching
---

# Service Caching Specification

## Purpose

Caffeine-backed, toggleable application caching with per-user cache key generation.

## Requirements

### Requirement: Toggleable caching

The system SHALL provide a Caffeine-backed `CacheManager` whose activation is controlled by the `cache.enabled` property. When disabled, no caching SHALL occur.

#### Scenario: Caching enabled

- **WHEN** `cache.enabled` is `true`
- **THEN** the application uses a `CaffeineCacheManager` for all `@Cacheable` operations

#### Scenario: Caching disabled

- **WHEN** `cache.enabled` is `false`
- **THEN** the application uses a `NoOpCacheManager`, so every cache lookup misses and every method executes normally

### Requirement: Configurable cache expiry

The system SHALL expire cache entries after a configurable duration, expressed via `cache.duration` (integer) and `cache.timeUnit` (a `java.util.concurrent.TimeUnit`).

#### Scenario: Entry expires after configured write TTL

- **WHEN** an entry is written to the cache and `cache.duration`/`cache.timeUnit` elapse without the entry being rewritten
- **THEN** the entry is evicted and the next read is a cache miss

### Requirement: Per-user cache keys

The system SHALL generate cache keys scoped to the authenticated user so that no user can read another user's cached response.

#### Scenario: Authenticated request

- **WHEN** a `@Cacheable` method is invoked with a `JwtAuthenticationToken` present in the security context
- **THEN** the cache key includes the JWT subject and the token's expiration epoch second, joined with `-`, combined with a full-width (SHA-256) digest of an unambiguous,
  type-tagged, length-prefixed encoding of the method parameters (so distinct parameter sets cannot collide onto the same entry)

#### Scenario: Two callers issuing the same query

- **WHEN** two authenticated callers invoke the same `@Cacheable` method with the same parameters
- **THEN** their cache keys differ, so neither can be served the other's cached response, whatever their permissions

#### Scenario: Distinct parameter sets never share an entry

- **WHEN** one caller invokes a `@Cacheable` method with parameter sets that would collapse onto one string under a plain delimiter join (for example `["a", "b"]` and `["ab"]`)
- **THEN** the keys differ, because the parameter encoding is length-prefixed and type-tagged

#### Scenario: Unauthenticated or non-JWT request

- **WHEN** a `@Cacheable` method is invoked with no authentication, or an authentication that is not a `JwtAuthenticationToken`, present in the security context
- **THEN** the cache key uses a random UUID prefixed with `anonymous-`, ensuring the entry is never reused by a subsequent request
