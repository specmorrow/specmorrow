package com.specmorrow.account.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.specmorrow.account.exception.AccountSelfDisableException;
import com.specmorrow.account.exception.DuplicateAccountUsernameException;
import com.specmorrow.account.infrastructure.KeycloakAdminClient;
import com.specmorrow.dto.CreateAccountRequest;
import com.specmorrow.dto.UpdateAccountRequest;
import com.specmorrow.dto.UpdateOwnProfileRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AccountMutationService")
class AccountMutationServiceTest {
    @Mock
    private KeycloakAdminClient keycloak;
    @Mock
    private AccountQueryService accounts;
    @InjectMocks
    private AccountMutationService service;

    @Nested
    @DisplayName("create")
    class Create {
        @Test
        @DisplayName("Should create an enabled account with requested roles")
        @SuppressWarnings("unchecked")
        void createsAccount() {
            // Arrange
            when(keycloak.users()).thenReturn(List.of());
            when(keycloak.create(anyMap())).thenReturn("new-account");
            when(keycloak.role(anyString()))
                    .thenAnswer(invocation -> Map.of("name", invocation.getArgument(0)));
            final CreateAccountRequest request =
                    CreateAccountRequest.builder()
                            .username("new-user")
                            .email("new@example.test")
                            .firstName("New")
                            .lastName("User")
                            .password("password-123")
                            .roles(Set.of(CreateAccountRequest.RolesEnum.ADMIN))
                            .build();

            // Act
            service.create(request);

            // Assert
            verify(keycloak).setPassword("new-account", "password-123");
            final ArgumentCaptor<List<Map<String, Object>>> added =
                    ArgumentCaptor.forClass(List.class);
            verify(keycloak).addRoles(eq("new-account"), added.capture());
            assertEquals(
                    Set.of("ADMIN", "REVIEWER", "USER"),
                    added.getValue().stream()
                            .map(role -> role.get("name"))
                            .collect(Collectors.toSet()));
            verify(keycloak)
                    .update(
                            "new-account",
                            Map.of(
                                    "username",
                                    "new-user",
                                    "email",
                                    "new@example.test",
                                    "firstName",
                                    "New",
                                    "lastName",
                                    "User",
                                    "enabled",
                                    true,
                                    "emailVerified",
                                    false));
            verify(accounts).get("new-account");
        }

        @Test
        @DisplayName("Should reject a duplicate username before creating the account")
        void rejectsDuplicateUsername() {
            // Arrange
            when(keycloak.users()).thenReturn(List.of(Map.of("username", "ExistingUser")));
            final CreateAccountRequest request =
                    CreateAccountRequest.builder().username("existinguser").build();

            // Act / Assert
            assertThrows(DuplicateAccountUsernameException.class, () -> service.create(request));
            verify(keycloak, never()).create(anyMap());
            verify(keycloak, never()).addRoles(anyString(), anyList());
            verifyNoInteractions(accounts);
        }
    }

    @Nested
    @DisplayName("update")
    class Update {
        @Test
        @DisplayName("Should reject disabling the current account before contacting Keycloak")
        void rejectsDisablingCurrentAccount() {
            // Arrange
            final UpdateAccountRequest request =
                    UpdateAccountRequest.builder().accountId("current-user").enabled(false).build();

            // Act / Assert
            final AccountSelfDisableException exception =
                    assertThrows(
                            AccountSelfDisableException.class,
                            () -> service.update(request, "current-user"));
            assertEquals(409, exception.getStatusCode().value());
            verifyNoInteractions(keycloak);
        }
    }

    @Nested
    @DisplayName("updateOwnProfile")
    class UpdateOwnProfile {
        @Test
        @DisplayName(
                "Should update profile fields without changing the password when none is supplied")
        void updatesProfileWithoutPassword() {
            // Arrange
            final Map<String, Object> user = account();
            when(keycloak.user("current-user")).thenReturn(user);
            final UpdateOwnProfileRequest request =
                    UpdateOwnProfileRequest.builder()
                            .email("new@example.test")
                            .firstName("New")
                            .lastName("Name")
                            .build();

            // Act
            service.updateOwnProfile("current-user", request);

            // Assert
            verify(keycloak).update("current-user", user);
            verify(keycloak, never()).setPassword(anyString(), anyString());
            verify(accounts).get("current-user");
        }

        @Test
        @DisplayName("Should change the password when a new password is supplied")
        void changesPasswordWhenSupplied() {
            // Arrange
            when(keycloak.user("current-user")).thenReturn(account());
            final UpdateOwnProfileRequest request =
                    UpdateOwnProfileRequest.builder()
                            .email("user@example.test")
                            .firstName("User")
                            .lastName("Name")
                            .password("new-password-123")
                            .build();

            // Act
            service.updateOwnProfile("current-user", request);

            // Assert
            verify(keycloak).setPassword("current-user", "new-password-123");
        }
    }

    private Map<String, Object> account() {
        return new HashMap<>(
                Map.of(
                        "id",
                        "current-user",
                        "username",
                        "user",
                        "email",
                        "user@example.test",
                        "firstName",
                        "User",
                        "lastName",
                        "Name",
                        "enabled",
                        true));
    }
}
