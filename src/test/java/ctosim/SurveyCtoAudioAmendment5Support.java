package ctosim;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ctosim.SurveyCtoExporterTestSupport.*;

final class SurveyCtoAudioAmendment5Support {
    private SurveyCtoAudioAmendment5Support() {}

    record Audit(String name, String settings) {}

    static SurveyCtoExporter audits(Path dir, Audit... audits) throws Exception {
        var fields = new ArrayList<Map<String, Object>>();
        var instance = new StringBuilder("<questions><Visit/><Stop/></questions>");
        fields.add(Map.of("name", "questions", "type", "begin group", "xpath", "/data/questions", "row", 2));
        fields.add(Map.of("name", "Visit", "type", "text", "xpath", "/data/questions/Visit", "row", 3));
        fields.add(Map.of("name", "Stop", "type", "text", "xpath", "/data/questions/Stop", "row", 4));
        for (Audit audit : audits) {
            var field = new LinkedHashMap<String, Object>();
            field.put("name", audit.name());
            field.put("type", "audio audit");
            field.put("xpath", "/data/" + audit.name());
            field.put("row", fields.size() + 2);
            if (audit.settings() != null) {
                field.put("appearance", audit.settings());
            }
            fields.add(field);
            instance.append("<").append(audit.name()).append("/>");
        }
        String json = new ObjectMapper().writeValueAsString(Map.of(
                "form_id", "export_test", "title", "Audio", "fields", fields));
        var loaded = form(instance.toString(), """
                <bind nodeset="/data/questions/Visit" type="string"/>
                <bind nodeset="/data/questions/Stop" type="string"/>
                """, """
                <group ref="/data/questions"><label>Questions</label>
                  <input ref="/data/questions/Visit"><label>Visit</label></input>
                  <input ref="/data/questions/Stop"><label>Stop</label></input>
                </group>
                """, "");
        return new SurveyCtoExporter(catalogJson(dir, json), loaded, "example");
    }

    static Submission interview(int number, String id, String body, LocalDateTime start, Duration length) {
        String xml = "<data id=\"export_test\">" + body + "<meta><instanceID>" + xmlText(id)
                + "</instanceID></meta></data>";
        var end = start.plus(length);
        return Submission.of(number, xml, start, end, end.plusDays(1));
    }

    static Submission interview(String body, int seconds) {
        return interview(1, "uuid:abc", body, START, Duration.ofSeconds(seconds));
    }

    static List<String> audioFiles(SurveyCtoExporter exporter, List<Submission> batch) {
        return List.of(exporter.wide(batch), exporter.longFiles(batch).get("Audio.csv"));
    }
}
