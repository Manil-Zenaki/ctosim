package ctosim;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static ctosim.SimulationConfigTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class TextAuditConfigTest {
    @TempDir(factory = CliTestSupport.WorkspaceTempFactory.class) Path dir;

    @Test void settingsAreIndependentAndDefaultToOffAndFivePercent() throws Exception {
        for (var cfg : List.of(SimulationConfig.defaults(), parse("{}"))) {
            assertFalse(cfg.textAudits());
            assertEquals(.05, cfg.goBackRate());
        }
        assertEquals(.05, parse("{\"textAudits\":true}").goBackRate());
        assertFalse(parse("{\"goBackRate\":1}").textAudits());
    }

    @ParameterizedTest @ValueSource(strings = {"0", "0.000001", "2.5e-1", "0.999999", "1"})
    void loadAcceptsTheClosedUnitInterval(String rate) throws Exception {
        var path = Files.writeString(dir.resolve("audit.json"), "{\"textAudits\":true,\"goBackRate\":" + rate + "}");
        var cfg = SimulationConfig.load(path);
        assertTrue(cfg.textAudits());
        assertEquals(Double.parseDouble(rate), cfg.goBackRate());
    }

    @Test void copiesRetainOtherSettingsAndLeaveTheOriginalAlone() throws Exception {
        var cfg = parse("""
                {"textAudits":false,"goBackRate":0.375,"exportNotes":true,"timeZone":"+04:00",
                 "seed":-714,"submissions":88,"fields":{"age":{"value":"16"}},"problems":{"resent":0.1}}
                """);
        var on = cfg.withTextAudits(true);
        var off = on.withTextAudits(false);
        assertFalse(cfg.textAudits());
        assertTrue(on.textAudits());
        assertFalse(off.textAudits());
        for (var copy : List.of(on, off)) {
            assertSameSettings(cfg, copy);
            assertEquals(cfg.timeZone(), copy.timeZone());
            assertEquals(cfg.problems(), copy.problems());
            assertTrue(copy.exportNotes());
            assertEquals(.375, copy.goBackRate());
        }
        for (var copy : List.of(on.withSeed(3), on.withSubmissions(1), on.withExportNotes(false),
                on.withProblems(null), on.withTextAudits(true))) {
            assertNotSame(on, copy);
            assertTrue(copy.textAudits());
            assertEquals(.375, copy.goBackRate());
        }
    }

    @ParameterizedTest @ValueSource(strings = {
        "textAudits:null", "textAudits:1", "textAudits:\"false\"", "textAudits:[]", "textAudits:{}",
        "goBackRate:null", "goBackRate:true", "goBackRate:\"0.5\"", "goBackRate:[]", "goBackRate:{}",
        "goBackRate:-0.000001", "goBackRate:1.000001", "goBackRate:1e100", "textAudit:true", "gobackRate:0"
    })
    void invalidSettingsNameTheirSourceAndKeyEvenWhenDisabled(String example) throws Exception {
        var parts = example.split(":", 2);
        var json = "{\"" + parts[0] + "\":" + parts[1] + "}";
        assertDiagnostic(assertThrows(ConfigException.class, () -> parse(json)), SOURCE, parts[0]);
        var path = Files.writeString(dir.resolve("bad.json"), json);
        assertDiagnostic(assertThrows(ConfigException.class, () -> SimulationConfig.load(path)), path.toString(), parts[0]);
    }

    @ParameterizedTest @ValueSource(strings = {"\"goBackRate\":1", "\"textAudits\":false"})
    void duplicateAndMisplacedKeysAreRejected(String member) {
        assertThrows(ConfigException.class, () -> parse("{" + member + "," + member + "}"));
        assertThrows(ConfigException.class, () -> parse("{\"fields\":{\"age\":{" + member + "}}}"));
    }
}
