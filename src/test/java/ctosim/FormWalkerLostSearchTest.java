package ctosim;

import java.util.List;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class FormWalkerLostSearchTest extends FormWalkerAmendment3SearchSupport {
    @Test void csvChoiceOutsideTheFilteredItemsetIsNotALostAnswer() throws Exception {
        String list = """
                <instance id="options"><root>
                  <item><name>code</name><label>name</label><kind>csv</kind></item>
                  <item><name>9</name><label>Other</label><kind>static</kind></item>
                </root></instance>
                """;
        LoadedForm form = attached("<pick/>", bind("pick", "string", ""),
                selectFrom("select1", "pick", "kind = 'static'", "minimal search('search')"), list);
        Submission s = interview(form, "\"pick\":{\"value\":\"V03\"}");
        assertEquals("V03", value(s, "pick"));
        assertEquals(List.of(), s.warnings());
        assertEquals(List.of(), s.lostAnswers());
    }
}
