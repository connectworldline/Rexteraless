package app.exteraless.design;

/** Три официальные дизайн-системы. Хранится в теме как строка id. */
public enum DesignSystemId {
    MATERIAL3("material3"),
    LIQUID_GLASS("liquidglass"),
    NOTHING("nothing");

    public final String id;

    DesignSystemId(String id) {
        this.id = id;
    }

    public static DesignSystemId fromId(String id) {
        for (DesignSystemId v : values()) {
            if (v.id.equals(id)) {
                return v;
            }
        }
        return null;
    }
}
