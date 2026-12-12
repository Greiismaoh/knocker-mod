package dev.knocker.obsessed.logic;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Dormir con el Knocker cerca.
 *
 * Al empezar a dormir se decide como fue la noche (escenario) y se guarda en el jugador; al despertar, la linea
 * depende del escenario, del vinculo y de la emocion del momento:
 *  - SHARED    : habia otra cama cerca de la tuya y el Knocker se acosto en ella.
 *  - BED_EMPTY : habia otra cama cerca y no la uso.
 *  - WATCHED   : se quedo de pie junto a tu cama, vigilando.
 *  - SOLO      : dormiste sin que hiciera nada especial.
 *  - FOREIGN   : dormiste en una cama lejos de tu base habitual (48+ bloques, o otra dimension).
 *  - VILLAGER  : dormiste en la cama que un aldeano tiene reclamada (dispara celos).
 * Con buen vinculo puede dejar un regalo o un rastro junto a la cama (a veces un "recuerdo" que habia guardado).
 */
@Mod.EventBusSubscriber(modid = ObsessedKnockerMod.MODID)
public final class SleepLife {
    public static final int NONE = 0;
    public static final int SOLO = 1;
    public static final int WATCHED = 2;
    public static final int SHARED = 3;
    public static final int BED_EMPTY = 4;
    public static final int FOREIGN = 5;
    public static final int VILLAGER = 6;

    private static final double[] LIE_CHANCE = {0.25D, 0.55D, 0.80D, 0.95D};
    private static final double[] WATCH_CHANCE = {0.10D, 0.45D, 0.65D, 0.85D};
    /** For beds that provoke a reaction (far away / a villager's) it shows up almost always, so it can react. */
    private static final double[] WATCH_CHANCE_TENSE = {0.50D, 0.75D, 0.90D, 1.00D};
    private static final int BED_RADIUS = 5;
    private static final double FAR_FROM_HOME = 48.0D;

    private SleepLife() {}

    // --- dormirse ----------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        if (p.tickCount % 10 != 0 || !Config.SLEEP_MECHANICS.get()) return;
        boolean sleeping = p.isSleeping();
        boolean was = BondManager.hasFlag(p, "sl_on");
        if (sleeping && !was) {
            BondManager.setFlag(p, "sl_on", true);
            onSleepStart(p);
        } else if (!sleeping && was) {
            BondManager.setFlag(p, "sl_on", false);
        }
    }

    private static void onSleepStart(ServerPlayer p) {
        if (!(p.level() instanceof ServerLevel sl)) return;
        BlockPos head = bedHead(sl, p.getSleepingPos().orElse(null));
        if (head == null) return;
        BondManager.setLong(p, "sl_bed", head.asLong());

        int tier = BondManager.getTier(p);
        RandomSource rnd = p.getRandom();
        KnockerEntity k = KnockerEntity.findAny(p.server);
        boolean near = k != null && k.isAlive() && k.level() == sl && !k.isDayHidden() && k.isIdle()
                && k.distanceTo(p) < 96.0D;

        int scenario = SOLO;
        boolean watching = false;
        boolean lying = false;
        if (isVillagerBed(sl, head)) {
            scenario = VILLAGER;
            watching = near && rnd.nextDouble() < WATCH_CHANCE_TENSE[tier];
        } else if (awayFromHome(p, sl, head)) {
            scenario = FOREIGN;
            watching = near && rnd.nextDouble() < WATCH_CHANCE_TENSE[tier];
        } else {
            BlockPos other = findOtherBed(sl, head);
            if (other != null) {
                scenario = BED_EMPTY;
                if (near && rnd.nextDouble() < LIE_CHANCE[tier] && k.lieInBed(other)) {
                    scenario = SHARED;
                    lying = true;
                }
            }
            if (!lying && near && rnd.nextDouble() < WATCH_CHANCE[tier]) {
                watching = true;
                if (scenario == SOLO) scenario = WATCHED;
            }
        }
        if (watching && !k.watchBed(head, p)) {
            if (scenario == WATCHED) scenario = SOLO;
        }
        BondManager.setLong(p, "sl_scn", scenario);

        // a whisper while you fall asleep
        final KnockerEntity knocker = k;
        if (lying) {
            Scheduler.later(70, () -> Reactions.fire(knocker, p, "sleepStartBed", 6000L, 0, KnockerEntity.ANIM_NONE, 40.0D, false));
        } else if (watching && scenario != VILLAGER && scenario != FOREIGN) {
            Scheduler.later(70, () -> Reactions.fire(knocker, p, "sleepStartWatch", 6000L, 0, KnockerEntity.ANIM_NONE, 40.0D, false));
        }
    }

    // --- despertar ---------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onWake(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel)) return;
        BondManager.setFlag(sp, "sl_on", false);
        int scenario = (int) BondManager.getLong(sp, "sl_scn", NONE);
        BondManager.setLong(sp, "sl_scn", NONE);
        BlockPos bed = BlockPos.of(BondManager.getLong(sp, "sl_bed", 0L));

        KnockerEntity k = KnockerEntity.findAny(sp.server);
        if (k != null && k.isAlive()) {
            k.getUpFromBed();
            k.endWatch();
        }
        // a moment after waking up; it may be hiding from the sun, but it was there all night
        Scheduler.later(30, () -> afterWake(sp, scenario, bed));
    }

    private static void afterWake(ServerPlayer p, int scenario, BlockPos bed) {
        if (p.hasDisconnected() || !(p.level() instanceof ServerLevel sl)) return;
        KnockerEntity k = KnockerEntity.findAny(p.server);
        if (k == null || !k.isAlive() || k.level() != sl || k.distanceTo(p) > 40.0D) return;
        if (!sl.isDay()) return; // something woke you in the middle of the night: no sweet words

        int tier = BondManager.getTier(p);
        RandomSource rnd = p.getRandom();
        Emotions.Kind emo = Emotions.kind(p);
        boolean stirred = Emotions.level(p) >= 40 && emo != Emotions.Kind.CALM;

        String pool;
        if (scenario == NONE) {
            pool = "evWake"; // the sleep mechanics are off (or it could not tell how the night went)
        } else if (scenario == VILLAGER) {
            pool = "wakeVillagerBed";
        } else if (stirred && rnd.nextFloat() < 0.6F) {
            pool = "wakeEmo" + Emotions.suffix(emo);
        } else {
            pool = switch (scenario) {
                case SHARED -> "wakeBedShared";
                case WATCHED -> "wakeWatched";
                case BED_EMPTY -> "wakeBedEmpty";
                case FOREIGN -> "wakeForeign";
                default -> rnd.nextFloat() < 0.5F ? "wakeAlone" : "evWake";
            };
        }
        int anim = (scenario == VILLAGER || scenario == FOREIGN) ? KnockerEntity.ANIM_ALERT : KnockerEntity.ANIM_WAVE;
        boolean said = Reactions.fire(k, p, pool, 1200L, 0, anim, 40.0D, true);

        if (scenario == VILLAGER) {
            // it slept somewhere that belongs to someone else: that stings
            Jealousy.trigger(p, "bed", null, Vec3.atCenterOf(bed), 36, Emotions.BIAS_TERRITORY, 0L, 0L, 96.0D);
        }
        boolean warm = scenario == SHARED || scenario == WATCHED || scenario == SOLO;
        if (said && warm && tier >= 2 && !stirred) {
            double chance = tier == 2 ? 0.35D : 0.55D;
            if (rnd.nextDouble() < chance) Scheduler.later(60, () -> leaveGift(k, p, bed, tier));
        }
    }

    /** A small gift, or just a trace, next to the bed where you slept. */
    private static void leaveGift(KnockerEntity k, ServerPlayer p, BlockPos bed, int tier) {
        if (p.hasDisconnected() || !k.isAlive() || !(p.level() instanceof ServerLevel sl)) return;
        RandomSource rnd = p.getRandom();
        ItemStack stack = Memories.takeForGift(p, rnd);
        if (stack.isEmpty()) {
            Item[] small = tier >= 3
                    ? new Item[]{Items.POPPY, Items.CORNFLOWER, Items.COOKIE, Items.BREAD, Items.GOLDEN_CARROT, Items.EMERALD}
                    : new Item[]{Items.POPPY, Items.DANDELION, Items.AZURE_BLUET, Items.BREAD, Items.APPLE, Items.COOKIE};
            stack = new ItemStack(small[rnd.nextInt(small.length)]);
        }
        Vec3 at = Vec3.atCenterOf(bed).add(0.0D, 0.7D, 0.0D);
        ItemEntity drop = new ItemEntity(sl, at.x, at.y, at.z, stack);
        drop.setDeltaMovement(0.0D, 0.12D, 0.0D);
        sl.addFreshEntity(drop);
        sl.sendParticles(ParticleTypes.SOUL, at.x, at.y + 0.2D, at.z, 6, 0.3D, 0.2D, 0.3D, 0.01D);
        Reactions.fire(k, p, "wakeGift", 0L, 2, KnockerEntity.ANIM_NONE, 48.0D, true);
    }

    // --- camas -------------------------------------------------------------------------------------

    /** The block of the pillow end of the bed (what villagers and the game use as "the bed"). */
    @Nullable
    private static BlockPos bedHead(ServerLevel sl, @Nullable BlockPos pos) {
        if (pos == null) return null;
        BlockState st = sl.getBlockState(pos);
        if (!(st.getBlock() instanceof BedBlock)) return null;
        return st.getValue(BedBlock.PART) == BedPart.FOOT ? pos.relative(st.getValue(BedBlock.FACING)) : pos;
    }

    /** True if a villager has this bed as its home (it is "theirs"). */
    private static boolean isVillagerBed(ServerLevel sl, BlockPos head) {
        AABB area = new AABB(head).inflate(48.0D, 24.0D, 48.0D);
        for (Villager v : sl.getEntitiesOfClass(Villager.class, area)) {
            Optional<GlobalPos> home = v.getBrain().getMemory(MemoryModuleType.HOME);
            if (home.isPresent() && home.get().dimension() == sl.dimension() && home.get().pos().equals(head)) return true;
        }
        return false;
    }

    /** Another free bed close to this one (for the Knocker to lie in). */
    @Nullable
    private static BlockPos findOtherBed(ServerLevel sl, BlockPos head) {
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(head.offset(-BED_RADIUS, -1, -BED_RADIUS), head.offset(BED_RADIUS, 1, BED_RADIUS))) {
            if (q.equals(head)) continue;
            BlockState st = sl.getBlockState(q);
            if (!(st.getBlock() instanceof BedBlock) || st.getValue(BedBlock.PART) != BedPart.HEAD
                    || st.getValue(BedBlock.OCCUPIED)) continue;
            double d = q.distSqr(head);
            if (d < bestD) {
                bestD = d;
                best = q.immutable();
            }
        }
        return best;
    }

    /**
     * "Your usual base" = the bed you normally sleep in. The first bed becomes home; sleeping near it keeps it up to
     * date; a bed far away counts as foreign until you have slept there three nights in a row (then it is home).
     */
    private static boolean awayFromHome(ServerPlayer p, ServerLevel sl, BlockPos head) {
        String dim = sl.dimension().location().toString();
        if (!BondManager.hasFlag(p, "home_set")) {
            setHome(p, head, dim);
            return false;
        }
        BlockPos home = BlockPos.of(BondManager.getLong(p, "home_bed", 0L));
        boolean far = !dim.equals(BondManager.data(p).getString("home_dim"))
                || home.distSqr(head) > FAR_FROM_HOME * FAR_FROM_HOME;
        if (!far) {
            setHome(p, head, dim);
            BondManager.setLong(p, "away_streak", 0L);
            return false;
        }
        BlockPos cand = BlockPos.of(BondManager.getLong(p, "away_bed", 0L));
        long streak = BondManager.getLong(p, "away_streak", 0L);
        streak = (streak > 0L && cand.distSqr(head) < 16.0D * 16.0D) ? streak + 1L : 1L;
        BondManager.setLong(p, "away_bed", head.asLong());
        BondManager.setLong(p, "away_streak", streak);
        if (streak >= 3L) {
            setHome(p, head, dim);
            BondManager.setLong(p, "away_streak", 0L);
            return false;
        }
        return true;
    }

    private static void setHome(ServerPlayer p, BlockPos head, String dim) {
        BondManager.setFlag(p, "home_set", true);
        BondManager.setLong(p, "home_bed", head.asLong());
        BondManager.data(p).putString("home_dim", dim);
    }
}
