package com.specmorrow.account.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.specmorrow.account.exception.AccountSelfDisableException;
import com.specmorrow.account.exception.DuplicateAccountUsernameException;
import com.specmorrow.account.infrastructure.KeycloakAdminClient;
import com.specmorrow.dto.AccountDto;
import com.specmorrow.dto.CreateAccountRequest;
import com.specmorrow.dto.UpdateAccountRequest;
import com.specmorrow.dto.UpdateOwnProfileRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class AccountMutationService {
    private final KeycloakAdminClient keycloak;
    private final AccountQueryService accounts;

    @PreAuthorize("hasRole('ADMIN')")
    public AccountDto create(final CreateAccountRequest request) {
        if (keycloak.users().stream()
                .anyMatch(
                        user ->
                                request.getUsername()
                                        .equalsIgnoreCase((String) user.get("username")))) {
            throw new DuplicateAccountUsernameException();
        }
        final Map<String, Object> user =
                new HashMap<>(
                        Map.of(
                                "username",
                                request.getUsername(),
                                "email",
                                request.getEmail(),
                                "firstName",
                                request.getFirstName(),
                                "lastName",
                                request.getLastName(),
                                "enabled",
                                false,
                                "emailVerified",
                                false));
        final String id = keycloak.create(user);
        keycloak.setPassword(id, request.getPassword());
        addRoles(
                id,
                request.getRoles().stream()
                        .map(Enum::name)
                        .collect(java.util.stream.Collectors.toSet()));
        user.put("enabled", true);
        keycloak.update(id, user);
        return accounts.get(id);
    }

    private void addRoles(final String id, final Set<String> requested) {
        keycloak.addRoles(id, desired(requested));
    }

    @PreAuthorize("hasRole('ADMIN')")
    public AccountDto update(final UpdateAccountRequest request, final String currentAccountId) {
        final String id = request.getAccountId();
        if (id.equals(currentAccountId) && Boolean.FALSE.equals(request.getEnabled())) {
            throw new AccountSelfDisableException();
        }
        final Map<String, Object> user = keycloak.user(id);
        user.put("email", request.getEmail());
        user.put("firstName", request.getFirstName());
        user.put("lastName", request.getLastName());
        user.put("enabled", request.getEnabled());
        keycloak.update(id, user);
        replaceRoles(
                id,
                request.getRoles().stream()
                        .map(Enum::name)
                        .collect(java.util.stream.Collectors.toSet()));
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            keycloak.setPassword(id, request.getPassword());
        }
        return accounts.get(id);
    }

    private void replaceRoles(final String id, final Set<String> requested) {
        final List<Map<String, Object>> managed =
                keycloak.roleMappings(id).stream()
                        .filter(role -> AccountQueryService.MANAGED.contains(role.get("name")))
                        .toList();
        keycloak.removeRoles(id, managed);
        keycloak.addRoles(id, desired(requested));
    }

    private List<Map<String, Object>> desired(final Set<String> requested) {
        final Set<String> roles = new HashSet<>(requested);
        roles.add("USER");
        if (roles.contains("ADMIN")) {
            roles.add("REVIEWER");
        }
        return roles.stream().map(keycloak::role).toList();
    }

    @PreAuthorize("isAuthenticated() and #p0 == authentication.name")
    public AccountDto updateOwnProfile(final String id, final UpdateOwnProfileRequest request) {
        final Map<String, Object> user = keycloak.user(id);
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            keycloak.setPassword(id, request.getPassword());
        }
        user.put("email", request.getEmail());
        user.put("firstName", request.getFirstName());
        user.put("lastName", request.getLastName());
        keycloak.update(id, user);
        return accounts.get(id);
    }
}
