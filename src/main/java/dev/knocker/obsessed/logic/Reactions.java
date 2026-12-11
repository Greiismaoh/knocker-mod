package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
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
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID)
public final class Reactions {
    /** Minimum ticks between two reactions to the same player. */
    private static final long GLOBAL_GAP = 200L;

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
        if (!Dialogue.has(pool) || k.isRemoved() || !k.isAlive() || !p.isAlive() || p.isSpectator()) return false;
        if (k.level() != p.level() || k.distanceTo(p) > maxDist) return false;
        if (k.isDayHidden() && !allowHidden) return false;

        int tier = BondManager.getTier(p);
        if (tier < minTier) return false;

        long now = p.level().getGameTime();
        if (now - BondManager.getLong(p, "re_any", -1_000_000L) < GLOBAL_GAP) return false;
        if (now - BondManager.getLong(p, "re_" + pool, -1_000_000L) < cooldown) return false;
        BondManager.setLong(p, "re_any", now);
        BondManager.setLong(p, "re_" + pool, now);

        Say.sayEntry(p, Dialogue.pick(pool, tier, p.getRandom()), tier);
        if (anim != KnockerEntity.ANIM_NONE && !k.isDayHidden()) {
            k.playAnim(anim, KnockerEntity.defaultAnimTicks(anim));
        }
        return true;
    }

    // --- Forge events ---------------------------------------------------------------------------

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead.level().isClientSide) return;

        if (dead instanceof ServerPlayer sp) {
            // remembered so that the Knocker can mention it the next time it is near
            BondManager.setFlag(sp, "died", true);
            BondManager.setLong(sp, "died_at", sp.level().getGameTime());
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
    public static void onWake(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        // a moment after waking up; it may be hiding from the sun, but it was there all night
        Scheduler.later(30, () -> fire(sp, "evWake", 1200, 1, KnockerEntity.ANIM_WAVE, 24.0, true));
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        DamageSource src = event.getSource();
        if (src.is(DamageTypeTags.IS_FALL)) {
            if (event.getAmount() >= 4.0F) fire(sp, "evFall", 1800, 1, KnockerEntity.ANIM_NONE, 24.0);
        } else if (src.is(DamageTypeTags.IS_FIRE)) {
            fire(sp, "evBurn", 1200, 1, KnockerEntity.ANIM_NONE, 24.0);
        } else if (src.getEntity() instanceof Enemy && !(src.getEntity() instanceof KnockerEntity)) {
            fire(sp, "evHurt", 1500, 2, KnockerEntity.ANIM_NONE, 24.0);
        }
    }

    /** It hears its name in chat (and the words people use for it). */
    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        String msg = event.getRawText().toLowerCase(Locale.ROOT);
        if (msg.startsWith(".bond")) return;
        String pool = null;
        if (msg.contains("knocker")) pool = "evCalled";
        else if (msg.contains("creepy") || msg.contains("stalker") || msg.contains("weirdo")) pool = "evStalker";
        if (pool == null) return;

        final String chosen = pool;
        final ServerPlayer player = event.getPlayer();
        // slightly after the message itself; it hears you even if it is hiding from the sun
        Scheduler.later(25, () -> fire(player, chosen, 1200, 0, KnockerEntity.ANIM_TILT, 64.0, true));
    }
}
