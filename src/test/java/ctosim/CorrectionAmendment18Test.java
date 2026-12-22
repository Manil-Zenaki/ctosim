package ctosim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CorrectionAmendment18Test {
    @Test
    void threeArgumentConstructorSuppliesTheTwoAbsentSettings() {
        Correction correction = new Correction("crop", "rice", 0.25);

        assertEquals(List.of(), correction.instance());
        assertNull(correction.condition());
        assertEquals(new Correction("crop", "rice", 0.25, List.of(), null), correction);
    }

    @Test
    void fiveArgumentConstructorKeepsTheComponentsWithoutValidatingThem() {
        Correction correction = new Correction(" crop ", "", -1, List.of(0, -2), "  ${bad} = ");

        assertEquals(" crop ", correction.field());
        assertEquals("", correction.value());
        assertEquals(-1.0, correction.rate());
        assertEquals(List.of(0, -2), correction.instance());
        assertEquals("  ${bad} = ", correction.condition());
    }

    @Test
    void directConstructionDoesNotApplyParserDefaultsOrRejectNulls() {
        Correction correction = new Correction(null, null, 2, null, null);

        assertNull(correction.instance());
        assertNull(correction.condition());
    }
}
