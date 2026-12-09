package dev.knocker.obsessed.logic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

/**
 * Per-player Knocker data (bond, flags, cooldowns), stored in the player's persisted NBT
 * so it survives death and relogging.
 */
public final class BondManager {
    private static final String ROOT = "ObsessedKnocker";
    public static final int MAX_BOND = 500;

    public static final String[] TIER_NAMES = {"Stranger", "Watched", "Familiar", "Obsessed"};
    public static final String[] TIER_LABELS = {
            "Stranger. It doesn't know you yet.",
            "Watched. It's noticed you.",
            "Familiar. It feels something for you.",
            "Obsessed. It will never let you go."
    };
    private static final String[] COLORS = {"\u00a77", "\u00a76", "\u00a7d", "\u00a74"};

    private BondManager() {}

    public static CompoundTag data(Player player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(ROOT, Tag.TAG_COMPOUND)) {
            persisted.put(ROOT, new CompoundTag());
        }
        return persisted.getCompound(ROOT);
    }

    public static int getBond(Player p) {
        return data(p).getInt("bond");
    }

    public static void setBond(Player p, int value) {
        data(p).putInt("bond", Math.max(0, Math.min(MAX_BOND, value)));
    }

    public static void addBond(Player p, int amount) {
        setBond(p, getBond(p) + amount);
    }

    public static int getAffection(Player p) {
        return data(p).getInt("affection");
    }

    public static void setAffection(Player p, int value) {
        data(p).putInt("affection", Math.max(0, Math.min(100, value)));
    }

    public static int tierOf(int bond) {
        if (bond >= 400) return 3;
        if (bond >= 250) return 2;
        if (bond >= 100) return 1;
        return 0;
    }

    public static int getTier(Player p) {
        return tierOf(getBond(p));
    }

    public static String color(int tier) {
        return COLORS[Math.max(0, Math.min(3, tier))];
    }

    public static boolean hasFlag(Player p, String key) {
        return data(p).getBoolean("f_" + key);
    }

    public static void setFlag(Player p, String key, boolean value) {
        if (value) data(p).putBoolean("f_" + key, true);
        else data(p).remove("f_" + key);
    }

    public static boolean isPacifist(Player p) {
        return hasFlag(p, "pacifist");
    }

    public static long getLong(Player p, String key, long def) {
        CompoundTag d = data(p);
        return d.contains("l_" + key) ? d.getLong("l_" + key) : def;
    }

    public static void setLong(Player p, String key, long value) {
        data(p).putLong("l_" + key, value);
    }

    /** Copies Knocker data between two player instances (death / dimension change). */
    public static void copy(Player from, Player to) {
        CompoundTag src = data(from);
        CompoundTag persisted = to.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!to.getPersistentData().contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            persisted = new CompoundTag();
            to.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        }
        persisted.put(ROOT, src.copy());
    }
}
