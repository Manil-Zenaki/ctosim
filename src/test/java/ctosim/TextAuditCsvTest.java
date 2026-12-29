package ctosim;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.AuditEvent.Type.*;
import static ctosim.FormWalkerTestSupport.config;
import static ctosim.TextAuditSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class TextAuditCsvTest {
    @TempDir(factory = CliTestSupport.WorkspaceTempFactory.class) Path dir;
    private static final String DETAIL = "\"Device time\",\"Form time (ms)\",\"Field name\",\"Event\",\"Duration (ms)\"";
    private static final String SUMMARY = "\"Field name\",\"Total duration (seconds)\",\"First appeared (seconds into survey)\"";
    private static final String CHOICES = ",\"Choice values\",\"Choice labels\"";
    private static final String FRUIT = ",\"p]|[a\",\"Pêche, \"\"jaune\"\"]|[苹果\"";

    @ParameterizedTest @ValueSource(strings = {"UTC", "+05:45", "-03:30", "Europe/Paris"})
    void exactEventLogIncludesMillisecondsLocalOffsetAndOptionalEscapedColumns(String zone) throws Exception {
        var form = survey();
        for (var month : List.of("01","07")) {
            var cfg = config("\"textAudits\":true,\"goBackRate\":0,\"timeZone\":\"" + zone
                    + "\",\"start\":\"2026-" + month + "-07T08:00:00\",\"fieldworkDays\":1");
            var s = new FormWalker(form,cfg).walk(3);
            assertEquals(List.of("age","fruit"),fields(s));
            assertEquals(5,s.audit().size());
            String offset = switch (zone) {
                case "UTC" -> "+0000";
                case "+05:45" -> "+0545";
                case "-03:30" -> "-0330";
                default -> month.equals("01") ? "+0100" : "+0200";
            };
            for (boolean choices : List.of(true,false)) {
                var audit = audit(dir,cfg,choices ? "eventlog;choices" : "eventlog");
                assertEquals(detail(s,offset,choices),audit.csv(s));
            }
        }
    }

    private static String detail(Submission s, String offset, boolean choices) {
        var format = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS", Locale.ROOT);
        var expected = new StringBuilder(DETAIL).append(choices ? CHOICES : "").append('\n');
        for (var e : s.audit()) {
            String name = switch (e.type()) {
                case START -> "Start form";
                case VISIT -> "Visit field";
                case EXIT -> "Exit form";
                case REOPEN -> "Reopen form";
                case FINALIZE -> "Finalize form";
            };
            expected.append('"').append(format.format(e.at())).append(offset).append("\",\"")
                    .append(e.formTime()).append("\",\"").append(e.field()).append("\",\"")
                    .append(name).append("\",\"").append(e.type() == VISIT ? Long.toString(e.duration()) : "").append('"');
            if (choices) expected.append(e.field().equals("fruit") ? FRUIT : ",\"\",\"\"");
            expected.append('\n');
        }
        return expected.toString();
    }

    @Test void pauseIsLoggedWithBothDeviceTimesAndSummaryUsesOnlyFormTime() throws Exception {
        var cfg = FormWalkerAmendment12Support.pausedSettings("\"textAudits\":true,\"goBackRate\":0");
        var s = FormWalkerAmendment12Support.pause(FormWalkerAmendment12Support.timeline(5,"70"),cfg).submission();
        assertTrue(s.audit().stream().anyMatch(e -> e.type() == REOPEN));
        assertEquals(detail(s,"+0300",true),audit(dir,cfg,"choices;eventlog").csv(s));
        assertEquals(summary(s,false),audit(dir,cfg,"").csv(s));
    }

    @Test void summaryRoundsOncePerFieldInFirstVisitOrderAndLogsAllReturnVisitsInDetail() throws Exception {
        var cfg = enabled(1);
        var walker = new FormWalker(survey(),cfg);
        var plain = audit(dir,cfg,"");
        var choices = audit(dir,cfg,"choices");
        var log = audit(dir,cfg,"eventlog;choices");
        boolean returned = false;
        for (int i = 1; i <= 24; i++) {
            var s = walker.walk(i);
            returned |= visits(s).size() > 2;
            assertEquals(summary(s,false),plain.csv(s));
            assertEquals(summary(s,true),choices.csv(s));
            assertEquals(detail(s,"+0000",true),log.csv(s));
        }
        assertTrue(returned);
    }

    @Test void differentRepeatInstancesHaveSeparateSummaryLinesInFormOrder() throws Exception {
        var s = FormWalkerTestSupport.walk(FormWalkerTestSupport.repeat(true,false),
                "\"textAudits\":true,\"goBackRate\":1,\"missingRate\":0,\"fields\":{\"size\":{\"value\":\"2\"}}");
        assertEquals(List.of("size","row[1]/answer","row[2]/answer","after"),fields(s).stream().distinct().toList());
        assertEquals(summary(s,true),audit(dir,enabled(1),"choices").csv(s));
    }

    private static String seconds(long millis) {
        return BigDecimal.valueOf(millis,3).setScale(0,RoundingMode.HALF_UP).toPlainString();
    }

    private static String summary(Submission s, boolean choices) {
        var byField = visits(s).stream().collect(Collectors.groupingBy(AuditEvent::field,
                LinkedHashMap::new, Collectors.toList()));
        var expected = new StringBuilder(SUMMARY).append(choices ? CHOICES : "").append('\n');
        byField.forEach((field, events) -> {
            long total = events.stream().mapToLong(AuditEvent::duration).sum();
            expected.append('"').append(field).append("\",\"").append(seconds(total))
                    .append("\",\"").append(seconds(events.get(0).formTime())).append('"');
            if (choices) expected.append(field.equals("fruit") ? FRUIT : ",\"\",\"\"");
            expected.append('\n');
        });
        return expected.toString();
    }
}
