package com.specmorrow.openspec.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import static org.assertj.core.api.Assertions.assertThat;

@Label("ConflictCheckService ordering property tests")
class ConflictCheckOrderPropertyTest {
    /** SP-K-0010: the same findings in any discovery order give identical output. */
    @Property(tries = 500)
    @Label("Should order the same findings identically whatever order they were found in")
    void orderIgnoresDiscoveryOrder(@ForAll("findings") final List<ConflictCheckService.Finding> findings, @ForAll final long seed) {
        // Arrange
        final List<ConflictCheckService.Finding> shuffled = new ArrayList<>(findings);
        Collections.shuffle(shuffled, new Random(seed));

        // Act / Assert
        assertThat(ConflictCheckService.order(shuffled)).isEqualTo(ConflictCheckService.order(findings));
    }

    @Property(tries = 200)
    @Label("Should order findings by kind first")
    void ordersByKind(@ForAll("findings") final List<ConflictCheckService.Finding> findings) {
        // Act
        final List<ConflictCheckService.Finding> ordered = ConflictCheckService.order(findings);

        // Assert
        assertThat(ordered).extracting(ConflictCheckService.Finding::kind).isSorted();
    }

    @Provide
    Arbitrary<List<ConflictCheckService.Finding>> findings() {
        final Arbitrary<ConflictCheckService.Finding> finding = Arbitraries.of(ConflictCheckService.Kind.values())
                .flatMap(kind -> Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(4).flatMap(capability ->
                        Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(4).flatMap(requirement ->
                                Arbitraries.strings().alpha().ofMaxLength(4).map(evidence ->
                                        new ConflictCheckService.Finding(kind, capability, requirement, evidence, null, null)))));
        return finding.list().ofMaxSize(12);
    }
}
