package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.entity.KnockerEntity;
import dev.knocker.obsessed.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AbstractGlassBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Acecho y ambiente (todo detras de la opcion nightWatch), una vez por segundo mientras esta cerca:
 *  - Mirar por una ventana desde afuera, de noche, cuando estas dentro de casa. Si lo miras, se cubre la cara.
 *  - Buscar refugio cuando llueve.
 *  - Sonidos muy suaves cuando esta cerca pero oculto, y particulas sutiles segun su emocion y su vinculo.
 * Copiar tu sneak y acercarse si te quedas AFK viven dentro de KnockerEntity (necesitan su tick).
 */
public final class Ambience {
    private static final long PEEK_COOLDOWN = 9000L; // 7.5 minutos
    private static final int PEEK_TICKS = 320;

    private Ambience() {}

    public static void tick(KnockerEntity k, ServerLevel sl, ServerPlayer p) {
        if (!Config.NIGHT_WATCH.get() || p.isSpectator()) return;
        RandomSource rnd = p.getRandom();
        subtleSounds(k, sl, p, rnd);
        if (k.isDayHidden()) return;
        particles(k, sl, p, rnd);
        if (k.isIdle()) {
            windowPeek(k, sl, p, rnd);
            rainShelter(k, sl, p, rnd);
        }
    }

    // --- ventanas -----------------------------------------------------------------------------------

    private static boolean isWindow(BlockState s) {
        return s.getBlock() instanceof AbstractGlassBlock || s.getBlock() instanceof IronBarsBlock;
    }

    private static boolean open(ServerLevel sl, BlockPos pos) {
        return sl.getBlockState(pos).getCollisionShape(sl, pos).isEmpty();
    }

    /** Roofed over, and not deep underground: "you are inside a house". */
    private static boolean indoors(ServerLevel sl, ServerPlayer p) {
        BlockPos pos = p.blockPosition();
        if (sl.canSeeSky(pos.above())) return false;
        int roof = sl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos).getY();
        return roof - pos.getY() <= 6 && roof >= pos.getY();
    }

    private static void windowPeek(KnockerEntity k, ServerLevel sl, ServerPlayer p, RandomSource rnd) {
        if (sl.isDay() || !indoors(sl, p) || rnd.nextInt(120) != 0) return;
        long now = sl.getGameTime();
        if (now - BondManager.getLong(p, "peek_cd", -1_000_000L) < PEEK_COOLDOWN) return;
        if (k.distanceTo(p) > 48.0D) return;

        BlockPos pc = p.blockPosition();
        for (int attempt = 0; attempt < 30; attempt++) {
            BlockPos w = pc.offset(rnd.nextInt(19) - 9, rnd.nextInt(4) - 1, rnd.nextInt(19) - 9);
            if (!isWindow(sl.getBlockState(w))) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos outside = w.relative(d);
                BlockPos inside = w.relative(d.getOpposite());
                if (!open(sl, outside) || !open(sl, inside)) continue;
                if (!sl.canSeeSky(outside) || sl.canSeeSky(inside)) continue; // outside open air, inside roofed
                BlockPos stand = KnockerEntity.findGround(sl, outside.getX(), w.getY(), outside.getZ());
                if (stand == null || Math.abs(stand.getY() - w.getY()) > 1) continue;
                BondManager.setLong(p, "peek_cd", now);
                if (k.startPeek(stand, p, PEEK_TICKS)) {
                    int tier = BondManager.getTier(p);
                    if (tier >= 1 && rnd.nextBoolean()) {
                        // a soft tap on the glass a moment after it appears
                        Scheduler.later(30, () -> sl.playSound(null, w, ModSounds.WINDOW.get(), SoundSource.HOSTILE, 0.5F, 1.0F));
                    }
                }
                return;
            }
        }
    }

    // --- lluvia -------------------------------------------------------------------------------------

    private static void rainShelter(KnockerEntity k, ServerLevel sl, ServerPlayer p, RandomSource rnd) {
        if (!sl.isRaining() || BondManager.getTier(p) < 1 || !sl.isRainingAt(k.blockPosition())) return;
        if (rnd.nextInt(5) != 0 || k.distanceTo(p) > 32.0D) return;
        long now = sl.getGameTime();
        if (now - BondManager.getLong(p, "shelter_cd", -1_000_000L) < 2400L) return;
        BlockPos pc = p.blockPosition();
        for (int attempt = 0; attempt < 24; attempt++) {
            BlockPos g = KnockerEntity.findGround(sl, pc.getX() + rnd.nextInt(17) - 8, pc.getY(), pc.getZ() + rnd.nextInt(17) - 8);
            if (g == null || sl.canSeeSky(g) || sl.isRainingAt(g)) continue;
            BondManager.setLong(p, "shelter_cd", now);
            k.seekShelter(g, 400);
            Reactions.fire(k, p, "evRainShelter", 6000L, 1, KnockerEntity.ANIM_NONE, 32.0D, false);
            return;
        }
    }

    // --- sonidos y particulas -----------------------------------------------------------------------

    /** Faint noises from somewhere in the dark or behind a wall, when it is near but you cannot see it. */
    private static void subtleSounds(KnockerEntity k, ServerLevel sl, ServerPlayer p, RandomSource rnd) {
        double d = k.distanceTo(p);
        if (d < 4.0D || d > 14.0D || BondManager.getTier(p) < 1 || rnd.nextInt(35) != 0) return;
        boolean hidden = k.isDayHidden() || !k.hasLineOfSight(p);
        if (!hidden) return;
        SoundEvent s;
        float vol = 0.25F;
        float pitch = 0.7F + rnd.nextFloat() * 0.3F;
        switch (rnd.nextInt(4)) {
            case 0 -> s = SoundEvents.STONE_STEP;
            case 1 -> s = SoundEvents.WOOD_STEP;
            case 2 -> s = SoundEvents.GRAVEL_STEP;
            default -> {
                s = ModSounds.BREATH.get();
                vol = 0.2F;
            }
        }
        sl.playSound(null, k.blockPosition(), s, SoundSource.HOSTILE, vol, pitch);
    }

    private static void particles(KnockerEntity k, ServerLevel sl, ServerPlayer p, RandomSource rnd) {
        if (k.distanceTo(p) > 24.0D || rnd.nextInt(3) != 0) return;
        Emotions.Kind kind = Emotions.kind(p);
        int tier = BondManager.getTier(p);
        ParticleOptions part = null;
        int count = 1;
        double y = 1.9D;
        switch (kind) {
            case TENSE -> {
                part = ParticleTypes.ASH;
                count = 3;
            }
            case ANNOYED -> part = ParticleTypes.SMOKE;
            case SAD -> {
                part = ParticleTypes.FALLING_WATER;
                y = 1.6D;
            }
            case JEALOUS -> {
                part = ParticleTypes.SMOKE;
                count = 2;
            }
            case POSSESSIVE -> {
                part = ParticleTypes.SOUL;
                count = 2;
            }
            default -> {
                // calm: only the closest bonds leave a faint trace
                if (tier == 3 && rnd.nextInt(3) == 0) part = ParticleTypes.SOUL;
                else if (tier == 2 && rnd.nextInt(5) == 0) part = ParticleTypes.ASH;
            }
        }
        if (part == null) return;
        sl.sendParticles(part, k.getX(), k.getY() + y, k.getZ(), count, 0.25D, 0.15D, 0.25D, 0.005D);
    }
}
