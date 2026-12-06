package com.specmorrow.openspec.service;

import java.util.List;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import static org.assertj.core.api.Assertions.assertThat;

@Label("Change proposal path property tests")
class ChangeProposalPathPropertyTest {
    /** SP-K-0013: whatever path is offered, an accepted one is one of the four shapes and cannot leave the folder. */
    @Property(tries = 5000)
    @Label("Should never accept a path outside openspec/changes/<name>/")
    void acceptedPathsStayInsideTheFolder(@ForAll("paths") final String path) {
        // Arrange / Act
        final boolean accepted = ChangeProposalService.acceptedPath(path);

        // Assert
        if (accepted) {
            assertThat(path).doesNotStartWith("/").doesNotContain("..", "\\", "//", "\0", ":").doesNotEndWith("/");
            assertThat(path).matches("proposal\\.md|design\\.md|tasks\\.md|specs/[A-Za-z0-9_/-]+/spec\\.md");
            assertThat(java.nio.file.Path.of("/changes/x").resolve(path).normalize().toString()).startsWith("/changes/x/");
        }
    }

    @Provide
    Arbitrary<String> paths() {
        final Arbitrary<String> pieces = Arbitraries.of("..", ".", "/", "//", "\\", "specs", "spec.md", "proposal.md", "mem", "a-b", "%2e%2e",
                "\0", ":", "~", " ", "x", "A1", "_");
        return Arbitraries.oneOf(
                pieces.list().ofMaxSize(8).map(parts -> String.join("", parts)),
                pieces.list().ofMaxSize(4).map(parts -> "specs/" + String.join("/", parts) + "/spec.md"),
                Arbitraries.strings().ofMaxLength(20),
                Arbitraries.of(List.of("proposal.md", "design.md", "tasks.md", "specs/mem/spec.md", "specs/mem/policy/spec.md")));
    }
}
