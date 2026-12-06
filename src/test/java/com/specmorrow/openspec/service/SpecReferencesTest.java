package com.specmorrow.openspec.service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SpecReferences")
class SpecReferencesTest {
    @Nested
    @DisplayName("resolve")
    class Resolve {
        private List<SpecRequirementParser.Requirement> baseline(final String policyText) {
            final String policy = "## Requirements\n### Requirement: `MEM-PO-0001` Policy\n" + policyText + "\n";
            final String access = "## Requirements\n### Requirement: `SE-AC-0004` Access\nSee SE-AC-0004 itself.\n";
            final java.util.ArrayList<SpecRequirementParser.Requirement> all = new java.util.ArrayList<>();
            all.addAll(SpecRequirementParser.parse("specs/mem/policy/spec.md", policy).requirements());
            all.addAll(SpecRequirementParser.parse("specs/se/access/spec.md", access).requirements());
            return all;
        }

        @Test
        @DisplayName("Should link a mention in another capability to the defined requirement")
        void linksCrossCapabilityMention() {
            // Act
            final Map<String, Set<String>> references = SpecReferences.resolve(baseline("Depends on SE-AC-0004."));

            // Assert
            assertThat(references.get("MEM-PO-0001")).containsExactly("SE-AC-0004");
        }

        @Test
        @DisplayName("Should not link IDs that the baseline does not define")
        void skipsUnknownIds() {
            // Act
            final Map<String, Set<String>> references = SpecReferences.resolve(baseline("Mentions XX-YY-0099."));

            // Assert
            assertThat(references.get("MEM-PO-0001")).isEmpty();
        }

        @Test
        @DisplayName("Should not link a requirement to itself")
        void skipsSelfMentions() {
            // Act
            final Map<String, Set<String>> references = SpecReferences.resolve(baseline("Text."));

            // Assert
            assertThat(references.get("SE-AC-0004")).isEmpty();
        }

        @Test
        @DisplayName("Should find mentions in scenarios as well as requirement text")
        void readsScenarios() {
            // Act
            final Map<String, Set<String>> references =
                    SpecReferences.resolve(baseline("Text.\n#### Scenario: S\n- **THEN** SE-AC-0004 applies"));

            // Assert
            assertThat(references.get("MEM-PO-0001")).containsExactly("SE-AC-0004");
        }
    }
}
