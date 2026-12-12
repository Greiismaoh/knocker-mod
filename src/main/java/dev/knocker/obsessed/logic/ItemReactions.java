package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;

/**
 * Que opina el Knocker de lo que llevas en la mano y de lo que le das. Cada objeto cae en una "categoria" que
 * es el nombre de un grupo de dialogo (evSword, giftMeat...), asi cada cosa tiene respuestas distintas.
 */
public final class ItemReactions {
    private ItemReactions() {}

    /** Resultado de darle un objeto con Shift + clic derecho. */
    public record Gift(String pool, boolean consume, int bond, int hearts, int anim) {}

    private static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
    }

    private static boolean isWeapon(Item i) {
        return i instanceof SwordItem || i instanceof AxeItem || i instanceof BowItem
                || i instanceof CrossbowItem || i instanceof TridentItem;
    }

    private static boolean has(String id, String... parts) {
        for (String p : parts) if (id.contains(p)) return true;
        return false;
    }

    private static boolean isTreasure(Item i) {
        return i == Items.DIAMOND || i == Items.EMERALD || i == Items.NETHERITE_INGOT || i == Items.GOLD_INGOT
                || i == Items.AMETHYST_SHARD || i == Items.LAPIS_LAZULI || i == Items.NETHER_STAR
                || i == Items.DIAMOND_BLOCK || i == Items.EMERALD_BLOCK;
    }

    /** What it says when it SEES this item in your hand (null = nothing special). Only the mood of the moment. */
    public static String heldPool(ItemStack s, ServerPlayer p) {
        if (s.isEmpty()) return null;
        Item i = s.getItem();
        if (i == Items.TOTEM_OF_UNDYING) return "evTotem";
        if (i == Items.NAME_TAG) return "evNameTag";
        if (i == Items.TNT) return "evTnt";
        if (i == Items.FLINT_AND_STEEL || i == Items.LAVA_BUCKET || i == Items.FIRE_CHARGE) return "evFireItem";
        if (i instanceof ShieldItem) return "evShield";
        if (i instanceof BowItem || i instanceof CrossbowItem) return "evBow";
        if (i instanceof SwordItem || i instanceof AxeItem || i instanceof TridentItem) return "evSword";
        if (RomanceManager.isLoveGift(s)) return "evFlowerHand";
        if (isTreasure(i)) return "evTreasure";
        if (i == Items.MAP || i == Items.FILLED_MAP || i == Items.COMPASS || i == Items.RECOVERY_COMPASS
                || i == Items.CLOCK) return "evMap";
        if (i.isEdible() && p.getFoodData().getFoodLevel() <= 12) return "evFoodHand";
        return null;
    }

    public static int heldAnim(String pool) {
        return switch (pool) {
            case "evSword", "evBow", "evShield" -> KnockerEntity.ANIM_ALERT;
            case "evTnt", "evFireItem" -> KnockerEntity.ANIM_STARTLE;
            case "evFlowerHand" -> KnockerEntity.ANIM_SHY;
            case "evMap" -> KnockerEntity.ANIM_LOOK;
            default -> KnockerEntity.ANIM_TILT;
        };
    }

    /**
     * Gifts that are not flowers/sweets handled by the romance system. Null = it would not take it
     * (the Whisper menu opens instead).
     */
    public static Gift gift(ItemStack s) {
        if (s.isEmpty()) return null;
        Item i = s.getItem();
        String id = id(s);

        if (i == Items.TOTEM_OF_UNDYING) return new Gift("giftTotem", false, 2, 3, KnockerEntity.ANIM_SHY);
        if (isWeapon(i)) return new Gift("giftWeapon", false, 0, 0, KnockerEntity.ANIM_TILT);
        if (i == Items.ENDER_EYE || i == Items.ENDER_PEARL || i == Items.SPIDER_EYE)
            return new Gift("giftEye", true, 1, 1, KnockerEntity.ANIM_TILT);
        if (i == Items.ROTTEN_FLESH || i == Items.POISONOUS_POTATO || i == Items.BONE || i == Items.STICK
                || i == Items.DIRT || i == Items.COBBLESTONE || i == Items.GRAVEL)
            return new Gift("giftJunk", true, 0, 0, KnockerEntity.ANIM_TILT);
        if (isTreasure(i)) return new Gift("giftShiny", true, 2, 3, KnockerEntity.ANIM_SHY);
        if (has(id, "torch", "lantern", "candle")) return new Gift("giftLight", true, 2, 2, KnockerEntity.ANIM_SHY);
        if (has(id, "book", "paper")) return new Gift("giftBook", true, 1, 2, KnockerEntity.ANIM_TILT);
        if (i.isEdible()) {
            if (has(id, "golden_apple", "apple")) return new Gift("giftApple", true, 1, 2, KnockerEntity.ANIM_TILT);
            if (has(id, "beef", "porkchop", "chicken", "mutton", "rabbit", "cod", "salmon", "steak"))
                return new Gift("giftMeat", true, 1, 1, KnockerEntity.ANIM_TILT);
            if (has(id, "cookie", "cake", "pie", "berries", "honey", "melon", "chorus"))
                return new Gift("giftSweet", true, 1, 3, KnockerEntity.ANIM_SHY);
            if (has(id, "bread")) return new Gift("giftBread", true, 1, 2, KnockerEntity.ANIM_TILT);
            return new Gift("giftFood", true, 1, 2, KnockerEntity.ANIM_TILT);
        }
        return null;
    }
}
