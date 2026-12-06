package com.specmorrow.openspec.service;

import java.util.List;

import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OpenChangesQueryService")
class OpenChangesQueryServiceTest {
    @Nested
    @DisplayName("toChange")
    class ToChange {
        @Test
        @DisplayName("Should mark a pull request whose change content was not imported as not yet analysable")
        void notImported() {
            // Arrange
            final ChangePullRequestDto pr = new ChangePullRequestDto().number(7L).title("Pending").url("u").files(List.of());

            // Act
            final OpenChangesQueryService.OpenChange change = OpenChangesQueryService.toChange(pr);

            // Assert
            assertThat(change.analysable()).isFalse();
            assertThat(change.number()).isEqualTo(7);
            assertThat(change.touches()).isEmpty();
        }

        @Test
        @DisplayName("Should mark a pull request with an import error as not yet analysable")
        void importError() {
            // Arrange
            final ChangePullRequestDto pr = new ChangePullRequestDto().number(8L).title("Broken").url("u").error("boom")
                    .files(List.of(new OpenSpecSnapshotFileDto().path("changes/x/proposal.md").content("x")));

            // Act / Assert
            assertThat(OpenChangesQueryService.toChange(pr).analysable()).isFalse();
        }
    }
}
