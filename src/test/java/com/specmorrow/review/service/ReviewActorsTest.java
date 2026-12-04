package com.specmorrow.review.service;

import java.util.function.Function;
import com.specmorrow.account.AccountDirectory;
import com.specmorrow.dto.DecisionActorDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("ReviewActors")
class ReviewActorsTest {

    @Nested
    @DisplayName("resolver")
    class Resolver {
        @Test
        @DisplayName("Should resolve each subject once per response and return the subject when Keycloak fails")
        void resolvesOncePerResponse() {
            // Arrange
            final AccountDirectory accounts = mock(AccountDirectory.class);
            when(accounts.nameOrSubject("a")).thenReturn("Ada Lovelace");
            when(accounts.nameOrSubject("b")).thenThrow(new IllegalStateException("down"));
            final Function<String, DecisionActorDto> names = new ReviewActors(accounts).resolver();
            // Act
            names.apply("a");
            names.apply("b");
            final DecisionActorDto ada = names.apply("a");
            final DecisionActorDto unknown = names.apply("b");
            // Assert
            assertThat(ada.getDisplayName()).isEqualTo("Ada Lovelace");
            assertThat(unknown.getSubject()).isEqualTo("b");
            assertThat(unknown.getDisplayName()).isEqualTo("b");
            verify(accounts, times(1)).nameOrSubject("a");
            verify(accounts, times(1)).nameOrSubject("b");
        }
    }
}
