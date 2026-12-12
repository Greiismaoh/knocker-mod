package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.entity.KnockerEntity;
import dev.knocker.obsessed.network.ModNetwork;
import dev.knocker.obsessed.network.OpenMenuPacket;
import dev.knocker.obsessed.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.util.RandomSource;

import java.util.HashMap;
import java.util.Map;

/** Server-side handling of everything the player can say to the Knocker. */
public final class MenuActions {
    public static final int PAGE_BOND = 5;
    public static final int PAGE_ROMANCE = 6;

    private static final Map<String, Integer> GAIN = new HashMap<>();

    static {
        GAIN.put("whoAreYou", 1);
        GAIN.put("goAway", 0);
        GAIN.put("areYouWatching", 1);
        GAIN.put("notScared", 1);
        GAIN.put("iLoveYou", 2);
        GAIN.put("whyMe", 1);
        GAIN.put("help", 1);
        GAIN.put("areYouReal", 1);
        GAIN.put("goodbye", 1);
        GAIN.put("sorry", 1);
        GAIN.put("dontGo", 1);
        GAIN.put("silence", 1);
        GAIN.put("iKnow", 1);
        GAIN.put("findMe", 1);
        GAIN.put("howLong", 1);
        GAIN.put("whatDoYouWant", 1);
        GAIN.put("doYouSleep", 1);
        GAIN.put("areYouFollowing", 1);
        GAIN.put("youreNotReal", 1);
        GAIN.put("pleaseLeave", 0);
        GAIN.put("iCanHearYou", 1);
        GAIN.put("stopWatching", 1);
        GAIN.put("comeCloser", 1);
        GAIN.put("iSeeYou", 1);
        GAIN.put("beenThinking", 1);
        GAIN.put("missedYou", 2);
        GAIN.put("stayWithMe", 1);
        GAIN.put("notYours", 1);
        GAIN.put("youScareMe", 1);
        GAIN.put("whatAreYou", 1);
        GAIN.put("doneBefore", 1);
        GAIN.put("caughtYou", 1);
        GAIN.put("pathetic", 1);
        GAIN.put("whereDay", 1);
        GAIN.put("tellTrue", 1);
        GAIN.put("wereYouHuman", 1);
        GAIN.put("whatDidTheyDo", 1);
        GAIN.put("whyChooseYou", 1);
        GAIN.put("whatHappenedAfter", 1);
        GAIN.put("hello", 1);
        GAIN.put("thankYou", 1);
        GAIN.put("yes", 1);
        GAIN.put("no", 0);
        GAIN.put("iMissYou", 2);
        GAIN.put("proveIt", 1);
        GAIN.put("needFood", 1);
        GAIN.put("goingMining", 1);
        GAIN.put("builtHouse", 1);
        GAIN.put("findVillage", 1);
        GAIN.put("findCave", 1);
        GAIN.put("rememberLooks", 1);
        GAIN.put("rememberName", 1);
        GAIN.put("iHateYou", 0);
        GAIN.put("unsureQ", 0);
        GAIN.put("chatter", 0);
    }

    private MenuActions() {}

    public static void openMenu(ServerPlayer player, int page) {
        int bond = BondManager.getBond(player);
        ModNetwork.sendTo(player, new OpenMenuPacket(page, bond, BondManager.isPacifist(player),
                BondManager.getAffection(player), RomanceManager.state(player), RomanceManager.mood(player)));
    }

    /** Entry point for every action sent by the menu screen. */
    public static void handleAction(ServerPlayer player, String action) {
        if (action == null) return;
        if (action.equals("bond")) {
            openMenu(player, PAGE_BOND);
        } else if (action.equals("toggleCombat")) {
            toggleCombat(player);
        } else if (action.startsWith("romance:")) {
            RomanceManager.handle(player, action.substring(8));
        } else if (action.startsWith("cat:")) {
            handleCategory(player, action.substring(4));
        }
    }

    private static void toggleCombat(ServerPlayer player) {
        boolean now = !BondManager.isPacifist(player);
        BondManager.setFlag(player, "pacifist", now);
        if (now) {
            player.sendSystemMessage(Component.literal(Lang.t("\u00a78[ The Knocker ]  ") + Lang.t("\u00a77Combat disabled. It will only threaten you.")));
        } else {
            player.sendSystemMessage(Component.literal(Lang.t("\u00a78[ The Knocker ]  ") + Lang.t("\u00a7cCombat enabled. It won't hold back.")));
        }
        openMenu(player, PAGE_BOND);
    }

    private static void memory(ServerPlayer player, String pool, int tier, RandomSource rnd) {
        Say.sayEntry(player, Dialogue.pick(pool, tier, rnd), tier);
    }

    public static void handleCategory(ServerPlayer player, String category) {
        handleCategory(player, category, false);
    }

    /** fromChat = typed in the chat: answers get situational variants and a trailing remark (see ContextTalk). */
    public static void handleCategory(ServerPlayer player, String category, boolean fromChat) {
        if (!Dialogue.has(category)) return;
        RandomSource rnd = player.getRandom();
        int bond = BondManager.getBond(player);
        int tier = BondManager.tierOf(bond);
        int gain = GAIN.getOrDefault(category, 1);
        // Memory: go away
        if (!category.equals("goAway") && !category.equals("pleaseLeave") && !category.equals("sorry")
                && BondManager.hasFlag(player, "said_goaway")) {
            BondManager.setFlag(player, "said_goaway", false);
            memory(player, "rememberGoAway", tier, rnd);
            if (gain > 0) BondManager.addBond(player, gain);
            return;
        }

        // Memory: I love you (40% chance)
        if (!category.equals("iLoveYou") && BondManager.hasFlag(player, "said_iloveyou")) {
            BondManager.setFlag(player, "said_iloveyou", false);
            if (rnd.nextFloat() < 0.40F) {
                memory(player, "rememberILoveYou", tier, rnd);
                if (gain > 0) BondManager.addBond(player, gain);
                return;
            }
        }

        if (category.equals("goAway") || category.equals("pleaseLeave")) BondManager.setFlag(player, "said_goaway", true);
        if (category.equals("iLoveYou")) BondManager.setFlag(player, "said_iloveyou", true);

        // Find me / Help: bring the Knocker to the player (summon one if none exists).
        // Help also makes it berserk for 400 ticks (20 s).
        if (category.equals("findMe") || category.equals("help")) {
            bringKnocker(player, category.equals("help"));
        }

        RomanceManager.reactToCategory(player, category);
        if (fromChat) {
            String[] main = Dialogue.pick(ContextTalk.variant(player, category, rnd), tier, rnd);
            Say.sayEntry(player, main, tier);
            String[] tag = ContextTalk.tag(player, tier, rnd);
            if (tag != null) Say.sayEntryAfter(player, tag, tier, Say.entryDuration(main) + 10);
            if (gain > 0) BondManager.addBond(player, gain);
        } else {
            Say.respond(player, category, tier, gain, rnd);
        }
        KnockerEntity.gesture(player, category, tier);
    }

    private static void bringKnocker(ServerPlayer player, boolean help) {
        try {
            int offset = help ? 2 : 3;
            ServerLevel level = player.serverLevel();
            BlockPos base = player.blockPosition().offset(offset, 0, offset);
            BlockPos ground = KnockerEntity.findGround(level, base.getX(), base.getY(), base.getZ());
            BlockPos spot = ground != null ? ground : player.blockPosition();

            KnockerEntity existing = KnockerEntity.findAny(player.server);
            KnockerEntity target;
            if (existing == null || existing.level() != level) {
                if (existing != null) existing.discard();
                target = ModEntities.KNOCKER.get().spawn(level, spot, MobSpawnType.COMMAND);
            } else {
                existing.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, existing.getYRot(), 0.0F);
                existing.getNavigation().stop();
                target = existing;
            }
            if (target != null) {
                target.setBypass(true);
                if (help) target.startBerserk(400);
            }
        } catch (Exception ignored) {
            // never let a menu click crash the server
        }
    }
}
