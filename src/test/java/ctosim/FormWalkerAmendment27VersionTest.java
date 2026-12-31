package ctosim;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerAmendment27VersionTest {
    private static final String CURRENT = "2601051230";
    private static final String UPDATE = """
            "formUpdate":{"date":"2026-01-06","previousVersion":"0007-révision"}
            """;
    private static final String BASE = """
            "seed":7351,"start":"2026-01-05T08:00","fieldworkDays":1,"timeZone":"+03:00"
            """;

    private static LoadedForm versioned(String version) throws Exception {
        String attribute = version == null ? "" : "version=\"" + version + "\"";
        return loadXml(resource("interview-version.xml")
                .replace("version=\"" + CURRENT + "\"", attribute));
    }

    private static Visit at(String localTime) {
        return new Visit(1, LocalDateTime.parse(localTime), 0, 0, null);
    }

    private static void assertVersion(Submission submission, String expected) throws Exception {
        String context = "submission " + submission.number() + " at " + submission.start();
        assertAll(context,
                () -> assertEquals(expected, value(submission, "reported"), "version()"),
                () -> assertEquals("[" + expected + "]", value(submission, "during"), "calculate_here"),
                () -> assertEquals("form=" + expected + "[" + expected + "]",
                        value(submission, "summary"), "dependent calculation"));
    }

    private static void assertUpdatedVersion(Submission submission, String expected) throws Exception {
        // Spec 08, Amendment 3 reads formdef_version from the updated instance root.
        assertEquals(expected, xml(submission).getDocumentElement().getAttribute("version"));
        assertVersion(submission, expected);
    }

    @Test
    void versionIsTheExactFormTextEvenWhenItIsNotANumber() throws Exception {
        String text = "00042.10-Été 東京";
        assertVersion(new FormWalker(versioned(text), completeConfig()).walk(1), text);
    }

    @Test
    void aDigitsOnlyVersionRetainsItsLeadingZeroes() throws Exception {
        assertVersion(new FormWalker(versioned("000001"), completeConfig()).walk(1), "000001");
    }

    @Test
    void noVersionGivesAnEmptyStringEvenInsideAnExpression() throws Exception {
        assertVersion(new FormWalker(versioned(null), completeConfig()).walk(1), "");
    }

    @Test
    void anOrdinaryWalkBeforeDeploymentUsesTheExplicitPreviousText() throws Exception {
        var walker = new FormWalker(versioned(CURRENT), config(BASE + "," + UPDATE));
        assertUpdatedVersion(walker.walk(1), "0007-révision");
    }

    @Test
    void theLocalStartDeterminesTheVersionEvenAcrossMidnightAndOutOfOrder() throws Exception {
        var walker = new FormWalker(versioned(CURRENT), config(BASE + "," + UPDATE));
        Visit midnight = at("2026-01-06T00:00:00");
        Submission onDate = walker.walk(1, midnight);
        assertUpdatedVersion(onDate, CURRENT);
        // The required question takes at least five seconds, so this interview ends after deployment.
        assertUpdatedVersion(walker.walk(1, at("2026-01-05T23:59:59")), "0007-révision");
        assertUpdatedVersion(walker.walk(2, at("2026-01-07T09:00")), CURRENT);
        assertSameSubmission(onDate, walker.walk(1, midnight));
    }

    @Test
    void anInferredPreviousVersionIsExactBeyondLongPrecision() throws Exception {
        var walker = new FormWalker(versioned("1" + "0".repeat(24)),
                config(BASE + ",\"formUpdate\":{\"date\":\"2026-01-06\"}"));
        assertUpdatedVersion(walker.walk(1), "9".repeat(24));
    }

    @Test
    void anInferredVersionOfZeroIsNotBlank() throws Exception {
        var walker = new FormWalker(versioned("1"),
                config(BASE + ",\"formUpdate\":{\"date\":\"2026-01-06\"}"));
        assertUpdatedVersion(walker.walk(1), "0");
    }

    @Test
    void anUpdateWithoutAnInferablePreviousVersionKeepsTheFormText() throws Exception {
        var walker = new FormWalker(versioned("pilot-B"),
                config(BASE + ",\"formUpdate\":{\"date\":\"2026-01-06\"}"));
        assertVersion(walker.walk(1), "pilot-B");
    }

    @Test
    void anExplicitPreviousVersionCannotGiveAnUnversionedFormAVersion() throws Exception {
        var walker = new FormWalker(versioned(null), config(BASE + "," + UPDATE));
        assertVersion(walker.walk(1), "");
    }

    @Test
    void fieldworkWithoutFaultsSwitchesCalculationsOnTheDeploymentDay() throws Exception {
        var plan = new Fieldwork(versioned(CURRENT), config(BASE + "," + UPDATE + """
                ,"submissions":3,"enumerators":1,"interviewsPerDay":1
                """));
        var rows = plan.walkAll();
        assertUpdatedVersion(rows.get(0), "0007-révision");
        assertUpdatedVersion(rows.get(1), CURRENT);
        assertUpdatedVersion(rows.get(2), CURRENT);
    }

    @Test
    void anOutdatedTabletReportsItsOwnVersionAlongsideAnUpdatedTablet() throws Exception {
        var plan = new Fieldwork(versioned(CURRENT), config(BASE + "," + UPDATE + """
                ,"submissions":4,"enumerators":2,"interviewsPerDay":1,
                "problems":{"faults":["outdatedVersion"],"resent":0,"reinterview":0,
                  "shortDuration":0,"longDuration":0,"offHours":0,"overlap":0,
                  "travel":0,"leftOpen":0,"outliers":0}
                """));
        var rows = plan.walkAll();
        // One of the two enumerators stays on the old version on day two (spec 14).
        var faults = plan.problems().stream().filter(p -> p.problem().equals("outdatedVersion")).toList();
        assertEquals(1, faults.size());
        for (Submission row : rows) {
            boolean old = row.number() <= 2 || row.number() == faults.get(0).submission();
            assertUpdatedVersion(row, old ? "0007-révision" : CURRENT);
        }
    }
}
