package ctosim;

import java.util.List;

/** What device-info() gives on a phone. See specs/06-simulated-sessions.md, Amendment 9. */
final class DeviceInfo {

    /** Brand, model and version of Android. */
    private static final List<String> DEVICES = List.of(
            "samsung|SM-T225|14", "samsung|SM-A155F|15", "samsung|SM-X115|15", "TECNO|TECNO KJ5|13",
            "Xiaomi|23053RN02A|14", "google|Pixel 7|17");
    private static final String COLLECT = "|SurveyCTO Collect 2.86.0 (55cec09)";

    private DeviceInfo() {
    }

    /** The text for a device; {@code deviceId} is null when it is not known. */
    static String of(String deviceId) {
        return DEVICES.get(deviceId == null ? 0 : Math.floorMod(deviceId.hashCode(), DEVICES.size())) + COLLECT;
    }
}
