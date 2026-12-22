package ctosim;

import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.bind;
import static ctosim.FormWalkerTestSupport.input;
import static ctosim.FormWalkerTestSupport.value;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerRepairCascadeTest extends FieldworkAmendment3Support {
    @Test void idCascadeUpperQuestionIsProtectedEvenWhenItWouldUnblock() throws Exception {
        LoadedForm f = attached("<village/><answer/><other>1</other><stop/>",
                bind("village", "string", "") + bind("answer", "string", "") + bind("other", "int", "")
                + gate("stop", "/data/village = 'A' and /data/other != 3"),
                select("village", "search('a3-villages')", "code") + control(HOUSEHOLDS, "code")
                        + input("other") + check("stop"));
        String config = """
                "submissions":1,"enumerators":1,"id":"answer","fields":{"village":{"weights":{"A":1}}}
                """;
        for (String repairs : new String[]{rules(ANY), rules(rule("stop", "village", "other"))}) {
            Submission s = new Fieldwork(f, FormWalkerRepairSupport.settings(config, repairs)).walkAll().get(0);
            assertEquals("A", value(s, "village"));
            assertFalse(value(s, "answer").isBlank());
            change(s, "stop", "other", "1", "3");
        }
    }
}
