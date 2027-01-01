package ctosim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static ctosim.SurveyCtoExporterTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class SurveyCtoExporterRepeatAmendment7Test {
    @TempDir Path directory;
    private SurveyCtoExporter exporter;
    private Submission order;

    @BeforeEach
    void setUpOrder() throws Exception {
        var catalog = catalog(directory, "Orders", "v08",
                field("line", "begin repeat", "line", 2),
                field("amount", "decimal", "line/amount", 3),
                field("memo", "text", "line/memo", 4),
                field("tags", "select_multiple tags", "line/tags", 5));
        exporter = new SurveyCtoExporter(catalog, load(resource("amendment7-orders.xml")), "example");
        order = submission(1, "uuid:order", """
                <line><amount>1.2E7</amount><memo>  café  noir  </memo><tags>a b   </tags></line>
                <line><amount>3.500  </amount><memo>   </memo><tags>   </tags></line>
                <line><amount>-0.0</amount><memo>74.0 </memo><tags>b </tags></line>
                """);
    }

    static Stream<Arguments> repeatCells() {
        return Stream.of(
                arguments("amount", "12000000", "3.500", "0"),
                arguments("memo", "  café  noir", "", "74.0"),
                arguments("tags", "a b", "", "b"),
                arguments("tags_a", "1", "0", "0"),
                arguments("tags_b", "1", "0", "1"));
    }

    @ParameterizedTest
    @MethodSource("repeatCells")
    void eachRepeatValueIsFormattedInItsWideColumnAndLongRow(
            String field, String first, String second, String third) {
        var submissions = List.of(order);
        var wide = row(exporter.wide(submissions), 1);
        String lines = exporter.longFiles(submissions).get("Orders-line.csv");
        int index = 1;
        for (String expected : List.of(first, second, third)) {
            String column = field + "_" + index;
            assertEquals(expected, wide.get(column), "wide column " + column);
            assertEquals(expected, row(lines, index).get(field), "long row " + index + ", " + field);
            index++;
        }
    }

    @Test
    void writingBothLayoutsFormatsCellsWithoutChangingTheStoredValues() throws Exception {
        String original = order.instanceXml();
        exporter.writeAll(List.of(order), directory);
        var wide = row(Files.readString(directory.resolve("Orders_WIDE.csv")), 1);
        var line = row(Files.readString(directory.resolve("Orders-line.csv")), 1);
        assertAll(
                () -> assertEquals("12000000", wide.get("amount_1")),
                () -> assertEquals("  café  noir", wide.get("memo_1")),
                () -> assertEquals("12000000", line.get("amount")),
                () -> assertEquals("  café  noir", line.get("memo")),
                () -> assertEquals(original, order.instanceXml()));
    }
}
