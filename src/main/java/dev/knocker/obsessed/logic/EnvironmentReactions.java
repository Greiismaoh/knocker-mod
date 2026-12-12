package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.Set;

/**
 * Lo que el Knocker nota del entorno, una vez por segundo: mobs hostiles que aparecen cerca (distinta reaccion
 * para un creeper que para un zombi), cuevas oscuras, caidas desde lo alto y lo que llevas en la mano.
 * El estado es por Knocker; cada frase pasa por Reactions.fire (cooldowns, vinculo minimo, distancia...).
 */
public final class EnvironmentReactions {
    private static final double MOB_RANGE = 14.0D;

    private final Set<Integer> alerted = new HashSet<>();
    private int darkSeconds = 0;
    private boolean inCave = false;
    private String lastHeld = "";

    public void tick(KnockerEntity k, ServerLevel sl, ServerPlayer p) {
        if (p.isSpectator() || k.distanceTo(p) > 40.0D) return;
        scanMobs(k, sl, p);
        cave(k, sl, p);
        falling(k, p);
        held(k, p);
        places(k, sl, p);
        Memories.tick(k, sl, p);
        Ambience.tick(k, sl, p);
    }

    // --- hostile mobs -----------------------------------------------------------------------------

    private void scanMobs(KnockerEntity k, ServerLevel sl, ServerPlayer p) {
        if (alerted.size() > 80) alerted.clear();
        AABB box = p.getBoundingBox().inflate(MOB_RANGE);
        LivingEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box,
                x -> x instanceof Enemy && !(x instanceof KnockerEntity) && x.isAlive() && !alerted.contains(x.getId()))) {
            double d = e.distanceToSqr(p);
            if (d < best) {
                best = d;
                nearest = e;
            }
        }
        if (nearest == null) return;

        String pool;
        int anim = KnockerEntity.ANIM_ALERT;
        long cooldown = 1800L;
        if (nearest instanceof Creeper) { pool = "evCreeper"; cooldown = 900L; }
        else if (nearest instanceof Warden) { pool = "evWarden"; anim = KnockerEntity.ANIM_COVER; cooldown = 6000L; }
        else if (nearest instanceof Zombie) pool = "evZombie";
        else if (nearest instanceof AbstractSkeleton) pool = "evSkeleton";
        else if (nearest instanceof Spider) pool = "evSpider";
        else if (nearest instanceof EnderMan) { pool = "evEnderman"; anim = KnockerEntity.ANIM_STARTLE; cooldown = 3600L; }
        else if (nearest instanceof Witch) pool = "evWitch";
        else if (nearest instanceof Phantom) { pool = "evPhantom"; anim = KnockerEntity.ANIM_LOOK; cooldown = 3600L; }
        else pool = "evHostile";

        boolean said = Reactions.fire(k, p, pool, cooldown, 0, anim, 40.0D, false, nearest.position().add(0.0D, nearest.getEyeHeight(), 0.0D));
        // an ordinary comment gets one chance per mob (no nagging); danger warnings keep trying until said
        if (said || !Dialogue.has(pool) || !Reactions.isUrgent(pool)) alerted.add(nearest.getId());
    }

    // --- caves --------------------------------------------------------------------------------------

    private void cave(KnockerEntity k, ServerLevel sl, ServerPlayer p) {
        boolean dark = p.getY() < 56.0D && !sl.canSeeSky(p.blockPosition())
                && sl.getMaxLocalRawBrightness(p.blockPosition()) <= 4;
        if (dark) {
            darkSeconds++;
            if (darkSeconds >= 4 && !inCave) {
                inCave = true;
                Reactions.fire(k, p, "evCave", 5000, 0, KnockerEntity.ANIM_LOOK, 30.0D, false);
            }
        } else {
            darkSeconds = 0;
            if (inCave && sl.canSeeSky(p.blockPosition())) inCave = false;
            else if (inCave && sl.getMaxLocalRawBrightness(p.blockPosition()) > 9) inCave = false;
        }
    }

    // --- falling from high up -----------------------------------------------------------------------

    private void falling(KnockerEntity k, ServerPlayer p) {
        if (p.fallDistance > 9.0F && !p.onGround() && !p.isFallFlying() && !p.getAbilities().flying && !p.isInWater()) {
            Reactions.fire(k, p, "evFalling", 1200, 0, KnockerEntity.ANIM_STARTLE, 40.0D, false, p.position());
        }
    }

    // --- what is in your hand ---------------------------------------------------------------------

    private void held(KnockerEntity k, ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        String pool = ItemReactions.heldPool(stack, p);
        String key = pool == null ? "" : pool;
        if (key.equals(lastHeld)) return;
        if (pool != null && k.distanceTo(p) > 14.0D) return; // it has to be close enough to see it; try again later
        lastHeld = key; // one chance per change: it does not keep commenting while you hold the same thing
        if (pool == null) return;
        if (Reactions.fire(k, p, pool, 3600, 0, ItemReactions.heldAnim(pool), 14.0D, false)) {
            k.glanceAt(p.getEyePosition(), 40);
        }
    }

    // --- dangerous places ---------------------------------------------------------------------------

    private void places(KnockerEntity k, ServerLevel sl, ServerPlayer p) {
        if (sl.dimension() == Level.NETHER) {
            Reactions.fire(k, p, "evNether", 12000, 0, KnockerEntity.ANIM_ALERT, 32.0D, false);
        } else if (sl.dimension() == Level.OVERWORLD && p.getY() < -48.0D) {
            Reactions.fire(k, p, "evAbyss", 12000, 1, KnockerEntity.ANIM_LOOK, 32.0D, false);
        }
    }
}
