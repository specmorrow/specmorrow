---
sidebar_label: Service API Integration
---

# Service API Integration Specification

## Purpose

Outbound HTTP integration defaults for Feign clients.

## Requirements

### Requirement: Feign client scanning

The system SHALL enable Feign clients under the `com.specmorrow` base package.

#### Scenario: Application startup

- **WHEN** the application context starts
- **THEN** every `@FeignClient`-annotated interface under `com.specmorrow` is registered as a usable client bean

### Requirement: Basic Feign request/response logging

The system SHALL log Feign requests and responses at `BASIC` verbosity via an SLF4J-backed logger, recording method, URL, response status, and execution time without headers or
bodies.

#### Scenario: Outbound Feign call

- **WHEN** a Feign client method is invoked
- **THEN** the method, URL, response status, and execution time are logged through SLF4J at the level enabled by the logging configuration, and neither request/response headers nor
  bodies are logged

### Requirement: Compression for outbound and inbound HTTP

The system SHALL enable Feign response compression while leaving request compression disabled by default.

#### Scenario: Feign client receives a response

- **WHEN** a Feign call receives a compressed response from a downstream service
- **THEN** the response is decompressed transparently

#### Scenario: Feign client sends a request

- **WHEN** a Feign call sends a request body
- **THEN** the request body is not compressed, per the default `feign.compression.request.enabled: false`

### Requirement: Per-client Feign configuration scopes resilience and decoding

The system SHALL scope a Feign client's retry policy and response-decoding tolerance to that client alone, declared in its own `configuration` class, never inherited by other Feign
clients. A circuit breaker, once enabled for outbound Feign calls, SHALL maintain a separate breaker instance per client, so one client's open breaker does not affect calls to
another client.

#### Scenario: A per-client decoder does not leak to other clients

- **WHEN** one Feign client's configuration class declares a response decoder tolerant of values its schema doesn't cover
- **THEN** every other Feign client continues decoding responses with the default, strict behaviour

#### Scenario: One client's open breaker does not affect another client

- **WHEN** the circuit breaker for one Feign client is open
- **THEN** calls to a different Feign client are unaffected and proceed normally

#### Scenario: A per-client retry policy does not leak to other clients

- **WHEN** one Feign client's configuration class declares a retry policy for its own calls
- **THEN** a Feign client with no such policy is not retried

### Requirement: Every Feign client is retried and concurrency-bounded

The system SHALL apply `@Retryable` and `@ConcurrencyLimit` to every Feign client's outbound call, so each is retried on a bounded, jittered backoff for that client's own
transient- failure type and bounded in its concurrent in-flight calls. This applies to every Feign client this service integrates, present and future — it is not specific to any
one client.

#### Scenario: A Feign client's outbound call is retried and bounded

- **WHEN** a Feign client's outbound call is wrapped for use by this service
- **THEN** that call carries both `@Retryable`, declaring the exception type this client's own transport considers transient, and `@ConcurrencyLimit`

#### Scenario: Different clients retry on different failures

- **WHEN** two Feign clients each declare their own transient-exception type via
  `@Retryable`
- **THEN** a failure that is transient for one client's `@Retryable` does not trigger a retry for the other
