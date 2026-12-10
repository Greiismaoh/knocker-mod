package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Optional, all-ages romance route. Unlocks at bond 400+ and only if the player opts in.
 *
 * - One Affection meter (0-100) per player, three stages: Crush, Dating, Devoted.
 * - Moods (Happy / Angry / Sad) that change how it reacts.
 * - Affection slowly fades if you ignore it for days.
 * - Gifts have different values (it can even be offended).
 * - It remembers "firsts" and mentions them later.
 * - Night events and reactions to the world (worry, creeper warnings, upset about animals).
 * - Only one player can be the partner per world.
 */
public final class RomanceManager {
    public static final String[] STAGES = {"Crush", "Dating", "Devoted"};
    public static final String[] MOODS = {"Calm", "Happy", "Angry", "Sad"};
    public static final int UNLOCK_BOND = 400;

    // romance state codes (sent to the client)
    public static final int LOCKED = 0;
    public static final int AVAILABLE = 1;
    public static final int TAKEN = 2;
    public static final int ACTIVE = 3;
    public static final int DISABLED = 4;

    // moods
    public static final int CALM = 0;
    public static final int HAPPY = 1;
    public static final int ANGRY = 2;
    public static final int SAD = 3;

    private static final String GRAY = "\u00a77";
    private static final long DAY = 24000L;
    private static final String[] MEMORY_KEYS = {"hand", "hug", "date", "gift", "stargaze"};

    private RomanceManager() {}

    public static int stageOf(int affection) {
        if (affection >= 80) return 2;
        if (affection >= 40) return 1;
        return 0;
    }

    public static int state(ServerPlayer p) {
        if (!Config.ENABLE_ROMANCE.get()) return DISABLED;
        UUID partner = RomanceData.get(p.server).getPartner();
        if (partner != null && !partner.equals(p.getUUID())) return TAKEN;
        if (partner != null && BondManager.hasFlag(p, "romance")) return ACTIVE;
        if (BondManager.getBond(p) < UNLOCK_BOND) return LOCKED;
        return AVAILABLE;
    }

    /** The online player who is currently the active partner, or null. */
    @Nullable
    public static ServerPlayer activePartner(MinecraftServer server) {
        if (!Config.ENABLE_ROMANCE.get()) return null;
        UUID id = RomanceData.get(server).getPartner();
        if (id == null) return null;
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p == null || !BondManager.hasFlag(p, "romance")) return null;
        return p;
    }

    // --- mood ------------------------------------------------------------------------------

    public static int mood(ServerPlayer p) {
        long now = p.level().getGameTime();
        if (now >= BondManager.getLong(p, "mood_until", 0L)) return CALM;
        return (int) BondManager.getLong(p, "mood", 0L);
    }

    public static void setMood(ServerPlayer p, int mood, int ticks) {
        BondManager.setLong(p, "mood", mood);
        BondManager.setLong(p, "mood_until", p.level().getGameTime() + ticks);
    }

    private static void clearMood(ServerPlayer p) {
        BondManager.setLong(p, "mood_until", 0L);
    }

    // --- affection -------------------------------------------------------------------------

    public static void touch(ServerPlayer p) {
        BondManager.setLong(p, "rc_contact", p.level().getGameTime());
    }

    public static void gain(ServerPlayer p, int amount) {
        if (amount <= 0) return;
        if (mood(p) == HAPPY) amount += 1;
        int old = BondManager.getAffection(p);
        int now = Math.min(100, old + amount);
        BondManager.setAffection(p, now);
        touch(p);
        int oldStage = stageOf(old);
        int newStage = stageOf(now);
        if (newStage > oldStage) {
            p.sendSystemMessage(Component.literal(Lang.f("\u00a7d\u2665 Something deepens between you: %s", Lang.t(STAGES[newStage]))));
            Say.love(p, Dialogue.pick("stageUp", newStage, p.getRandom()));
        }
    }

    public static void lose(ServerPlayer p, int amount) {
        int now = Math.max(0, BondManager.getAffection(p) - amount);
        BondManager.setAffection(p, now);
        if (now == 0 && BondManager.hasFlag(p, "romance")) {
            endRoute(p, true);
            Say.love(p, Dialogue.pick("breakup", 0, p.getRandom()));
        }
    }

    /** Called about once a second while the Knocker is loaded: affection fades if you ignore it for days. */
    public static void tickDecay(ServerPlayer p) {
        long now = p.level().getGameTime();
        long last = BondManager.getLong(p, "rc_contact", -1L);
        if (last < 0) {
            touch(p);
            return;
        }
        if (now - last < 3 * DAY) return;
        long lastDecay = BondManager.getLong(p, "rc_decay", 0L);
        if (now - lastDecay < DAY) return;
        BondManager.setLong(p, "rc_decay", now);
        int aff = BondManager.getAffection(p);
        if (aff > 5) {
            BondManager.setAffection(p, Math.max(5, aff - 2));
            p.displayClientMessage(Component.literal(Lang.t("\u00a7dIt misses you...")), true);
            if (mood(p) == CALM) setMood(p, SAD, (int) DAY);
        }
    }

    /** Ends the route and frees the partner slot. A full break-up also resets Affection. */
    public static void endRoute(ServerPlayer p, boolean reset) {
        BondManager.setFlag(p, "romance", false);
        if (reset) BondManager.setAffection(p, 0);
        RomanceData data = RomanceData.get(p.server);
        if (p.getUUID().equals(data.getPartner())) data.setPartner(null);
    }

    public static void adminReset(MinecraftServer server) {
        RomanceData.get(server).setPartner(null);
    }

    // --- memories --------------------------------------------------------------------------

    /** First time something happens: small bonus, and it will mention it later. */
    private static void remember(ServerPlayer p, String key) {
        if (BondManager.hasFlag(p, "mem_" + key)) return;
        BondManager.setFlag(p, "mem_" + key, true);
        p.sendSystemMessage(Component.literal(Lang.t("\u00a7d\u2665 A first you'll both remember.")));
        gain(p, 3);
    }

    @Nullable
    public static String[] recall(ServerPlayer p) {
        List<String> have = new ArrayList<>();
        for (String key : MEMORY_KEYS) {
            if (BondManager.hasFlag(p, "mem_" + key)) have.add(key);
        }
        if (have.isEmpty()) return null;
        RandomSource rnd = p.getRandom();
        String key = have.get(rnd.nextInt(have.size()));
        return Dialogue.pick("mem_" + key, stageOf(BondManager.getAffection(p)), rnd);
    }

    // --- menu actions ---------------------------------------------------------------------

    public static void handle(ServerPlayer p, String sub) {
        switch (sub) {
            case "open" -> MenuActions.openMenu(p, MenuActions.PAGE_ROMANCE);
            case "toggle" -> toggle(p);
            case "breakup" -> breakUp(p);
            default -> interact(p, sub);
        }
    }

    private static void toggle(ServerPlayer p) {
        int state = state(p);
        RandomSource rnd = p.getRandom();
        if (state == ACTIVE) {
            endRoute(p, false);
            Say.love(p, Dialogue.pick("turnOff", 0, rnd));
        } else if (state == AVAILABLE) {
            RomanceData.get(p.server).setPartner(p.getUUID());
            BondManager.setFlag(p, "romance", true);
            BondManager.setAffection(p, Math.max(10, BondManager.getAffection(p)));
            touch(p);
            Say.love(p, Dialogue.pick("optIn", 0, rnd));
        }
        MenuActions.openMenu(p, MenuActions.PAGE_ROMANCE);
    }

    private static void breakUp(ServerPlayer p) {
        if (state(p) == ACTIVE) {
            endRoute(p, true);
            Say.love(p, Dialogue.pick("breakup", 0, p.getRandom()));
        }
        MenuActions.openMenu(p, MenuActions.PAGE_ROMANCE);
    }

    private static void info(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal(GRAY + Lang.t(text)));
    }

    private static boolean ready(ServerPlayer p, String key, long cooldownTicks) {
        long now = p.level().getGameTime();
        long last = BondManager.getLong(p, "rc_" + key, -1_000_000L);
        if (now - last < cooldownTicks) {
            info(p, "Give it a moment...");
            return false;
        }
        return true;
    }

    private static void mark(ServerPlayer p, String key) {
        BondManager.setLong(p, "rc_" + key, p.level().getGameTime());
    }

    @Nullable
    private static KnockerEntity nearKnocker(ServerPlayer p, double range) {
        KnockerEntity k = KnockerEntity.findAny(p.server);
        if (k == null) {
            info(p, "It isn't around right now.");
            return null;
        }
        if (k.level() != p.level() || k.distanceTo(p) > range) {
            info(p, "It's too far away.");
            return null;
        }
        if (k.isDayHidden()) {
            info(p, "It's hiding from the sun.");
            return null;
        }
        return k;
    }

    /** When it was sad, any kind gesture comforts it. */
    private static void comfortIfSad(ServerPlayer p, int stage) {
        if (mood(p) != SAD) return;
        clearMood(p);
        Say.love(p, Dialogue.pick("comfort", stage, p.getRandom()));
        gain(p, 3);
    }

    private static boolean refuseIfAngry(ServerPlayer p) {
        if (mood(p) == ANGRY) {
            info(p, "It turns away. It isn't in the mood right now. (A gift might help.)");
            return true;
        }
        return false;
    }

    private static void interact(ServerPlayer p, String action) {
        if (state(p) != ACTIVE) {
            info(p, "The romance isn't active.");
            return;
        }
        int stage = stageOf(BondManager.getAffection(p));
        RandomSource rnd = p.getRandom();

        switch (action) {
            case "sweet", "flirt" -> {
                if (refuseIfAngry(p) || !ready(p, "talk", 600)) return;
                Say.love(p, Dialogue.pick("flirt", stage, rnd));
                gain(p, 2);
                mark(p, "talk");
                comfortIfSad(p, stage);
            }
            case "tease" -> {
                if (refuseIfAngry(p) || !ready(p, "talk", 600)) return;
                if (rnd.nextFloat() < 0.6F) {
                    Say.love(p, Dialogue.pick("tease", stage, rnd));
                    gain(p, 3);
                } else {
                    Say.love(p, Dialogue.pick("teaseFail", stage, rnd));
                    gain(p, 1);
                }
                mark(p, "talk");
                comfortIfSad(p, stage);
            }
            case "cold" -> {
                if (!ready(p, "talk", 600)) return;
                Say.love(p, Dialogue.pick("cold", stage, rnd));
                lose(p, 3);
                if (BondManager.hasFlag(p, "romance")) setMood(p, SAD, 6000);
                mark(p, "talk");
            }
            case "gift" -> gift(p, stage, rnd);
            case "hand" -> {
                if (refuseIfAngry(p) || !ready(p, "hand", 2400)) return;
                KnockerEntity k = nearKnocker(p, 24);
                if (k == null) return;
                k.startCompanion(p, 1200, false);
                Say.love(p, Dialogue.pick("hand", stage, rnd));
                gain(p, 3);
                mark(p, "hand");
                remember(p, "hand");
                comfortIfSad(p, stage);
            }
            case "hug" -> {
                if (stage < 1) {
                    info(p, "It isn't ready for that yet. (Needs the Dating stage.)");
                    return;
                }
                if (refuseIfAngry(p) || !ready(p, "hug", 1200)) return;
                KnockerEntity k = nearKnocker(p, 12);
                if (k == null) return;
                k.hug(p);
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0, true, true));
                Say.love(p, Dialogue.pick("hug", stage, rnd));
                gain(p, 4);
                mark(p, "hug");
                remember(p, "hug");
                comfortIfSad(p, stage);
            }
            case "date" -> {
                if (stage < 1) {
                    info(p, "It isn't ready for that yet. (Needs the Dating stage.)");
                    return;
                }
                if (p.serverLevel().isDay()) {
                    info(p, "Dates are for the night.");
                    return;
                }
                if (refuseIfAngry(p) || !ready(p, "date", 6000)) return;
                KnockerEntity k = nearKnocker(p, 32);
                if (k == null) return;
                k.startCompanion(p, 600, true);
                Say.love(p, Dialogue.pick("date", stage, rnd));
                mark(p, "date");
                remember(p, "date");
                comfortIfSad(p, stage);
            }
            default -> {
            }
        }
    }

    // --- gifts -----------------------------------------------------------------------------

    /** Compatibility helper for the original crouch-gift interaction. */
    public static boolean isLoveGift(ItemStack s) { return giftValue(s) > 0; }

    /** How much it likes an item. Negative values offend it. Zero = not a gift. */
    public static int giftValue(ItemStack s) {
        if (s.isEmpty()) return 0;
        if (s.is(Items.WITHER_ROSE)) return -10;
        if (s.is(Items.ROTTEN_FLESH) || s.is(Items.SPIDER_EYE)) return -3;
        if (s.is(Items.GOLDEN_APPLE)) return 8;
        if (s.is(Items.CAKE) || s.is(Items.LILY_OF_THE_VALLEY)) return 6;
        if (s.is(Items.ALLIUM) || s.is(Items.BLUE_ORCHID) || s.is(Items.COOKIE) || s.is(Items.PUMPKIN_PIE)) return 4;
        if (s.is(Items.POPPY) || s.is(Items.CORNFLOWER) || s.is(Items.AZURE_BLUET)) return 3;
        if (s.is(ItemTags.FLOWERS) || s.is(Items.SWEET_BERRIES) || s.is(Items.GLOW_BERRIES)) return 2;
        return 0;
    }

    /** The item in your main hand if it is a gift (you choose), otherwise the best gift in your inventory. */
    private static int findGiftSlot(ServerPlayer p) {
        int held = p.getInventory().selected;
        if (giftValue(p.getInventory().getItem(held)) != 0) return held;
        int best = -1;
        int bestValue = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            int v = giftValue(p.getInventory().getItem(i));
            if (v > bestValue) {
                bestValue = v;
                best = i;
            }
        }
        return best;
    }

    private static void gift(ServerPlayer p, int stage, RandomSource rnd) {
        if (!ready(p, "gift", 200)) return;
        KnockerEntity k = nearKnocker(p, 16);
        if (k == null) return;
        int slot = findGiftSlot(p);
        if (slot < 0) {
            info(p, "You have no flowers or sweets to give.");
            return;
        }
        int value = giftValue(p.getInventory().getItem(slot));
        p.getInventory().getItem(slot).shrink(1);
        mark(p, "gift");

        if (value < 0) {
            Say.love(p, Dialogue.pick("giftBad", stage, rnd));
            setMood(p, ANGRY, 12000);
            lose(p, 5);
            return;
        }
        k.hearts(6);
        if (mood(p) == ANGRY) {
            clearMood(p);
            Say.love(p, Dialogue.pick("forgive", stage, rnd));
            gain(p, Math.max(1, value / 2));
        } else {
            Say.love(p, Dialogue.pick(value >= 6 ? "giftLove" : "gift", stage, rnd));
            gain(p, value);
            if (value >= 4) setMood(p, HAPPY, 6000);
        }
        remember(p, "gift");
        comfortIfSad(p, stage);
    }

    // --- living world: events and reactions ---------------------------------------------

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    /** Called about once a second by the Knocker while its partner is online. */
    public static void tickRomance(KnockerEntity k, ServerPlayer p, ServerLevel sl, int stage, boolean night) {
        tickDecay(p);
        if (p.level() != k.level()) return;
        double d = k.distanceTo(p);
        if (night && d <= 10.0) touch(p);
        if (!night) return;

        long now = sl.getGameTime();
        RandomSource rnd = p.getRandom();

        // worried: you are badly hurt and it comes running
        if (stage >= 1 && d <= 40.0 && p.getHealth() <= 6.0F && cooldownOver(p, "rc_worry", now, 1200L)) {
            BondManager.setLong(p, "rc_worry", now);
            k.hug(p);
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1, true, true));
            Say.love(p, Dialogue.pick("worried", stage, rnd));
            touch(p);
            return;
        }

        // warns you about creepers
        if (d <= 24.0 && cooldownOver(p, "rc_creeper", now, 600L)
                && !sl.getEntitiesOfClass(Creeper.class, p.getBoundingBox().inflate(9.0)).isEmpty()) {
            BondManager.setLong(p, "rc_creeper", now);
            Say.love(p, Dialogue.pick("creeper", stage, rnd));
        }

        // a random romantic night event, at most once every 15 minutes
        if (stage >= 1 && d <= 40.0 && !p.isSleeping() && cooldownOver(p, "rc_event", now, 18000L)
                && rnd.nextInt(600) == 0) {
            BondManager.setLong(p, "rc_event", now);
            if (rnd.nextBoolean() && sl.canSeeSky(p.blockPosition())) {
                k.appearBeside(p);
                k.startCompanion(p, 300, false);
                Say.love(p, Dialogue.pick("stargaze", stage, rnd));
                remember(p, "stargaze");
                gain(p, 2);
            } else {
                Item[] pool = {Items.COOKIE, Items.POPPY, Items.CORNFLOWER, Items.AZURE_BLUET, Items.PUMPKIN_PIE};
                give(p, new ItemStack(pool[rnd.nextInt(pool.length)]));
                Say.love(p, Dialogue.pick("giftDrop", stage, rnd));
                k.hearts(4);
                gain(p, 1);
            }
        }
    }

    private static boolean cooldownOver(ServerPlayer p, String key, long now, long cooldown) {
        return now - BondManager.getLong(p, key, -1_000_000L) >= cooldown;
    }

    /** It dislikes it when its partner kills passive animals nearby. */
    public static void onAnimalKilled(ServerPlayer p) {
        if (state(p) != ACTIVE) return;
        int stage = stageOf(BondManager.getAffection(p));
        if (stage < 1) return;
        KnockerEntity k = KnockerEntity.findAny(p.server);
        if (k == null || k.level() != p.level() || k.distanceTo(p) > 32.0 || k.isDayHidden()) return;
        long now = p.level().getGameTime();
        if (!cooldownOver(p, "rc_upset", now, 600L)) return;
        BondManager.setLong(p, "rc_upset", now);
        Say.love(p, Dialogue.pick("upset", stage, p.getRandom()));
        lose(p, 1);
    }

    /** Small romantic reactions to normal dialogue choices while the route is active. */
    public static void reactToCategory(ServerPlayer p, String category) {
        if (state(p) != ACTIVE) return;
        switch (category) {
            case "goAway", "pleaseLeave", "notYours", "youreNotReal", "stopWatching" -> lose(p, 5);
            case "iLoveYou", "iMissYou", "missedYou", "stayWithMe", "comeCloser", "beenThinking", "thankYou" -> gain(p, 1);
            default -> {
            }
        }
    }
}
