package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Optional, all-ages romance route. Unlocks at bond 400+ and only if the player opts in.
 * One Affection meter (0-100) per player with three stages: Crush, Dating, Devoted.
 * Only one player can be the partner per world.
 */
public final class RomanceManager {
    public static final String[] STAGES = {"Crush", "Dating", "Devoted"};
    public static final int UNLOCK_BOND = 400;

    // state codes sent to the client
    public static final int LOCKED = 0;
    public static final int AVAILABLE = 1;
    public static final int TAKEN = 2;
    public static final int ACTIVE = 3;
    public static final int DISABLED = 4;

    private static final String GRAY = "\u00a77";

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

    // --- affection ----------------------------------------------------------------------

    public static void gain(ServerPlayer p, int amount) {
        if (amount <= 0) return;
        int old = BondManager.getAffection(p);
        int now = Math.min(100, old + amount);
        BondManager.setAffection(p, now);
        int oldStage = stageOf(old);
        int newStage = stageOf(now);
        if (newStage > oldStage) {
            p.sendSystemMessage(Component.literal("\u00a7d\u2665 Something deepens between you: " + STAGES[newStage]));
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
        p.sendSystemMessage(Component.literal(GRAY + text));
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

    private static void interact(ServerPlayer p, String action) {
        if (state(p) != ACTIVE) {
            info(p, "The romance isn't active.");
            return;
        }
        int stage = stageOf(BondManager.getAffection(p));
        RandomSource rnd = p.getRandom();

        switch (action) {
            case "flirt" -> {
                if (!ready(p, "flirt", 600)) return;
                Say.love(p, Dialogue.pick("flirt", stage, rnd));
                gain(p, 2);
                mark(p, "flirt");
            }
            case "gift" -> {
                if (!ready(p, "gift", 200)) return;
                KnockerEntity k = nearKnocker(p, 16);
                if (k == null) return;
                int slot = findGiftSlot(p);
                if (slot < 0) {
                    info(p, "You have no flowers or sweets to give.");
                    return;
                }
                p.getInventory().getItem(slot).shrink(1);
                k.hearts(6);
                Say.love(p, Dialogue.pick("gift", stage, rnd));
                gain(p, 5);
                mark(p, "gift");
            }
            case "hand" -> {
                if (!ready(p, "hand", 2400)) return;
                KnockerEntity k = nearKnocker(p, 24);
                if (k == null) return;
                k.startCompanion(p, 1200, false);
                Say.love(p, Dialogue.pick("hand", stage, rnd));
                gain(p, 3);
                mark(p, "hand");
            }
            case "hug" -> {
                if (stage < 1) {
                    info(p, "It isn't ready for that yet. (Needs the Dating stage.)");
                    return;
                }
                if (!ready(p, "hug", 1200)) return;
                KnockerEntity k = nearKnocker(p, 12);
                if (k == null) return;
                k.hug(p);
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0, true, true));
                Say.love(p, Dialogue.pick("hug", stage, rnd));
                gain(p, 4);
                mark(p, "hug");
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
                if (!ready(p, "date", 6000)) return;
                KnockerEntity k = nearKnocker(p, 32);
                if (k == null) return;
                k.startCompanion(p, 600, true);
                Say.love(p, Dialogue.pick("date", stage, rnd));
                mark(p, "date");
            }
            default -> {
            }
        }
    }

    /** Flowers and sweets: the things it is happy to be given. */
    public static boolean isLoveGift(ItemStack s) {
        return !s.isEmpty() && (s.is(ItemTags.FLOWERS) || s.is(Items.COOKIE) || s.is(Items.PUMPKIN_PIE)
                || s.is(Items.SWEET_BERRIES) || s.is(Items.GLOW_BERRIES) || s.is(Items.CAKE));
    }

    private static int findGiftSlot(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (isLoveGift(p.getInventory().getItem(i))) return i;
        }
        return -1;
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
