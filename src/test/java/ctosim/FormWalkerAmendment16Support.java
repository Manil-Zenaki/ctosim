package ctosim;

import java.time.LocalDateTime;
import java.util.Locale;

import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

final class FormWalkerAmendment16Support {
    private FormWalkerAmendment16Support() { }

    static Visit visit(int enumerator) {
        return new Visit(enumerator, LocalDateTime.of(2026, 3, 4, 10, 30), 9.1, 38.7, null);
    }

    static FormWalker assigned(LoadedForm form, int enumerators, String settings) throws Exception {
        return new FormWalker(form, config(String.format(Locale.ROOT, """
                "seed":79231, "enumeratorQuestion":"answer", "enumerators":%d,
                %s
                """, enumerators, settings)));
    }

    static void assertFallback(Submission row, String expected) throws Exception {
        assertEquals(expected, value(row, "answer"));
        assertEquals(expected.isEmpty() ? 0 : 1, row.answered());
        assertTrue(row.unsatisfiedConstraints().isEmpty());
        assertWarning(row, "submission " + row.number() + ":", "answer");
    }
}
