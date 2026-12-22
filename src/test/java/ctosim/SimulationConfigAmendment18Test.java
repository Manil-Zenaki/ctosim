package ctosim;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulationConfigTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulationConfigAmendment18Test {
    private static Path fixture(String name) throws URISyntaxException {
        return Path.of(SimulationConfigAmendment18Test.class
                .getResource("/ctosim/simulation-config/" + name).toURI());
    }

    private static Correction parseOne(String members) throws ConfigException {
        String json = "{\"corrections\":[{\"field\":\"crop\"," + members + "}]}";
        List<Correction> corrections = parse(json).corrections();
        assertEquals(1, corrections.size());
        return corrections.get(0);
    }

    @Test
    void loadKeepsOrderAndAppliesDefaultsIndependentlyAcrossMixedCorrections() throws Exception {
        SimulationConfig config = SimulationConfig.load(fixture("corrections-18.json"));

        assertEquals(List.of(
                new Correction("job_code", "1", 1, List.of(2), null),
                new Correction("n_jobs", "2", 1, List.of(), "${main_job} = '3'"),
                new Correction("crop", null, 0.05, List.of(1, 3), null),
                new Correction("Crop", "  été  ", 0, List.of(4, 1, 4),
                        "  ${town} = 'Blida' and ${crop} = 'blé'  "),
                new Correction("other", null, 0.05, List.of(), null)
        ), config.corrections());
    }

    @Test
    void loadReportsTheFileAndTheFailingCondition() throws Exception {
        Path file = fixture("corrections-18-invalid.json");
        ConfigException error = assertThrows(ConfigException.class, () -> SimulationConfig.load(file));
        assertDiagnostic(error, file.toString(), "corrections[1].if");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2", "2.00", "20e-1", "[2]", "[0.2E+1]"})
    void scalarAndSinglePositionArrayGiveTheSameOneBasedPath(String instance) throws ConfigException {
        Correction correction = parseOne("\"instance\":" + instance);
        assertEquals(List.of(2), correction.instance());
        assertNull(correction.condition());
    }

    @Test
    void differentFieldsCanShareTheFirstInstanceAndTheSameCondition() throws ConfigException {
        SimulationConfig config = parse("""
                {"corrections":[
                  {"field":"crop","instance":1,"if":"${land} > 0"},
                  {"field":"yield","instance":[1],"if":"${land} > 0"}
                ]}
                """);
        assertEquals(List.of(
                new Correction("crop", null, 0.05, List.of(1), "${land} > 0"),
                new Correction("yield", null, 0.05, List.of(1), "${land} > 0")
        ), config.corrections());
    }

    @Test
    void scalarPositionMayReachTheIntegerLimit() throws ConfigException {
        assertEquals(List.of(Integer.MAX_VALUE), parseOne("\"instance\":2147483647").instance());
    }

    @Test
    void nestedPositionsKeepOuterToInnerOrderAndAllowRepeatedPositions() throws ConfigException {
        Correction correction = parseOne("\"instance\":[3,1.0,21474836470e-1,3,1000001]");
        assertEquals(List.of(3, 1, Integer.MAX_VALUE, 3, 1_000_001), correction.instance());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "1 = 1",
            "profile() = 'rural'",
            "\t (${unknown} = 'café' or ${unknown} = '茶')\n and ${another} >= 2  ",
            "count(/data/jobs/job) > 1"
    })
    void parseChecksXPathSyntaxWithoutResolvingNamesOrRewritingText(String expression)
            throws ConfigException {
        Correction correction = parseOne("\"if\":" + quote(expression));
        assertEquals(expression, correction.condition());
        assertEquals(List.of(), correction.instance());
    }

    @Test
    void correctionConditionAndFieldRuleCanCoexistForTheSameQuestion() throws ConfigException {
        SimulationConfig config = parse("""
                {
                  "fields": {"crop": {"when": [{"if": "${land} > 0", "value": "rice"}]}},
                  "corrections": [{"field": "crop", "instance": [2, 1], "if": "${land} > 3"}]
                }
                """);
        assertEquals("${land} > 0", field(config, "crop").rules().get(0).condition());
        assertEquals("${land} > 3", config.corrections().get(0).condition());
        assertEquals(List.of(2, 1), config.corrections().get(0).instance());
    }

    @Test
    void bothCopyOperationsKeepTheNewComponentsAndTheirImmutability() throws ConfigException {
        SimulationConfig original = parse("""
                {"corrections":[{"field":"crop","if":" ${x} = 2 ","instance":[3,1]}]}
                """);
        List<Correction> expected = List.of(
                new Correction("crop", null, 0.05, List.of(3, 1), " ${x} = 2 "));

        for (SimulationConfig config : List.of(original.withSeed(29), original.withSubmissions(17),
                original.withSubmissions(17).withSeed(29), original)) {
            List<Correction> corrections = config.corrections();
            assertEquals(expected, corrections);
            assertThrows(UnsupportedOperationException.class, () -> corrections.remove(0));
            List<Integer> positions = corrections.get(0).instance();
            assertThrows(UnsupportedOperationException.class, () -> positions.set(0, 8));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"if\":\"1 = 1\"", "\"instance\":1", "\"instance\":[1]", "\"instance\":[2,1]"})
    void parsedPositionListsRejectMutationEvenWhenAbsent(String members) throws ConfigException {
        List<Integer> positions = parseOne(members).instance();
        assertThrows(UnsupportedOperationException.class, () -> positions.add(8));
        if (!positions.isEmpty()) {
            assertThrows(UnsupportedOperationException.class, () -> positions.set(0, 8));
            assertThrows(UnsupportedOperationException.class, () -> positions.remove(0));
        }
    }
}
