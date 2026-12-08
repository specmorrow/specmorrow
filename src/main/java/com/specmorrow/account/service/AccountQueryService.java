package com.specmorrow.account.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.specmorrow.account.infrastructure.KeycloakAdminClient;
import com.specmorrow.dto.AccountDto;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static java.util.Comparator.comparing;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AccountQueryService {
    static final Set<String> MANAGED = Set.of("USER", "REVIEWER", "EXTERNAL_REVIEWER", "ADMIN");
    private final KeycloakAdminClient keycloak;

    @PreAuthorize("hasRole('ADMIN')")
    public List<AccountDto> list() {
        return keycloak.users().stream()
                .map(this::toDto)
                .sorted(comparing(AccountDto::getUsername))
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN') or #p0 == authentication.name")
    public AccountDto get(final String id) {
        return toDto(keycloak.user(id));
    }

    private AccountDto toDto(final Map<String, Object> user) {
        final String id = (String) user.get("id");
        final HashSet<String> roles = new HashSet<String>();
        keycloak.roleMappings(id).stream()
                .map(role -> (String) role.get("name"))
                .filter(MANAGED::contains)
                .forEach(roles::add);
        return AccountDto.builder()
                .accountId(id)
                .username((String) user.get("username"))
                .email((String) user.get("email"))
                .firstName((String) user.get("firstName"))
                .lastName((String) user.get("lastName"))
                .enabled(Boolean.TRUE.equals(user.get("enabled")))
                .roles(roles.stream().map(AccountDto.RolesEnum::fromValue).toList())
                .build();
    }
}
