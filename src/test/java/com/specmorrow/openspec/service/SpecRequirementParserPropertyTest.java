package com.specmorrow.openspec.service;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import static org.assertj.core.api.Assertions.assertThat;

@Label("SpecRequirementParser property tests")
class SpecRequirementParserPropertyTest {
    /** SP-K-0001: fenced content never yields a requirement, whatever it holds. */
    @Property(tries = 500)
    @Label("Should never index a requirement heading that sits inside a fence")
    void fencedContentYieldsNoRequirements(@ForAll("fencedBodies") final String body, @ForAll("fences") final String fence) {
        // Arrange
        final String content = "## Requirements\n" + fence + "\n" + body + "\n" + fence + "\n";

        // Act / Assert
        assertThat(SpecRequirementParser.parse("p", content).requirements()).isEmpty();
    }

    @Provide
    Arbitrary<String> fences() {
        return Arbitraries.of("```", "````", "~~~");
    }

    @Provide
    Arbitrary<String> fencedBodies() {
        final Arbitrary<String> line = Arbitraries.oneOf(
                Arbitraries.strings().alpha().ofMaxLength(8).map(s -> "### Requirement: " + s),
                Arbitraries.strings().alpha().ofMaxLength(8).map(s -> "### Requirement: `AB-CD-0001` " + s),
                Arbitraries.strings().alpha().ofMaxLength(8).map(s -> "#### Scenario: " + s),
                Arbitraries.strings().alpha().ofMaxLength(8));
        return line.list().ofMinSize(1).ofMaxSize(6).map(lines -> String.join("\n", lines));
    }
}
