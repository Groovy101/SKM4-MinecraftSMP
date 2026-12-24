package dev.skm4.core.legendary;

import java.util.Locale;

/**
 * The legendary weapons. Damage is the total shown on the tooltip (a netherite sword is 8),
 * speed is attacks per second (a sword is 1.6), cooldown is the right-click ability in ticks.
 */
public enum Legend {
    TEMPEST_EDGE("tempest_edge", 13, 1.6F, 600, 0x7FD4FF),
    FROSTFANG("frostfang", 12, 1.6F, 500, 0xA9E8FF),
    SOULREAPER("soulreaper", 14, 1.2F, 400, 0x6FF2C4),
    EMBERBRAND("emberbrand", 15, 1.0F, 400, 0xFF8A3D),
    VOIDPIERCER("voidpiercer", 11, 2.0F, 240, 0xC77DFF);

    public final String key;
    public final int damage;
    public final float speed;
    public final int cooldownTicks;
    public final int color;

    Legend(String key, int damage, float speed, int cooldownTicks, int color) {
        this.key = key;
        this.damage = damage;
        this.speed = speed;
        this.cooldownTicks = cooldownTicks;
        this.color = color;
    }

    public static Legend byKey(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        if (k.startsWith("skm4core:")) k = k.substring("skm4core:".length());
        for (Legend l : values()) if (l.key.equals(k)) return l;
        return null;
    }
}
