package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Guardian de las sombras. Si un mob hostil viene hacia ti en la oscuridad o por la espalda, y todavia no estas
 * peleando con el, el Knocker sale de las sombras junto al mob, lo empuja (y a partir de Familiar tambien lo golpea)
 * y se repliega rapido. Nunca se mete en una pelea que ya empezaste: si le pegaste a algo hace poco, o algo te
 * acaba de herir (de eso se ocupa la defensa normal), se queda quieto.
 *
 * Por vinculo: Stranger/Watched solo empujan y se alejan (frio, como si no quisiera perder lo suyo); Familiar golpea
 * una vez; Obsessed golpea dos y se queda pegado a ti. La linea de despues cambia con el vinculo y la emocion.
 */
public final class ShadowGuard {
    private static final double[] ACT_CHANCE = {0.50D, 0.70D, 0.90D, 1.00D};
    private static final double[] COOLDOWN_MULT = {1.8D, 1.3D, 1.0D, 0.7D};

    private ShadowGuard() {}

    private static boolean excluded(LivingEntity e) {
        return e instanceof Warden || e instanceof WitherBoss || e instanceof EnderDragon || e instanceof EnderMan
                || e instanceof Ghast || e instanceof Phantom || e instanceof Vex || e instanceof Blaze
                || e instanceof Shulker;
    }

    /** Called every 10 ticks by the Knocker while it is out and about. */
    public static void tick(KnockerEntity k, ServerLevel sl, ServerPlayer p) {
        if (!Config.SHADOW_GUARDIAN.get() || k.isDayHidden() || !k.isAlive() || k.level() != p.level()) return;
        if (!p.isAlive() || p.isSpectator() || p.isCreative() || k.distanceTo(p) > 40.0D) return;
        if (k.isBusy()) return;

        int tier = BondManager.getTier(p);
        long now = sl.getGameTime();
        long cd = (long) (Config.SHADOW_COOLDOWN_SECONDS.get() * 20.0D * COOLDOWN_MULT[tier]);
        if (now - BondManager.getLong(p, "sg_cd", -1_000_000L) < cd) return;

        // you are already fighting (you hit something, or something just hit you): not its moment
        if (p.tickCount - p.getLastHurtMobTimestamp() < 60 || p.tickCount - p.getLastHurtByMobTimestamp() < 60) return;

        Vec3 view = p.getViewVector(1.0F);
        double vl = Math.sqrt(view.x * view.x + view.z * view.z);
        if (vl < 1.0E-4D) vl = 1.0D;
        double vx = view.x / vl;
        double vz = view.z / vl;
        boolean dark = sl.getMaxLocalRawBrightness(p.blockPosition()) <= 7;

        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        AABB box = p.getBoundingBox().inflate(7.0D, 3.0D, 7.0D);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box,
                x -> x.isAlive() && KnockerEntity.isHostile(x) && !excluded(x))) {
            if (!(e instanceof Mob m) || m.getTarget() != p) continue; // it has to be really after you
            double d = e.distanceTo(p);
            if (d < 2.0D || d > 7.0D) continue;
            // you already hit this one, or it was hit by you recently
            if (p.getLastHurtMob() == e) continue;
            if (e.getLastHurtByMob() == p && e.tickCount - e.getLastHurtByMobTimestamp() < 100) continue;
            double dx = e.getX() - p.getX();
            double dz = e.getZ() - p.getZ();
            double dl = Math.sqrt(dx * dx + dz * dz);
            if (dl < 1.0E-4D) continue;
            boolean behind = (dx / dl) * vx + (dz / dl) * vz < -0.25D;
            if (!behind && !dark) continue;
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        if (best == null) return;

        BondManager.setLong(p, "sg_cd", now); // the cooldown starts whether it acts or not: no rolling every 10 ticks
        if (p.getRandom().nextDouble() >= ACT_CHANCE[tier]) return;

        String pool = "shadowSave";
        Emotions.Kind emo = Emotions.kind(p);
        if (emo == Emotions.Kind.POSSESSIVE || emo == Emotions.Kind.JEALOUS) pool = "shadowSavePossessive";
        else if (emo == Emotions.Kind.SAD) pool = "shadowSaveSad";
        else if (emo == Emotions.Kind.TENSE || emo == Emotions.Kind.ANNOYED) pool = "shadowSaveTense";
        k.ambush(p, best, tier, pool);
    }
}
