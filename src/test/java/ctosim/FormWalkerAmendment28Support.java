package ctosim;

import java.util.List;
import java.util.Map;

import static ctosim.FormWalkerAmendment19Support.*;
import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

final class FormWalkerAmendment28Support {
    private FormWalkerAmendment28Support() {}

    static final String BACK = "\"textAudits\":true,\"goBackRate\":1";
    static final String SWITCH_AT_END = "name = if(duration() = 0, 'a', 'b')";
    static final String COIN = "name = 'a' and random() < 0.5";
    private static final Map<String, String> LABELS = Map.of(
            "a", "Apple", "b", "Banana", "café", "Coffee", "d", "Date");

    static String minimum(int seconds) {
        return "xmlns:ct=\"urn:ctosim:xforms\" ct:minimum-seconds=\"" + seconds + "\"";
    }

    static LoadedForm pick(String filter, String attributes) throws Exception {
        return filtered("<pick/>", bind("pick", "string", attributes), one("pick", filter));
    }

    static List<AuditEvent> displays(Submission row, String path) {
        return TextAuditSupport.visits(row).stream().filter(v -> path.equals(v.field())).toList();
    }

    static void offered(Submission row, String path, String... codes) {
        var visits = displays(row, path);
        assertFalse(visits.isEmpty(), path);
        var expected = List.of(codes);
        var labels = expected.stream().map(LABELS::get).toList();
        for (var visit : visits) {
            assertEquals(expected, visit.choiceValues(), visit::toString);
            assertEquals(labels, visit.choiceLabels(), visit::toString);
        }
    }

    static void sameData(Submission plain, Submission audited) {
        TextAuditSupport.sameInterview(plain, audited);
        assertEquals(plain.emptyChoiceLists(), audited.emptyChoiceLists());
        assertEquals(plain.lostAnswers(), audited.lostAnswers());
    }
}
