package ctosim;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static ctosim.FormWalkerLostAnswerSupport.*;
import static ctosim.FormWalkerRepairSupport.*;
import static ctosim.FormWalkerTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** Spec 07, Amendment 18. Distinguish instances and revisits. */
class FormWalkerEmptyChoiceVisitTest {
    private static final String NONE = "zone = 'west'";

    private static LoadedForm twoRowsWithFollowingSelect(String filter) throws Exception {
        return survey("""
                <size>2</size><row jr:template=""><area/><zulu/><alpha/></row><after/>
                """,
                bind("size", "int", "") + calc("row/area", "concat('area',position(..))")
                        + bind("row/alpha", "string", "")
                        + bind("row/zulu", "string", "required=\"../area = 'area2'\"")
                        + bind("after", "string", ""),
                "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">"
                        + one("row/zulu", "zone =  current()/../area ") + many("row/alpha", NONE)
                        + "</repeat>" + one("after", filter));
    }

    @Test void repeatInstancesKeepLocalValuesAndTheFollowingQuestionSeesAllRows() throws Exception {
        Submission s = run(twoRowsWithFollowingSelect("selected(join(' ',  /data/row/area ), zone)"));
        assertEquals(List.of(), s.formErrors());
        List<EmptyChoiceList> records = s.emptyChoiceLists();
        assertEquals(List.of("zulu", "alpha", "zulu", "alpha", "after"),
                records.stream().map(EmptyChoiceList::field).toList());
        for (int i = 1; i <= 2; i++) {
            EmptyChoiceList local = records.get(2 * i - 2);
            assertEquals(i == 2, local.required());
            assertEquals(Map.of("area", "area" + i), local.references());
            for (EmptyChoiceList record : records.subList(2 * i - 2, 2 * i)) {
                assertEquals(17, record.submission());
                assertTrue(record.path().matches("(?:.*/)?row\\[" + i + "\\]/"
                        + record.field() + "(?:\\[1\\])?"), record::path);
            }
        }
        assertEquals(Map.of("area", "area1 area2"), records.get(4).references());
    }

    @Test void comparingAZoneDirectlyWithTwoAreasReportsAFormErrorAndNoEmptyListForAfter() throws Exception {
        Submission s = run(twoRowsWithFollowingSelect("zone =  /data/row/area "));
        assertEquals(List.of("after"), s.formErrors().stream().map(FormError::field).toList());
        assertEquals(List.of("zulu", "alpha", "zulu", "alpha"),
                s.emptyChoiceLists().stream().map(EmptyChoiceList::field).toList());
    }

    @Test void nestedPathsDistinguishTheSameChildIndexInDifferentParents() throws Exception {
        LoadedForm form = survey("""
                <size>2</size><row jr:template=""><child jr:template=""><pick/></child></row>
                """, bind("size", "int", "") + bind("row/child/pick", "string", ""),
                "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">"
                        + "<repeat nodeset=\"/data/row/child\" jr:count=\"/data/size\">"
                        + one("row/child/pick", NONE) + "</repeat></repeat>");
        List<EmptyChoiceList> records = run(form).emptyChoiceLists();
        assertEquals(4, records.size());
        for (int i = 0; i < records.size(); i++) {
            EmptyChoiceList record = records.get(i);
            assertTrue(record.path().matches("(?:.*/)?row\\[" + (1 + i / 2)
                    + "\\]/child\\[" + (1 + i % 2) + "\\]/pick(?:\\[1\\])?"), record::path);
        }
    }

    @Test void zeroCountDoesNotReportTheRepeatTemplate() throws Exception {
        LoadedForm form = survey("<size>0</size><row jr:template=\"\"><pick/></row>",
                bind("size", "int", "") + bind("row/pick", "string", ""),
                "<repeat nodeset=\"/data/row\" jr:count=\"/data/size\">"
                        + one("row/pick", NONE) + "</repeat>");
        assertEquals(List.of(), run(form).emptyChoiceLists());
    }

    @Test void repairRevisitDoesNotDuplicateAndNewlyReachedQuestionsFollowEarlierEncounters() throws Exception {
        LoadedForm form = survey("<flag>1</flag><revealed/><seen/><stop/>",
                bind("flag", "string", "") + bind("revealed", "string", "relevant=\"/data/flag = '2'\"")
                        + bind("seen", "string", "") + gate("stop", "/data/flag = '1'"),
                choice("flag", "1", "2") + one("revealed", NONE) + many("seen", NONE) + check("stop"));
        Submission s = run(form, rules(rule("stop", "flag")));
        assertEquals("2", value(s, "flag"));
        assertEquals(List.of("seen", "revealed"),
                s.emptyChoiceLists().stream().map(EmptyChoiceList::field).toList());
    }
}
