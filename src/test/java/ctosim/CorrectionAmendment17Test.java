package ctosim;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class CorrectionAmendment17Test {
    @Test
    void correctionIsARecord() {
        assertTrue(Correction.class.isRecord());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " x", "x\t"})
    void directConstructionDoesNotValidateOrTrimNames(String field) {
        assertEquals(field, new Correction(field, "answer", 0.5).field());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", " 001 "})
    void directConstructionPreservesEvenNullAndEmptyAnswers(String value) {
        assertEquals(value, new Correction("x", value, 0.5).value());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1, 1.5, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void directConstructionDoesNotRejectOrClampInvalidRates(double rate) {
        assertEquals(rate, new Correction("x", null, rate).rate());
    }
}
