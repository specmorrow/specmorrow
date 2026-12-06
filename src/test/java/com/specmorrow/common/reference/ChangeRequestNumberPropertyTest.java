package com.specmorrow.common.reference;

import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import static org.assertj.core.api.Assertions.assertThat;

@Label("Change request number property tests")
class ChangeRequestNumberPropertyTest {
    /** SP-C-0018, SP-K-0020: a number shown to a person always reads back as itself. */
    @Property(tries = 2000)
    @Label("Should read back every formatted number")
    void formatThenParse(@ForAll @IntRange(min = 1, max = 999_999_999) final int number) {
        // Arrange / Act
        final String written = ChangeRequestNumber.format(number);

        // Assert
        assertThat(ChangeRequestNumber.parse(written)).hasValue(number);
        assertThat(ChangeRequestNumber.parse(written.toLowerCase(java.util.Locale.ROOT))).hasValue(number);
    }

    /** SP-K-0023: whatever text arrives, only digits ever reach a lookup. */
    @Property(tries = 5000)
    @Label("Should read a number only from text made of an optional CR- prefix and digits")
    void onlyDigits(@ForAll final String text) {
        // Arrange / Act
        final java.util.OptionalInt number = ChangeRequestNumber.parse(text);

        // Assert
        if (number.isPresent()) {
            assertThat(text.strip()).matches("(?i)(CR-)?[0-9]+");
            assertThat(number.getAsInt()).isPositive();
        }
    }
}
