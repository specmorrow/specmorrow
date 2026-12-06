package com.specmorrow.infra.configuration.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Realm roles of the authenticated caller, as mapped by {@link SecurityConfiguration}. */
@Component
public class CallerRoles {
    /** True when the caller holds the external reviewer role and no role that reads scenarios (SP-K-0004). */
    public boolean isExternalReviewerOnly() {
        final Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        final java.util.Set<String> roles = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .collect(java.util.stream.Collectors.toSet());
        return roles.contains("ROLE_EXTERNAL_REVIEWER")
                && java.util.stream.Stream.of("ROLE_USER", "ROLE_REVIEWER", "ROLE_ADMIN").noneMatch(roles::contains);
    }

    public boolean isAdministrator() {
        final Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
