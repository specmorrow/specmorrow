package com.specmorrow.account;

import java.util.Map;
import com.specmorrow.account.exception.AccountNotFoundException;
import com.specmorrow.account.infrastructure.KeycloakAdminClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("AccountDirectory")
@SpringJUnitConfig(AccountDirectoryTest.Config.class)
class AccountDirectoryTest {
    @Autowired
    private AccountDirectory directory;
    @Autowired
    private KeycloakAdminClient keycloak;
    @Autowired
    private CacheManager caches;

    @BeforeEach
    void clear() {
        reset(keycloak);
        caches.getCache("account-names").clear();
    }

    @Nested
    @DisplayName("nameOrSubject")
    class NameOrSubject {
        @Test
        @DisplayName("Should return the full name, falling back to the username, and look each subject up once")
        void returnsCachedName() {
            // Arrange
            when(keycloak.user("a")).thenReturn(Map.of("firstName", "Ada", "lastName", "Lovelace", "username", "ada"));
            when(keycloak.user("b")).thenReturn(Map.of("username", "grace"));
            // Act
            directory.nameOrSubject("a");
            final String first = directory.nameOrSubject("a");
            final String second = directory.nameOrSubject("b");
            // Assert
            assertThat(first).isEqualTo("Ada Lovelace");
            assertThat(second).isEqualTo("grace");
            verify(keycloak, times(1)).user("a");
        }

        @Test
        @DisplayName("Should return the subject when Keycloak has no such account")
        void returnsSubjectForMissingAccount() {
            // Arrange
            when(keycloak.user("gone")).thenThrow(new AccountNotFoundException());
            // Act
            final String name = directory.nameOrSubject("gone");
            // Assert
            assertThat(name).isEqualTo("gone");
        }

        @Test
        @DisplayName("Should not cache a failed Keycloak call")
        void doesNotCacheFailure() {
            // Arrange
            when(keycloak.user("a")).thenThrow(new IllegalStateException("down"))
                    .thenReturn(Map.of("firstName", "Ada", "lastName", "Lovelace"));
            // Act
            assertThatThrownBy(() -> directory.nameOrSubject("a")).isInstanceOf(IllegalStateException.class);
            final String name = directory.nameOrSubject("a");
            // Assert
            assertThat(name).isEqualTo("Ada Lovelace");
        }
    }

    // Not @Configuration: integration tests component-scan this package, and the context must not pick it up.
    @EnableCaching
    static class Config {
        @Bean
        KeycloakAdminClient keycloak() {
            return mock(KeycloakAdminClient.class);
        }

        @Bean
        AccountDirectory directory(final KeycloakAdminClient keycloak) {
            return new AccountDirectory(keycloak);
        }

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("account-names");
        }
    }
}
