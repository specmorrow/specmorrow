package com.specmorrow.account;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import com.specmorrow.account.exception.AccountDirectoryUnavailableException;
import com.specmorrow.account.exception.AccountNotFoundException;
import com.specmorrow.account.infrastructure.KeycloakAdminClient;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

/** Account lookups other modules may use; it lives in the module's base package so Spring Modulith exposes it (ADR sp-014). */
@Service
@RequiredArgsConstructor
public class AccountDirectory {
    private final KeycloakAdminClient keycloak;

    /** An account that can be mentioned. */
    public record Person(String subject, String username, String displayName) { }

    /** The account's full name, or its username without one; empty when Keycloak has no such account. */
    public Optional<String> displayName(final String accountId) {
        final Map<String, Object> user;
        try {
            user = keycloak.user(accountId);
        } catch (final AccountNotFoundException exception) {
            return Optional.empty();
        }
        return Optional.of(name(user));
    }

    /**
     * The enabled accounts among {@code subjects}, in the given order; unknown and disabled accounts are left out.
     * Fails rather than returning fewer people when Keycloak cannot answer (SP-C-0013).
     */
    public List<Person> enabled(final Collection<String> subjects) {
        final List<Person> people = new ArrayList<>();
        for (final String subject : subjects) {
            final Map<String, Object> user;
            try {
                user = keycloak.user(subject);
            } catch (final AccountNotFoundException exception) {
                continue;
            } catch (final RestClientException exception) {
                throw new AccountDirectoryUnavailableException();
            }
            if (Boolean.TRUE.equals(user.get("enabled")) && user.get("username") instanceof String username) {
                people.add(new Person(subject, username, name(user)));
            }
        }
        return people;
    }

    private static String name(final Map<String, Object> user) {
        final String name = Stream.of(user.get("firstName"), user.get("lastName"))
                .filter(part -> part instanceof String text && !text.isBlank())
                .map(Object::toString).collect(Collectors.joining(" "));
        return name.isBlank() ? (String) user.get("username") : name;
    }

    /**
     * The account's display name for showing an actor, or the subject when Keycloak has no such account (ADR sp-032).
     * Shared across callers by an explicit key; a failed Keycloak call throws and is not cached.
     */
    @Cacheable(cacheNames = "account-names", key = "#accountId")
    public String nameOrSubject(final String accountId) {
        return displayName(accountId).orElse(accountId);
    }
}
