package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/**
 * Makes the Knocker feel alive: it comments on what the player does and what happens around them
 * (mining diamonds, crafting a bed or a door, getting hurt, waking up, dying, killing monsters, being called by name...).
 *
 * Every reaction is a pool in dialogue.json (group "E"), has its own cooldown per player, needs a minimum
 * bond tier, only fires when the Knocker is actually near the player, and there is a global gap between
 * any two reactions so the chat never fills up.
 *
 * 1.8.0: it talks less and more naturally. Ordinary comments wait a long, slightly random gap (Config.minGapSeconds,
 * scaled by bond: a Stranger is quiet, an Obsessed one talks more) and each one only has a chance to be said at all.
 * Danger, death and personal moments (sleep, jealousy, keepsakes...) are always said, with just a short gap.
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID)
public final class Reactions {
    /** Short gap used by personal / rare pools (sleep, jealousy, keepsakes...). */
    private static final long SHORT_GAP = 100L;
    /** Gap multiplier by bond tier for ordinary comments: Stranger 0, Watched 1, Familiar 2, Obsessed 3. */
    private static final float[] GAP_BY_TIER = {1.6F, 1.25F, 1.0F, 0.85F};
    /** Chance that an ordinary comment is actually said when everything else allows it. */
    private static final float[] SAY_CHANCE = {0.45F, 0.60F, 0.75F, 0.85F};

    private Reactions() {}

    /** Looks up the Knocker itself; the reaction is dropped if there is none nearby. */
    public static boolean fire(ServerPlayer p, String pool, long cooldown, int minTier, int anim, double maxDist) {
        return fire(p, pool, cooldown, minTier, anim, maxDist, false);
    }

    public static boolean fire(ServerPlayer p, String pool, long cooldown, int minTier, int anim, double maxDist,
                               boolean allowHidden) {
        KnockerEntity k = KnockerEntity.findAny(p.server);
        return k != null && fire(k, p, pool, cooldown, minTier, anim, maxDist, allowHidden);
    }

    /**
     * Says one random entry of the pool to the player, if all the conditions hold.
     *
     * @param cooldown    minimum ticks between two uses of this pool for this player
     * @param minTier     minimum bond tier (0 Stranger .. 3 Obsessed)
     * @param anim        gesture to play (KnockerEntity.ANIM_*), or ANIM_NONE
     * @param maxDist     the Knocker must be this close to the player
     * @param allowHidden also speak while it is hiding from the sun (invisible but still there)
     * @return true if something was said
     */
    public static boolean fire(KnockerEntity k, ServerPlayer p, String pool, long cooldown, int minTier, int anim,
                               double maxDist, boolean allowHidden) {
        return fire(k, p, pool, cooldown, minTier, anim, maxDist, allowHidden, null);
    }

    /** Pools that ignore most of the global gap: danger and death must be said right when they happen. */
    public static boolean isUrgent(String pool) {
        return pool.startsWith("evDeath") || pool.equals("evLightning") || pool.equals("evCreeper")
                || pool.equals("evBoom") || pool.equals("evFalling") || pool.equals("evDrown") || pool.equals("evLava")
                || pool.equals("evWarden") || pool.startsWith("shadow");
    }

    /** Rare or personal pools: they are always said (no chance roll) and only need the short gap. */
    private static boolean isPersonal(String pool) {
        return pool.startsWith("evReturn") || pool.equals("evCalled") || pool.equals("evStalker")
                || pool.startsWith("sleep") || pool.startsWith("wake") || pool.startsWith("jeal")
                || pool.startsWith("emo") || pool.startsWith("mem") || pool.startsWith("peek")
                || pool.startsWith("afk") || pool.equals("nameGiven");
    }

    /**
     * Full version. 'look' (may be null) is a point the Knocker turns its head toward while it speaks
     * (the lightning bolt, the creeper...).
     */
    public static boolean fire(KnockerEntity k, ServerPlayer p, String pool, long cooldown, int minTier, int anim,
                               double maxDist, boolean allowHidden, Vec3 look) {
        if (!Dialogue.has(pool) || k.isRemoved() || !k.isAlive() || !p.isAlive() || p.isSpectator()) return false;
        if (k.level() != p.level() || k.distanceTo(p) > maxDist) return false;
        if (k.isDayHidden() && !allowHidden) return false;

        int tier = BondManager.getTier(p);
        if (tier < minTier) return false;

        double talk = Config.CHATTINESS.get();
        long now = p.level().getGameTime();
        boolean urgent = isUrgent(pool);
        boolean personal = urgent || isPersonal(pool);
        if (now - BondManager.getLong(p, "re_" + pool, -1_000_000L) < (long) (cooldown / talk)) return false;
        if (personal) {
            // danger / death / personal moments: only a short gap after the last thing it said
            long gap = (long) ((urgent ? 40L : SHORT_GAP) / talk);
            if (now - BondManager.getLong(p, "re_any", -1_000_000L) < gap) return false;
        } else {
            // ordinary comment: wait until the (random) quiet period is over, then it may still choose to stay silent
            if (now < BondManager.getLong(p, "re_next", -1_000_000L)) return false;
            double chance = Math.min(1.0D, SAY_CHANCE[tier] * Math.sqrt(talk));
            if (p.getRandom().nextDouble() >= chance) {
                BondManager.setLong(p, "re_" + pool, now); // it let this moment pass: no retry for a while
                return false;
            }
        }
        BondManager.setLong(p, "re_any", now);
        BondManager.setLong(p, "re_" + pool, now);
        // the next ordinary comment waits 0.8x - 1.6x the base gap, so it never sounds like a timer
        double base = Config.MIN_GAP_SECONDS.get() * 20.0D * GAP_BY_TIER[tier] / talk;
        BondManager.setLong(p, "re_next", now + (long) (base * (0.8D + 0.8D * p.getRandom().nextDouble())));

        KnockerSounds.event(p, pool);
        Say.sayEntry(p, Dialogue.pick(pool, tier, p.getRandom()), tier);
        if (!k.isDayHidden()) {
            if (anim != KnockerEntity.ANIM_NONE) k.playAnim(anim, KnockerEntity.defaultAnimTicks(anim));
            if (look != null) k.glanceAt(look, 50);
        }
        return true;
    }

    // --- death / return ---------------------------------------------------------------------------

    /** Death causes, stored as an index in the player's data (survives the respawn). */
    private static final String[] CAUSES = {"Other", "Fall", "Fire", "Lava", "Mob", "Creeper", "Drown", "Void", "Starve"};

    private static int causeOf(DamageSource src) {
        if (src.is(DamageTypes.FELL_OUT_OF_WORLD)) return 7;
        if (src.is(DamageTypes.STARVE)) return 8;
        if (src.is(DamageTypeTags.IS_FALL)) return 1;
        if (src.is(DamageTypes.LAVA)) return 3;
        if (src.is(DamageTypeTags.IS_FIRE)) return 2;
        if (src.is(DamageTypeTags.IS_DROWNING)) return 6;
        if (src.getDirectEntity() instanceof Creeper || src.getEntity() instanceof Creeper) return 5;
        if (src.getEntity() instanceof Enemy) return 4;
        return 0;
    }

    /** Called every second while the Knocker is near: it mentions deaths and long absences once. */
    public static void checkReturns(KnockerEntity k, ServerPlayer p, ServerLevel sl) {
        if (BondManager.hasFlag(p, "died")) {
            long diedAt = BondManager.getLong(p, "died_at", 0L);
            if (sl.getGameTime() - diedAt > 48000L) {
                BondManager.setFlag(p, "died", false);
            } else {
                int recent = (int) BondManager.getLong(p, "death_recent", 1L);
                int cause = (int) BondManager.getLong(p, "died_cause", 0L);
                String pool = recent >= 3 ? "evDeathAgain" : "evDeath" + CAUSES[Math.max(0, Math.min(CAUSES.length - 1, cause))];
                if (!Dialogue.has(pool)) pool = "evDeath";
                if (fire(k, p, pool, 0, 1, KnockerEntity.ANIM_SAD, 24.0, true)) {
                    BondManager.setFlag(p, "died", false);
                    BondManager.setLong(p, "death_recent", 0L);
                }
            }
        }
        if (BondManager.hasFlag(p, "returned")) {
            boolean longAway = BondManager.hasFlag(p, "returned_long");
            String pool = longAway ? "evReturnLong" : "evReturn";
            if (fire(k, p, pool, 0, 0, KnockerEntity.ANIM_WAVE, 32.0, true)) {
                BondManager.setFlag(p, "returned", false);
                BondManager.setFlag(p, "returned_long", false);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            BondManager.setLong(sp, "last_seen_ms", System.currentTimeMillis());
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        long last = BondManager.getLong(sp, "last_seen_ms", 0L);
        if (last <= 0L) return;
        long away = System.currentTimeMillis() - last;
        if (away > 20L * 60L * 1000L) BondManager.setFlag(sp, "returned", true);
        if (away > 6L * 60L * 60L * 1000L) BondManager.setFlag(sp, "returned_long", true);
    }

    /** A bolt of lightning lands: it flinches and looks at it. */
    @SubscribeEvent
    public static void onLightning(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof LightningBolt bolt)) return;
        if (!Config.ENVIRONMENT_REACTIONS.get() || !(event.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = null;
        double best = 48.0D * 48.0D;
        for (ServerPlayer sp : sl.players()) {
            double d = sp.distanceToSqr(bolt);
            if (d < best && sp.isAlive() && !sp.isSpectator()) {
                best = d;
                p = sp;
            }
        }
        if (p == null) return;
        final ServerPlayer target = p;
        final Vec3 where = bolt.position();
        Scheduler.later(8, () -> {
            KnockerEntity k = KnockerEntity.findAny(target.server);
            if (k != null) fire(k, target, "evLightning", 900, 0, KnockerEntity.ANIM_STARTLE, 48.0, false, where);
        });
    }

    // --- Forge events ---------------------------------------------------------------------------

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide) return;

        if (dead instanceof ServerPlayer sp) {
            // remembered so that the Knocker can mention it the next time it is near
            long now = sp.level().getGameTime();
            long last = BondManager.getLong(sp, "death_last", -1_000_000L);
            long recent = now - last < 12000L ? BondManager.getLong(sp, "death_recent", 0L) + 1L : 1L;
            BondManager.setFlag(sp, "died", true);
            BondManager.setLong(sp, "died_at", now);
            BondManager.setLong(sp, "death_last", now);
            BondManager.setLong(sp, "death_recent", recent);
            BondManager.setLong(sp, "died_cause", causeOf(event.getSource()));
            // if it was right there it reacts at that very moment
            if (Config.ENVIRONMENT_REACTIONS.get()) {
                KnockerEntity k = KnockerEntity.findAny(sp.server);
                if (k != null) fire(k, sp, "evDeathNow", 0, 0, KnockerEntity.ANIM_SAD, 30.0, true, sp.position());
            }
            return;
        }
        if (dead instanceof Enemy && !(dead instanceof KnockerEntity)
                && event.getSource().getEntity() instanceof ServerPlayer killer) {
            fire(killer, "evKill", 4800, 1, KnockerEntity.ANIM_NONE, 24.0);
        }
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer sp)) return;
        BlockState s = event.getState();
        if (s.is(Blocks.DIAMOND_ORE) || s.is(Blocks.DEEPSLATE_DIAMOND_ORE) || s.is(Blocks.ANCIENT_DEBRIS)
                || s.is(Blocks.EMERALD_ORE) || s.is(Blocks.DEEPSLATE_EMERALD_ORE)) {
            fire(sp, "evDiamond", 2400, 1, KnockerEntity.ANIM_TILT, 32.0);
        }
    }

    @SubscribeEvent
    public static void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        ItemStack made = event.getCrafting();
        if (made.is(ItemTags.BEDS)) {
            fire(sp, "evCraftBed", 3600, 1, KnockerEntity.ANIM_TILT, 32.0);
        } else if (made.is(ItemTags.DOORS)) {
            fire(sp, "evCraftDoor", 3600, 1, KnockerEntity.ANIM_TILT, 32.0);
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        DamageSource src = event.getSource();
        if (src.is(DamageTypes.LAVA)) {
            fire(sp, "evLava", 1200, 0, KnockerEntity.ANIM_STARTLE, 24.0);
        } else if (src.is(DamageTypeTags.IS_DROWNING)) {
            fire(sp, "evDrown", 1200, 0, KnockerEntity.ANIM_ALERT, 24.0);
        } else if (src.is(DamageTypeTags.IS_EXPLOSION)) {
            fire(sp, "evBoom", 1200, 0, KnockerEntity.ANIM_COVER, 24.0);
        } else if (src.is(DamageTypeTags.IS_FALL)) {
            if (event.getAmount() >= 4.0F) fire(sp, "evFall", 1800, 1, KnockerEntity.ANIM_STARTLE, 24.0);
        } else if (src.is(DamageTypeTags.IS_FIRE)) {
            fire(sp, "evBurn", 1200, 1, KnockerEntity.ANIM_ALERT, 24.0);
        } else if (src.getEntity() instanceof Enemy && !(src.getEntity() instanceof KnockerEntity)) {
            fire(sp, "evHurt", 1500, 2, KnockerEntity.ANIM_ALERT, 24.0);
        }
    }

    /** It hears its name in chat (and the words people use for it). */
    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        String msg = event.getRawText().toLowerCase(Locale.ROOT);
        if (msg.startsWith(".bond")) return;
        String pool = null;
        // with chat replies on, ChatTalk answers whatever else you say; this only reacts to the bare name
        if (msg.contains("knocker")) {
            boolean bare = msg.replaceAll("[^a-z]", "").equals("knocker");
            if (bare || !Config.CHAT_REPLIES.get()) pool = "evCalled";
        }
        else if (msg.contains("creepy") || msg.contains("stalker") || msg.contains("weirdo") || msg.contains("acosador")
                || msg.contains("espeluznante") || msg.contains("das miedo") || msg.contains("eres raro")) pool = "evStalker";
        if (pool == null) return;

        final String chosen = pool;
        final ServerPlayer player = event.getPlayer();
        // slightly after the message itself; it hears you even if it is hiding from the sun
        Scheduler.later(25, () -> fire(player, chosen, 1200, 0, KnockerEntity.ANIM_TILT, 64.0, true));
    }
}
