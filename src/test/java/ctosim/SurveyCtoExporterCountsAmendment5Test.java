package ctosim;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SurveyCtoExporterTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCtoExporterCountsAmendment5Test {
    @TempDir Path dir;

    private static final String MEMBERS = """
            <main>
              <member><member_name>A</member_name><info>
                <job><job_title>Farmer</job_title></job><job><job_title>Driver</job_title></job>
              </info></member>
              <member><member_name>B</member_name><info/></member>
              <member><member_name>C</member_name></member>
            </main>
            """;

    @Test
    void loweringToZeroKeepsWideBlocksIncludingNestedInstancesAndDistinguishesMissingGroups() throws Exception {
        var batch = List.of(submission(1, "a", "<limit>0</limit>" + MEMBERS),
                            submission(2, "b", "<limit>5</limit><main/>"));
        String wide = repeats(dir).wide(batch);
        var a = row(wide, 1);
        assertEquals("0", a.get("member_count"));
        assertEquals("C", a.get("member_name_3"));
        assertEquals("0", a.get("job_count_1"));
        assertEquals("Driver", a.get("job_title_1_2"));
        assertEquals("0", a.get("job_count_2"));
        assertEquals("", a.get("job_count_3"));
        var b = row(wide, 2);
        assertEquals("5", b.get("member_count"));
        assertEquals("", b.get("job_count_1"));
        assertEquals("", b.get("member_name_3"));
        assertFalse(b.containsKey("member_name_4"));
        assertFalse(b.containsKey("job_title_1_3"));
    }

    @Test
    void loweringCountsKeepsEveryLongRowKeyAndSetLinkEvenForExtraParents() throws Exception {
        var batch = List.of(submission(1, "a", "<limit>1</limit>" + MEMBERS),
                submission(2, "b", "<limit>0</limit><main><member><member_name>D</member_name>"
                        + "<info><job><job_title>Cook</job_title></job></info></member></main>"));
        var files = repeats(dir).longFiles(batch);
        String main = files.get("Repeats.csv");
        assertEquals("1", row(main, 1).get("member_count"));
        assertEquals("a/main-member", row(main, 1).get("SET-OF-member"));
        assertEquals("0", row(main, 2).get("member_count"));
        assertEquals("b/main-member", row(main, 2).get("SET-OF-member"));

        String members = files.get("Repeats-main-member.csv");
        assertEquals(5, csv(members).size());
        var extra = row(members, 3);
        assertEquals("C", extra.get("member_name"));
        assertEquals("a/main-member[3]", extra.get("KEY"));
        assertEquals("a/main-member", extra.get("SET-OF-member"));
        assertEquals("a", extra.get("PARENT_KEY"));
        assertEquals("1", row(members, 1).get("job_count"));
        assertEquals("a/main-member[1]/info-job", row(members, 1).get("SET-OF-job"));
        assertEquals("1", row(members, 2).get("job_count"));
        assertEquals("", row(members, 2).get("SET-OF-job"));
        assertEquals("", extra.get("job_count"));
        assertEquals("0", row(members, 4).get("job_count"));
        assertEquals("b/main-member[1]/info-job", row(members, 4).get("SET-OF-job"));

        String jobs = files.get("Repeats-info-job.csv");
        assertEquals(4, csv(jobs).size());
        var second = row(jobs, 2);
        assertEquals("Driver", second.get("job_title"));
        assertEquals("a/main-member[1]", second.get("PARENT_KEY"));
        assertEquals("a/main-member[1]/info-job[2]", second.get("KEY"));
        assertEquals("a/main-member[1]/info-job", second.get("SET-OF-job"));
        assertEquals("Cook", row(jobs, 3).get("job_title"));
        assertEquals("b/main-member[1]/info-job[1]", row(jobs, 3).get("KEY"));
    }

    @Test
    void positiveCountsWithoutInstancesCreateNeitherBlocksNorLinksAndRequireTheContainer() throws Exception {
        var exporter = repeats(dir);
        var batch = List.of(submission(1, "a", "<limit>0004</limit><main/>"),
                submission(2, "b", "<limit>4</limit>"),
                submission(3, "c", "<main/>"));
        var files = exporter.longFiles(batch);
        String wide = exporter.wide(batch);
        for (String content : List.of(wide, files.get("Repeats.csv"))) {
            assertEquals("4", row(content, 1).get("member_count"));
            assertEquals("", row(content, 2).get("member_count"));
            assertEquals("0", row(content, 3).get("member_count"));
            assertFalse(row(content, 1).containsKey("member_name_1"));
        }
        assertEquals("", row(files.get("Repeats.csv"), 1).get("SET-OF-member"));
        assertEquals(1, csv(files.get("Repeats-main-member.csv")).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "<limit/>", "<limit>oops</limit>", "<limit>-1</limit>",
            "<limit>1.5</limit>", "<limit>NaN</limit>", "<limit>7people</limit>"})
    void unusableOrMissingReferenceFallsBackToInstanceCountInEachPresentContainer(String limit) throws Exception {
        var batch = List.of(submission(1, "a", limit + MEMBERS));
        var exporter = repeats(dir);
        var wide = row(exporter.wide(batch), 1);
        var files = exporter.longFiles(batch);
        assertEquals("3", wide.get("member_count"));
        assertEquals("3", row(files.get("Repeats.csv"), 1).get("member_count"));
        int member = 0;
        for (String expected : List.of("2", "0", "")) {
            member++;
            assertEquals(expected, wide.get("job_count_" + member));
            assertEquals(expected, row(files.get("Repeats-main-member.csv"), member).get("job_count"));
        }
    }

    private SurveyCtoExporter scoped() throws Exception {
        return new SurveyCtoExporter(catalog(dir, "Counts", "v5",
                field("house", "begin repeat", "house", 2),
                field("details", "begin group", "house/details", 3),
                field("slots", "integer", "house/details/slots", 4),
                field("section", "begin group", "house/section", 5),
                field("person", "begin repeat", "house/section/person", 6),
                field("name", "text", "house/section/person/name", 7),
                field("target", "integer", "house/section/person/target", 8),
                field("task", "begin repeat", "house/section/person/task", 9),
                field("work", "text", "house/section/person/task/work", 10),
                field("animal", "begin repeat", "house/animal", 11),
                field("species", "text", "house/animal/species", 12)),
                load(resource("count-scope-a5.xml")), "example");
    }

    @Test
    void aCountInAnAncestorRepeatResolvesInThatHouseAcrossGroupsAndInterveningRepeats() throws Exception {
        var batch = List.of(submission(1, "x", """
                <house><details><slots>0</slots></details><section>
                  <person><name>Ann</name><task><work>Sow</work></task></person>
                  <person><name>Bo</name></person>
                </section></house>
                <house><details><slots>3</slots></details><section><person><name>Cal</name></person></section></house>
                <house><section><person><name>Dee</name></person></section></house>
                <house><details><slots>2</slots></details></house>
                """));
        var exporter = scoped();
        var wide = row(exporter.wide(batch), 1);
        var files = exporter.longFiles(batch);
        String houses = files.get("Counts-house.csv");
        String people = files.get("Counts-section-person.csv");
        int i = 0;
        for (String expected : List.of("0", "3", "1", "")) {
            i++;
            assertEquals(expected, wide.get("person_count_" + i));
            assertEquals(expected, row(houses, i).get("person_count"));
        }
        assertEquals("0", wide.get("task_count_1_1"));
        assertEquals("0", wide.get("task_count_1_2"));
        assertEquals("3", wide.get("task_count_2_1"));
        assertEquals("", wide.get("task_count_2_2"));
        assertEquals("0", wide.get("task_count_3_1"));
        assertEquals("Sow", wide.get("work_1_1_1"));
        assertFalse(wide.containsKey("work_1_1_2"));
        assertFalse(wide.containsKey("name_2_3"));
        assertEquals("0", row(people, 1).get("task_count"));
        assertEquals("0", row(people, 2).get("task_count"));
        assertEquals("3", row(people, 3).get("task_count"));
        assertEquals("0", row(people, 4).get("task_count"));
    }

    @Test
    void aReferenceInsideASiblingRepeatIsOutOfScopeEvenWithJustOneMatchingElement() throws Exception {
        var batch = List.of(submission(1, "x", """
                <house><section><person><target>9</target></person></section>
                  <animal><species>goat</species></animal><animal/>
                </house>
                <house><section><person><target>5</target></person><person><target>6</target></person></section></house>
                """));
        var exporter = scoped();
        var wide = row(exporter.wide(batch), 1);
        String houses = exporter.longFiles(batch).get("Counts-house.csv");
        assertEquals("2", wide.get("animal_count_1"));
        assertEquals("0", wide.get("animal_count_2"));
        assertEquals("2", row(houses, 1).get("animal_count"));
        assertEquals("0", row(houses, 2).get("animal_count"));
    }
}
