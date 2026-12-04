/**
 * Enables Spring's native resilience annotations ({@link
 * org.springframework.resilience.annotation.Retryable} / {@link
 * org.springframework.resilience.annotation.ConcurrencyLimit}, via {@link
 * org.springframework.resilience.annotation.EnableResilientMethods} in {@link
 * com.specmorrow.infra.configuration.resilience.ResilienceConfiguration}) for the whole
 * application.
 *
 * <p><b>Convention for every Feign client this service integrates</b> (the {@code
 * service-api-integration} spec's general rule, applied in {@link
 * com.specmorrow.infra.configuration.github.GitHubOutboundCallService}, which wraps every {@link
 * com.specmorrow.infra.configuration.github.GitHubFeignClient} call): do not
 * annotate the {@code @FeignClient} interface method itself. Instead, wrap the raw client call in a
 * small {@code @Service} method carrying both annotations directly — {@code @Retryable}, scoped to
 * that client's own transient-failure exception type (never the client's whole exception hierarchy,
 * so an application-level error response is never retried), and {@code @ConcurrencyLimit}, to bound
 * how many calls to that client are in flight at once. Plain annotations, not a composed one: the
 * genericity that matters lives in this rule, stated once, not in a bespoke annotation type. The
 * next Feign client this service adds should follow the same shape rather than skip it.
 */
package com.specmorrow.infra.configuration.resilience;
