package com.specmorrow.infra.configuration.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import static org.springframework.security.config.http.SessionCreationPolicy.STATELESS;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(final HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(STATELESS))
                .authorizeHttpRequests(
                        authorizeHttpRequestsConfigurer ->
                                authorizeHttpRequestsConfigurer
                                        .requestMatchers("/api/**", "/mcp")
                                        .authenticated()
                                        // Health, info, the app shell, its assets and
                                        // runtime-config.js (ADR sp-036). Only info and health
                                        // are exposed as actuator endpoints.
                                        .anyRequest()
                                        .permitAll())
                .oauth2ResourceServer(
                        oauth ->
                                oauth.jwt(
                                        jwt ->
                                                jwt.jwtAuthenticationConverter(
                                                        jwtAuthenticationConverter())))
                .build();
    }

    @Bean
    Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter() {
        return jwt -> new JwtAuthenticationToken(jwt, roles(jwt), jwt.getSubject());
    }

    /** Spring Boot adds this to its JWK-set decoder; production configures it instead of the single {@code issuer-uri}. */
    @Bean
    @ConditionalOnProperty("specmorrow.keycloak.issuer-uris")
    OAuth2TokenValidator<Jwt> trustedIssuerValidator(
            @Value("${specmorrow.keycloak.issuer-uris}") final List<String> issuerUris) {
        return trustedIssuers(issuerUris);
    }

    /** Accept only tokens issued for Specmorrow (design D5a); Boot adds it to the decoder. */
    @Bean
    OAuth2TokenValidator<Jwt> audienceValidator(
            @Value("${specmorrow.security.audience}") final String audience) {
        return audience(audience);
    }

    static OAuth2TokenValidator<Jwt> audience(final String audience) {
        return new JwtClaimValidator<List<String>>(
                JwtClaimNames.AUD, audiences -> audiences != null && audiences.contains(audience));
    }

    static OAuth2TokenValidator<Jwt> trustedIssuers(final List<String> issuerUris) {
        return new JwtClaimValidator<Object>(
                JwtClaimNames.ISS, issuer -> issuer != null && issuerUris.contains(issuer.toString()));
    }

    private Collection<GrantedAuthority> roles(final Jwt jwt) {
        final Object realmAccess = jwt.getClaims().get("realm_access");
        if (!(realmAccess instanceof Map<?, ?> claims)) {
            return java.util.List.of();
        }
        final Object roles = claims.get("roles");
        if (!(roles instanceof Collection<?> values)) {
            return java.util.List.of();
        }
        return values.stream()
                .map(Object::toString)
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
    }
}
