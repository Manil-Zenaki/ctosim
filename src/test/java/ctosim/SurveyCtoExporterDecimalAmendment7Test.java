package ctosim;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SurveyCtoExporterTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoExporterDecimalAmendment7Test {
    @TempDir Path directory;

    @ParameterizedTest
    @CsvSource({
            "500000.0, 500000",
            "-13.0, -13",
            "0.0, 0",
            "-0.0, 0",
            "-0.000E+9, 0",
            "1.2E7, 12000000",
            "-2.3500e+3, -2350",
            "1500E-2, 15",
            "42.00000, 42",
            "17, 17"
    })
    void wholeDecimalsUsePlainIntegerNotation(String stored, String expected) throws Exception {
        assertValueBoth(single(directory, "decimal"), value(stored), expected);
    }

    @ParameterizedTest
    @CsvSource({
            "9007199254740993.0, 9007199254740993",
            "-9223372036854775809.000, -9223372036854775809",
            "1E+24, 1000000000000000000000000"
    })
    void wholeDecimalsKeepDigitsBeyondDoubleAndLongPrecision(String stored, String expected)
            throws Exception {
        assertValueBoth(single(directory, "decimal"), value(stored), expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"3.5", "-3.5000", "0.0100", "12.00E-1", "1.2e-7",
            "1.00000000000000001", "9999999999999999.99"})
    void fractionalDecimalsKeepTheirExactSpelling(String stored) throws Exception {
        assertValueBoth(single(directory, "decimal"), value(stored), stored);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "inconnu", "prix 13.0", "1.0.0", "1E", "1,000.0", "NaN"})
    void emptyAndNonnumericDecimalsPassThrough(String stored) throws Exception {
        assertValueBoth(single(directory, "decimal"), value(stored), stored);
    }

    @Test
    void decimalTypeMatchingIgnoresCase() throws Exception {
        assertValueBoth(single(directory, "DeCiMaL"), value("12.0"), "12");
    }

    @ParameterizedTest
    @CsvSource({"calculate, 500000.0", "calculate, -0.0", "calculate, 1.2E7",
            "text, -13.0", "integer, 42.0", "select_one codes, 74.0"})
    void otherTypesKeepWholeNumberSpellings(String type, String stored) throws Exception {
        assertValueBoth(single(directory, type), value(stored), stored);
    }

    @Test
    void allFourGeopointComponentsKeepTheirDecimalParts() throws Exception {
        var exporter = single(directory, "geopoint");
        var submissions = List.of(value("0.0 74.0 -13.0 5.0"));
        assertAll(
                () -> assertCoordinates(row(exporter.wide(submissions), 1)),
                () -> assertCoordinates(row(exporter.longFiles(submissions).get("Export.csv"), 1)));
    }

    private static void assertCoordinates(Map<String, String> cells) {
        assertAll(
                () -> assertEquals("0.0", cells.get("value-Latitude")),
                () -> assertEquals("74.0", cells.get("value-Longitude")),
                () -> assertEquals("-13.0", cells.get("value-Altitude")),
                () -> assertEquals("5.0", cells.get("value-Accuracy")));
    }
}
