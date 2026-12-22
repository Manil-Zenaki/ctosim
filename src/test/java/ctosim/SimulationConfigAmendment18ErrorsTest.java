package ctosim;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulationConfigTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulationConfigAmendment18ErrorsTest {
    private static void reject(String json, String path) {
        ConfigException error = assertThrows(ConfigException.class, () -> parse(json));
        assertDiagnostic(error, SOURCE, path);
        // A subscript on a scalar or empty array would point at a nonexistent member.
        assertFalse(error.getMessage().contains(path + "["), error::getMessage);
    }

    private static void rejectMember(String members, String path) {
        reject("{\"corrections\":[{\"field\":\"crop\"," + members + "}]}", "corrections[0]." + path);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0", "-0.0", "-1", "1.5", "1.00000000000000000001", "2147483646.9999999999999",
            "2147483648", "4294967297", "9223372036854775808", "1e30",
            "null", "true", "false", "\"2\"", "\"\"", "{}"
    })
    void scalarAndNestedPositionsMustBothBeExactPositiveInts(String invalid) {
        assertAll(
                () -> rejectMember("\"instance\":" + invalid, "instance"),
                () -> rejectMember("\"instance\":[1," + invalid + ",3]", "instance[1]"));
    }

    @Test
    void explicitEmptyPathIsInvalidEvenThoughOmissionProducesAnEmptyList() {
        rejectMember("\"instance\":[]", "instance");
    }

    @ParameterizedTest
    @ValueSource(strings = {"[0]", "[[]]", "[[1]]", "[[1,2],3]"})
    void theFirstPositionMustItselfBeAnInteger(String instance) {
        rejectMember("\"instance\":" + instance, "instance[0]");
    }

    @Test
    void positionAndCorrectionIndicesAreReportedSeparatelyEvenAtZeroRate() {
        reject("""
                {"corrections":[
                  {"field":"job","instance":2},
                  {"field":"crop","if":"${farm} = 1","instance":[3,1,0],"rate":0}
                ]}
                """, "corrections[1].instance[2]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "true", "false", "1", "{}", "[]", "[\"1 = 1\"]"})
    void conditionMustBeAJsonString(String invalid) {
        rejectMember("\"if\":" + invalid, "if");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", " \t\r\n ", "\u2003"})
    void conditionCannotBeBlank(String blank) {
        rejectMember("\"if\":" + quote(blank), "if");
    }

    @ParameterizedTest
    @ValueSource(strings = {"(", "1 +", "${missing} =", "${a} = 1 and (${b} > 2", "profile() = 'open"})
    void syntacticallyInvalidXPathIsRejectedAtIf(String expression) {
        rejectMember("\"if\":" + quote(expression), "if");
    }

    @Test
    void laterConditionIsParsedEvenWhenRateIsZeroAndInstanceIsValid() {
        reject("""
                {"corrections":[
                  {"field":"job","if":"${n} > 1"},
                  {"field":"crop","rate":0,"instance":1,"if":"${n} >"}
                ]}
                """, "corrections[1].if");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"instance\":2",
            "\"instance\":[1,2]",
            "\"if\":\"${job} = 2\"",
            "\"instance\":2,\"if\":\"${job} = 2\""
    })
    void changingTheTargetOrConditionDoesNotMakeARepeatedFieldLegal(String laterMembers) {
        reject("""
                {"corrections":[
                  {"field":"crop","instance":1,"if":"${job} = 1"},
                  {"field":"other"},
                  {"field":"crop",%s}
                ]}
                """.formatted(laterMembers), "corrections[2].field");
    }

    @Test
    void differentInstancesStillNameTheSameFieldTwice() {
        reject("""
                {"corrections":[
                  {"field":"crop","instance":1},
                  {"field":"crop","instance":2}
                ]}
                """, "corrections[1].field");
    }

    @Test
    void mutuallyExclusiveConditionsStillNameTheSameFieldTwice() {
        reject("""
                {"corrections":[
                  {"field":"crop","if":"${job} = 1"},
                  {"field":"crop","if":"${job} != 1"}
                ]}
                """, "corrections[1].field");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"instance\":1,\"instance\":[2]", "\"if\":\"1=1\",\"if\":\"1=2\""})
    void neitherNewKeyCanAppearTwiceWithinAnElement(String members) {
        String json = "{\"corrections\":[{\"field\":\"crop\"," + members + "}]}";
        ConfigException error = assertThrows(ConfigException.class, () -> parse(json));
        assertDiagnostic(error, SOURCE, null);
    }

    @Test
    void theJavaAccessorNameIsNotAnAliasForIf() {
        rejectMember("\"instance\":1,\"condition\":\"1 = 1\"", "condition");
    }

    @Test
    void aPluralInstanceKeyIsStillUnknown() {
        rejectMember("\"if\":\"1 = 1\",\"instances\":[2]", "instances");
    }

    @ParameterizedTest
    @ValueSource(strings = {"instance", "if"})
    void newCorrectionKeysAreNotTopLevelSettings(String key) {
        String value = key.equals("instance") ? "2" : "\"1 = 1\"";
        reject("{" + quote(key) + ":" + value + "}", key);
    }
}
