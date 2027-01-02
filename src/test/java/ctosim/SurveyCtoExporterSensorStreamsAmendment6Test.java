package ctosim;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SurveyCtoExporterTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoExporterSensorStreamsAmendment6Test {
    private static final String CONVERSATION = "sensor_stream conversation";
    private static final String ABC = BASE + "uuid%3Aabc&file=CV_abc_PERIOD_";
    private static final String LAB = "https://lab-2.surveycto.com/view/submission-attachment/?uuid=";

    @TempDir Path directory;

    private SurveyCtoExporter sensor(String type, String appearance) throws Exception {
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", "value");
        field.put("type", type);
        field.put("xpath", "/data/value");
        field.put("row", 2);
        if (appearance != null) field.put("appearance", appearance);
        var json = new ObjectMapper().writeValueAsString(Map.of(
                "form_id", "export_test", "title", "Export", "fields", List.of(field)));
        return new SurveyCtoExporter(catalogJson(directory, json), simpleForm(), "example");
    }

    private SurveyCtoExporter streams() throws Exception {
        return new SurveyCtoExporter(catalogJson(directory, resource("sensor-streams.json")),
                load(resource("sensor-streams.xml")), "lab-2");
    }

    @ParameterizedTest
    @CsvSource({
            "period=2, 2",
            "period=00090, 90",
            "period=0, 0",
            "period=000, 0",
            "period=0002147483648, 2147483648",
            "period=30;duration=60, 30",
            "' interval = 9 ;   period  =   0042   ; count = 3 ', 42",
            "'sample_period=13;periods=99; period = 5  ', 5"
    })
    void wholePeriodsComeFromTheNamedSettingAndLoseLeadingZeros(String appearance, String period)
            throws Exception {
        assertValueBoth(sensor(CONVERSATION, appearance), value(""), ABC + period + ".csv");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "duration=9", "sample_period=6;periods=8", "period=#", "rate=4; period = # ;other=8",
            "period=", "period=   ;other=7", "period=2.5", "period=-3", "period=12s", "period=4 2"
    })
    void missingOrInvalidPeriodDefaultsToOne(String appearance) throws Exception {
        assertValueBoth(sensor(CONVERSATION, appearance), value(""), ABC + "1.csv");
    }

    @ParameterizedTest
    @ValueSource(strings = {"sensor_stream    conversation", "SeNsOr_StReAm  CoNvErSaTiOn"})
    void typeMatchingIgnoresExtraBlanksAndCase(String type) throws Exception {
        assertValueBoth(sensor(type, "period=14"), value(""), ABC + "14.csv");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "period=77", "CV_other_PERIOD_4.csv", "x & y"})
    void presentElementGetsTheGeneratedUrlRegardlessOfStoredText(String text) throws Exception {
        assertValueBoth(sensor(CONVERSATION, "period=6"), value(text), ABC + "6.csv");
    }

    @Test
    void absentElementLeavesAnEmptyCellEvenWithAConfiguredPeriod() throws Exception {
        assertValueBoth(sensor(CONVERSATION, "period=6"), submission(1, "uuid:abc", ""), "");
    }

    @Test
    void queryEncodesTheFullIdAndTheFilenameIndependentlyInUtf8() throws Exception {
        var record = submission(3, "uuid:caf\u00e9 +/A&B=7%", "<value/>");
        assertValueBoth(sensor(CONVERSATION, "period=15"), record,
                BASE + "uuid%3Acaf%C3%A9+%2B%2FA%26B%3D7%25"
                        + "&file=CV_caf%C3%A9+%2B%2FA%26B%3D7%25_PERIOD_15.csv");
    }

    @Test
    void uuidInsideAnUnprefixedIdIsPartOfTheFilename() throws Exception {
        var record = submission(1, "site-uuid:123", "<value/>");
        assertValueBoth(sensor(CONVERSATION, null), record,
                BASE + "site-uuid%3A123&file=CV_site-uuid%3A123_PERIOD_1.csv");
    }

    @Test
    void eachFieldUsesItsOwnPeriodAndEachSubmissionItsOwnIdAndPresence() throws Exception {
        var exporter = streams();
        var records = List.of(
                submission(9, "uuid:first", "<intro/><outro/>"),
                submission(2, "second", "<outro>ignored</outro>"),
                submission(4, "uuid:third", "<intro/>"));
        String wide = exporter.wide(records);
        String main = exporter.longFiles(records).get("Streams.csv");
        assertAll(() -> assertMainStreams(wide, List.of("intro", "outro")),
                () -> assertMainStreams(main, List.of("intro", "SET-OF-visit", "outro")));
    }

    private static void assertMainStreams(String file, List<String> fields) {
        var rows = csv(file);
        var header = rows.get(0);
        assertEquals(fields, header.subList(1, header.indexOf("instanceID")));
        assertAll(
                () -> assertEquals(List.of("intro", LAB + "uuid%3Afirst&file=CV_first_PERIOD_12.csv",
                                "", LAB + "uuid%3Athird&file=CV_third_PERIOD_12.csv"),
                        rows.stream().map(row -> row.get(header.indexOf("intro"))).toList()),
                () -> assertEquals(List.of("outro", LAB + "uuid%3Afirst&file=CV_first_PERIOD_1.csv",
                                LAB + "second&file=CV_second_PERIOD_1.csv", ""),
                        rows.stream().map(row -> row.get(header.indexOf("outro"))).toList()));
    }

    @Test
    void repeatPresenceIsLocalButTheAttachmentAlwaysUsesTheSubmissionId() throws Exception {
        var exporter = streams();
        var records = List.of(
                submission(1, "uuid:A", "<visit><clip/></visit><visit/><visit><clip>raw</clip></visit>"),
                submission(2, "uuid:B", "<visit><clip/></visit>"));
        String a = LAB + "uuid%3AA&file=CV_A_PERIOD_7.csv";
        String b = LAB + "uuid%3AB&file=CV_B_PERIOD_7.csv";
        var wide = csv(exporter.wide(records));
        var visits = csv(exporter.longFiles(records).get("Streams-visit.csv"));
        assertAll(
                () -> assertEquals(List.of("clip_1", "clip_2", "clip_3"), wide.get(0).subList(2, 5)),
                () -> assertEquals(List.of(a, "", a), wide.get(1).subList(2, 5)),
                () -> assertEquals(List.of(b, "", ""), wide.get(2).subList(2, 5)),
                () -> assertEquals(List.of("clip", a, "", a, b),
                        visits.stream().map(row -> row.get(0)).toList()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "sensor_stream light_level", "sensor_stream movement",
            "sensor_stream   sound_level", "sensor_stream sound_pitch",
            "sensor_statistic conversation", "sensor_statistic   light_level", "sensor_statistic"
    })
    void otherSensorFieldsLoseOnlyTrailingSpacesAndKeepEmptyCells(String type) throws Exception {
        var exporter = sensor(type, type.startsWith("sensor_stream") ? "period=9" : null);
        String expected = "  003.50, \"caf\u00e9\" & file.csv";
        assertAll(() -> assertValueBoth(exporter, value(expected + "  "), expected),
                () -> assertValueBoth(exporter, value(""), ""),
                () -> assertValueBoth(exporter, submission(1, "uuid:abc", ""), ""));
    }

    @Test
    void repeatingTheExportProducesIdenticalSensorUrlsInBothLayouts() throws Exception {
        var exporter = streams();
        var records = List.of(submission(7, "uuid:stable", "<intro/><visit><clip/></visit><outro/>"));
        var wide = exporter.wide(records);
        var files = exporter.longFiles(records);
        assertAll(() -> assertEquals(wide, exporter.wide(records)),
                () -> assertEquals(files, exporter.longFiles(records)));
    }
}
