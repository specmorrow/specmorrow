package com.specmorrow.common.fingerprint;

import java.util.List;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import static org.assertj.core.api.Assertions.assertThat;

@Label("ContentFingerprint property tests")
class ContentFingerprintPropertyTest {
    /** Verified to fail against a delimiter-only {@code String.join("|", fields)} mutant. */
    @Property(tries = 250)
    @Label("Should distinguish tuples regrouped across field boundaries")
    void regroupingFieldsChangesEncodingAndDigest(@ForAll("framingTuple") final List<String> fields) {
        // Arrange
        final String first = fields.get(0);
        final String middle = fields.get(1);
        final String last = fields.get(2);

        // Act / Assert
        assertThat(ContentFingerprint.canonicalize(first + "|" + middle, last))
                .isNotEqualTo(ContentFingerprint.canonicalize(first, middle + "|" + last));
        assertThat(ContentFingerprint.sha256Hex(first + "|" + middle, last))
                .isNotEqualTo(ContentFingerprint.sha256Hex(first, middle + "|" + last));
    }

    @Provide
    Arbitrary<List<String>> framingTuple() {
        return Arbitraries.strings()
                .withChars(':', ';', '~', '|', '0', '1', 'a', 'b')
                .ofMaxLength(6)
                .list()
                .ofSize(3);
    }
}
