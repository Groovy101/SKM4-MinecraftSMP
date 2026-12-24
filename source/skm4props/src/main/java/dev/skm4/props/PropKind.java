package dev.skm4.props;

public enum PropKind {
    BARREL("barrel", 16F, 16F),
    CHEST("chest", 14F, 10F);

    public final String key;
    /** Height of the closed block, in pixels. */
    public final float height;
    /** Height of the opening the head comes out of, in pixels. */
    public final float rim;

    PropKind(String key, float height, float rim) {
        this.key = key;
        this.height = height;
        this.rim = rim;
    }

    /** 0 is "no disguise" on the wire. */
    public static PropKind byId(int id) {
        return id >= 1 && id <= values().length ? values()[id - 1] : null;
    }

    public static int id(PropKind kind) {
        return kind == null ? 0 : kind.ordinal() + 1;
    }
}
