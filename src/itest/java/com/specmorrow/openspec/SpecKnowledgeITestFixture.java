package com.specmorrow.openspec;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A small baseline with cross-capability references and one capability too large for one response. */
public final class SpecKnowledgeITestFixture {
    private SpecKnowledgeITestFixture() { }

    public static Map<String, String> baseline() {
        final Map<String, String> files = new HashMap<>();
        files.put("openspec/specs/mem/policy/spec.md",
                "## Purpose\n\nPolicies of the " + UUID.randomUUID() + " scheme.\n\n## Requirements\n\n"
                        + "### Requirement: `MEM-PO-0001` Benefit accumulation applies per member\n\n"
                        + "Benefit accumulation SHALL be tracked per member. See SE-AC-0004.\n\n"
                        + "#### Scenario: Tracked\n- **WHEN** a claim is paid\n- **THEN** the total grows\n\n"
                        + "### Requirement: `MEM-PO-0010` Policy lookups are checked\n\nDepends on SE-AC-0004.\n");
        files.put("openspec/specs/se/access/spec.md",
                "## Requirements\n\n### Requirement: `SE-AC-0004` Access is checked\n\nEvery read SHALL be checked.\n\n"
                        + "#### Scenario: Denied\n- **WHEN** no access\n- **THEN** refused\n");
        files.put("openspec/specs/ri/exposure/spec.md",
                "## Requirements\n\n### Requirement: `RI-EX-0001` Exposure is answerable as at a date\n\nText one.\n\n"
                        + "### Requirement: `RI-EX-0002` Exposure is summed\n\nText two.\n");
        final StringBuilder big = new StringBuilder("## Purpose\n\nA very large capability.\n\n## Requirements\n\n");
        for (int i = 1; i <= 40; i++) {
            big.append("### Requirement: `BIG-CA-%04d` Sprawling requirement %d\n\n".formatted(i, i))
                    .append(("Sprawling text " + i + " ").repeat(400)).append("\n\n");
        }
        files.put("openspec/specs/big/cap/spec.md", big.toString());
        return files;
    }
}
