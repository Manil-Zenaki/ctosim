package ctosim;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SurveyCtoExporterTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class SurveyCtoExporterSpacesAmendment7Test {
    @TempDir Path directory;

    static Stream<Arguments> storedText() {
        return Stream.of(
                arguments("calculate", "Tomates Mangues ", "Tomates Mangues"),
                arguments("calculate", "  500000.0   ", "  500000.0"),
                arguments("calculate", "1.2E7 ", "1.2E7"),
                arguments("calculate", "\t", "\t"),
                arguments("calculate", " \t ", " \t"),
                arguments("calculate", " \n  ", " \n"),
                arguments("calculate", "\u00a0  ", "\u00a0"),
                arguments("text", " x ", " x"),
                arguments("text", "   leading only", "   leading only"),
                arguments("text", "  déjà  vu  東京   ", "  déjà  vu  東京"),
                arguments("text", "  A & B, \"C\"  ", "  A & B, \"C\""),
                arguments("integer", "17   ", "17"),
                arguments("select_one fruit", "mango ", "mango"),
                arguments("decimal", "3.500  ", "3.500"),
                arguments("decimal", "  3.500  ", "  3.500"),
                arguments("decimal", "3.500\t  ", "3.500\t"),
                arguments("decimal", "  prix  net   ", "  prix  net"),
                arguments("date", "not a date   ", "not a date"));
    }

    @ParameterizedTest
    @MethodSource("storedText")
    void onlyTheRunOfSpacesAtTheEndIsRemoved(String type, String stored, String expected)
            throws Exception {
        assertValueBoth(single(directory, type), value(stored), expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"text", "calculate", "decimal", "integer", "date", "select_one fruit"})
    void oneOrManySpacesGiveAnEmptyCell(String type) throws Exception {
        var exporter = single(directory, type);
        assertValueBoth(exporter, value(" "), "");
        assertValueBoth(exporter, value("     "), "");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\t", "\n", "\r", "\r\n", "\u00a0", "\u2003", "\u202f", "\u3000"})
    void nonSpaceWhitespaceStopsTrimmingEvenAtTheVeryEnd(String suffix) throws Exception {
        var exporter = single(directory, "text");
        String kept = "  first  \n  last  " + suffix;
        assertValueBoth(exporter, value(kept), kept);
        assertValueBoth(exporter, value(kept + "   "), kept);
    }

    static Stream<Arguments> formattedValues() {
        return Stream.of(
                arguments("decimal", "-13.000  ", "-13"),
                arguments("decimal", "1.2E7 ", "12000000"),
                arguments("date", "2026-10-07  ", "Oct 7, 2026"),
                arguments("time", "08:30:20 ", "8:30:20 AM"),
                arguments("datetime", "2026-10-15T08:30:27.000+03:00   ", "Oct 15, 2026 8:30:27 AM"));
    }

    @ParameterizedTest
    @MethodSource("formattedValues")
    void trailingSpacesDoNotPreventTypeFormatting(String type, String stored, String expected)
            throws Exception {
        assertValueBoth(single(directory, type), value(stored), expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"file", "image", "audio", "video", "comments"})
    void attachmentNamesLoseTrailingSpacesBeforeUrlEncoding(String type) throws Exception {
        var exporter = single(directory, type);
        assertValueBoth(exporter, value(" a  b.txt  "), BASE + "uuid%3Aabc&file=+a++b.txt");
        assertValueBoth(exporter, value("   "), "");
    }

    @Test
    void trimmingForExportLeavesTheXmlAndDependentCalculationIntact() throws Exception {
        LoadedForm form = load(resource("amendment7-calculation.xml"));
        var catalog = catalog(directory, "Produce", "v08",
                field("answer", "text", "answer", 2),
                field("produce", "calculate", "produce", 3),
                field("receipt", "calculate", "receipt", 4));
        var exporter = new SurveyCtoExporter(catalog, form, "example");
        Submission submission = FormWalkerTestSupport.fixed(form, "Tomates");
        String original = submission.instanceXml();
        var submissions = List.of(submission);

        assertAll(
                () -> assertProduce(row(exporter.wide(submissions), 1)),
                () -> assertProduce(row(exporter.longFiles(submissions).get("Produce.csv"), 1)),
                () -> assertEquals(original, submission.instanceXml()),
                () -> assertEquals("Tomates Mangues ", FormWalkerTestSupport.value(submission, "produce")),
                () -> assertEquals("[Tomates Mangues ]", FormWalkerTestSupport.value(submission, "receipt")));
    }

    private static void assertProduce(Map<String, String> cells) {
        assertEquals("Tomates Mangues", cells.get("produce"));
        assertEquals("[Tomates Mangues ]", cells.get("receipt"));
    }
}
