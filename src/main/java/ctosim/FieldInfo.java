package ctosim;

/**
 * One field of a {@link FieldCatalog}. {@code appearance} is that of an audit or a sensor stream, "" for the others.
 * See specs/08-surveycto-exporter.md and specs/16-text-audits.md.
 */
public record FieldInfo(String name, String type, String xpath, int row, String appearance) {

    public FieldInfo(String name, String type, String xpath, int row) {
        this(name, type, xpath, row, "");
    }
}
