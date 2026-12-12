package dev.knocker.obsessed.entity;

import dev.knocker.obsessed.Config;
import dev.knocker.obsessed.logic.BondManager;
import dev.knocker.obsessed.logic.MenuActions;
import dev.knocker.obsessed.logic.Lang;
import dev.knocker.obsessed.logic.Reactions;
import dev.knocker.obsessed.logic.RomanceManager;
import dev.knocker.obsessed.logic.Dialogue;
import dev.knocker.obsessed.logic.Emotions;
import dev.knocker.obsessed.logic.Memories;
import dev.knocker.obsessed.logic.ShadowGuard;
import dev.knocker.obsessed.logic.EnvironmentReactions;
import dev.knocker.obsessed.logic.ItemReactions;
import dev.knocker.obsessed.logic.Say;
import dev.knocker.obsessed.logic.Scheduler;
import dev.knocker.obsessed.network.ModNetwork;
import dev.knocker.obsessed.network.ShakePacket;
import dev.knocker.obsessed.network.TintPacket;
import dev.knocker.obsessed.network.HugCamPacket;
import dev.knocker.obsessed.registry.ModEntities;
import dev.knocker.obsessed.registry.ModSounds;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;

import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/**
 * The Knocker.
 *
 * Behaviour summary (ported from the Bedrock add-on):
 *  - There is only ever one (natural spawns are blocked while one exists, and before day 2).
 *  - By day it is invisible and harmless.
 *  - If a player is looking straight at it, it freezes. When nobody looks, it creeps closer
 *    (distance depends on the bond tier), and at higher tiers may jumpscare a lone player.
 *  - Bond tiers: 0 Stranger, 1 Watched, 2 Familiar, 3 Obsessed. Obsessed guards its player.
 *  - It knocks on doors near the player, leaves gifts when it is fond of you, and speaks.
 *  - "Help" in the Whisper menu sends it berserk for 20 seconds.
 */
public class KnockerEntity extends Monster {
    private static final int STALK_MAX_DISTANCE = 40;
    private static final int STALK_REPOSITION_CD = 80;
    private static final double JUMPSCARE_RANGE = 5.0;
    private static final long JUMPSCARE_COOLDOWN = 4800L;
    private static final String[] JUMPSCARE_LINES = {"Found you.", "Right here.", "Did I scare you?", "Boo."};

    // --- animations (synced to the client so the renderer can pose the model) ------------------
    public static final int ANIM_NONE = 0;
    public static final int ANIM_HUG = 1;
    public static final int ANIM_WAVE = 2;
    public static final int ANIM_SHY = 3;
    public static final int ANIM_HAND = 4;
    public static final int ANIM_GIFT = 5;
    public static final int ANIM_TILT = 6;
    /** Se cubre la cabeza con los brazos (truenos, rayos, explosiones). */
    public static final int ANIM_COVER = 7;
    /** Mira alrededor, a un lado y al otro (lluvia, cuevas oscuras, anochecer). */
    public static final int ANIM_LOOK = 8;
    /** Sobresalto: se echa hacia atras de golpe. */
    public static final int ANIM_STARTLE = 9;
    /** Cabeza baja, hombros caidos (muertes, heridas, tristeza). */
    public static final int ANIM_SAD = 10;
    /** Postura de alerta: cuerpo tenso, manos arriba (mobs hostiles cerca, armas). */
    public static final int ANIM_ALERT = 11;

    private static final EntityDataAccessor<Integer> DATA_ANIM =
            SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ANIM_LEN =
            SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);

    // --- state ---------------------------------------------------------------------------
    private boolean bypass = false;     // summoned / egg / menu: ignores the natural-spawn rules
    private boolean dayHidden = false;
    private boolean frozen = false;
    private boolean wasWatched = false;
    private long lastReposition = -100000L;
    private int rushTicks = 0;
    private int berserkTicks = 0;
    private int hitCooldown = 0;
    private int threatCooldown = 0;
    private int knockCooldown = 600;
    private int giftVisits = 0;
    private int giftLineIndex = 0;
    private int tierCache = 0;
    private int spawnSoundDelay = -1;
    private int touchCooldown = 0;
    private int lastProtectedPlayerHurtTimestamp = -1;
    private int defendTicks = 0;
    /** Lo que de verdad ataco al jugador o al Knocker: es objetivo valido aunque no sea un monstruo. */
    @Nullable private LivingEntity defendTarget = null;

    // mirada: hacia donde mira cuando pasa algo cerca (rayo, mob hostil, caida...)
    private int glanceTicks = 0;
    @Nullable private Vec3 glancePos = null;
    // reacciones al entorno
    private final EnvironmentReactions env = new EnvironmentReactions();

    // animation bookkeeping
    private int animTicksLeft = 0;   // server: ticks until the current animation ends
    private int animStartTick = 0;   // client: tickCount at which the current animation began

    // living-world reactions (time of day, weather, how the nearest player is doing)
    private long prevDayTime = -1L;
    private boolean weatherKnown = false;
    private boolean wasRaining = false;
    private boolean wasThundering = false;
    private int idleSeconds = 0;
    private Vec3 lastWatchPos = null;

    // romance
    private ServerPlayer partnerRef = null;
    private int romanceStage = -1;
    private int loveTimer = 0;
    private int companionTicks = 0;
    private java.util.UUID companionId = null;
    private boolean companionIsDate = false;
    private int dateGain = 0;

    // --- 1.8.0 state ---
    private static final int ATT_NONE = 0;
    private static final int ATT_STARE = 1;     // stands still staring at something
    private static final int ATT_HOVER = 2;     // stays very close to the player, watching
    private static final int ATT_WITHDRAW = 3;  // keeps its distance, looks away
    private int attitude = ATT_NONE;
    private int attitudeTicks = 0;
    private int attitudeNext = ATT_NONE;
    private int attitudeNextTicks = 0;
    @Nullable private Vec3 attitudeFocus = null;
    // lying in a bed next to the sleeping player
    private int lyingTicks = 0;
    // picking up a keepsake the player left behind
    @Nullable private ItemEntity collectItem = null;
    @Nullable private java.util.UUID collectFor = null;
    private String collectKind = "thing";
    private int collectTicks = 0;
    // hiding from the rain
    @Nullable private BlockPos shelterPos = null;
    private int shelterTicks = 0;
    // watching through a window
    private int peekTicks = 0;
    @Nullable private java.util.UUID peekFor = null;
    // AFK player: it creeps closer
    private int afkSeconds = 0;
    private double afkClose = 0.0D;
    private boolean afkLineDone = false;
    private int mimicTicks = 0;

    public KnockerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        this.setPersistenceRequired();
        if (this.getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 200.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.24D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ATTACK_DAMAGE, 9.0D);
    }

    // --- animation sync ---------------------------------------------------------------------

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_ANIM, ANIM_NONE);
        this.entityData.define(DATA_ANIM_LEN, 1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_ANIM.equals(key)) {
            this.animStartTick = this.tickCount;
        }
    }

    public int getAnim() {
        return this.entityData.get(DATA_ANIM);
    }

    public int getAnimLength() {
        return Math.max(1, this.entityData.get(DATA_ANIM_LEN));
    }

    /** Client side: the tickCount at which the current animation started. */
    public int getAnimStartTick() {
        return animStartTick;
    }

    /** Server side: plays a pose / gesture for 'ticks' ticks (the renderer reads it from synced data). */
    public void playAnim(int id, int ticks) {
        if (level().isClientSide || lyingTicks > 0) return;
        this.animTicksLeft = Math.max(1, ticks);
        this.entityData.set(DATA_ANIM_LEN, this.animTicksLeft);
        this.entityData.set(DATA_ANIM, id);
    }

    public void stopAnim() {
        if (level().isClientSide) return;
        this.animTicksLeft = 0;
        this.entityData.set(DATA_ANIM, ANIM_NONE);
    }

    /** How long each short gesture lasts. */
    public static int defaultAnimTicks(int anim) {
        return switch (anim) {
            case ANIM_WAVE -> 50;
            case ANIM_SHY -> 70;
            case ANIM_GIFT -> 40;
            case ANIM_TILT -> 60;
            case ANIM_COVER -> 70;
            case ANIM_LOOK -> 80;
            case ANIM_STARTLE -> 26;
            case ANIM_SAD -> 90;
            case ANIM_ALERT -> 70;
            default -> 40;
        };
    }

    /** Mira hacia un punto durante 'ticks' ticks (ojos y cabeza); sirve para seguir con la mirada lo que pasa. */
    public void glanceAt(Vec3 pos, int ticks) {
        if (level().isClientSide || pos == null) return;
        this.glancePos = pos;
        this.glanceTicks = Math.max(this.glanceTicks, ticks);
    }

    /** Mueve la cabeza hacia lo que mira (se llama cada tick del servidor). */
    private void tickGlance() {
        if (glanceTicks <= 0 || glancePos == null) return;
        glanceTicks--;
        getLookControl().setLookAt(glancePos.x, glancePos.y, glancePos.z, 40.0F, 40.0F);
        if (glanceTicks == 0) glancePos = null;
    }

    /** A small gesture that goes with something the player just said in the menu. */
    public static void gesture(ServerPlayer p, String category, int tier) {
        KnockerEntity k = findAny(p.server);
        if (k == null || !k.isAlive() || k.level() != p.level() || k.dayHidden || k.distanceTo(p) > 32.0) return;
        if (k.companionTicks > 0 || k.rushTicks > 0 || k.berserkTicks > 0) return;
        int anim = switch (category) {
            case "hello", "goodbye" -> tier >= 1 ? ANIM_WAVE : ANIM_NONE;
            case "iLoveYou", "iMissYou", "missedYou", "thankYou", "stayWithMe", "comeCloser", "beenThinking",
                 "areYouLonely", "singSomething", "thinkOfMe" -> tier >= 2 ? ANIM_SHY : ANIM_NONE;
            case "imSad", "iDied", "needYou", "iHateYou" -> ANIM_SAD;
            case "whereAreWe", "whatNow", "lookAtThis", "talkRain", "whatTime" -> ANIM_LOOK;
            case "talkCreeper", "talkZombie", "beCareful" -> ANIM_ALERT;
            case "compliment", "friend", "imHappy", "howAreYou" -> tier >= 1 ? ANIM_SHY : ANIM_TILT;
            case "goodMorning", "goodNight", "letsGo", "waitForMe", "iDidIt" -> tier >= 1 ? ANIM_WAVE : ANIM_NONE;
            case "whoAreYou", "areYouReal", "whyMe", "tellTrue", "whatAreYou", "doYouSleep", "rememberName",
                 "rememberLooks", "tellSecret", "afraidOf", "trustYou", "likeNight", "tellJoke" -> ANIM_TILT;
            default -> ANIM_NONE;
        };
        if (anim != ANIM_NONE) k.playAnim(anim, defaultAnimTicks(anim));
    }

    // --- registry helpers -----------------------------------------------------------------

    /** Returns any loaded Knocker in any dimension, or null. */
    @Nullable
    public static KnockerEntity findAny(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            List<? extends KnockerEntity> found = level.getEntities(ModEntities.KNOCKER.get(), Entity::isAlive);
            if (!found.isEmpty()) return found.get(0);
        }
        return null;
    }

    /** Looks for a standable spot around (x, y, z). */
    @Nullable
    public static BlockPos findGround(ServerLevel level, int x, int y, int z) {
        for (int dy = 4; dy >= -8; dy--) {
            BlockPos pos = new BlockPos(x, y + dy, z);
            if (!level.hasChunkAt(pos)) return null;
            BlockPos below = pos.below();
            if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                    && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                    && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                    && level.getFluidState(pos).isEmpty()) {
                return pos;
            }
        }
        return null;
    }

    public void setBypass(boolean value) {
        this.bypass = value;
    }

    public void startBerserk(int ticks) {
        this.berserkTicks = ticks;
        this.frozen = false;
        this.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        this.removeEffect(MobEffects.INVISIBILITY);
    }

    public boolean isDayHidden() {
        return dayHidden;
    }

    private boolean isPartner(Player p) {
        return partnerRef != null && p != null && p.getUUID().equals(partnerRef.getUUID());
    }

    /** Spawns a few heart particles above the Knocker. */
    public void hearts(int count) {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HEART, getX(), getY() + 2.0, getZ(), count, 0.35, 0.25, 0.35, 0.0);
        }
    }

    /** It stays by the player's side (hand holding / night date) and ignores the stare rule. */
    public void startCompanion(ServerPlayer p, int ticks, boolean date) {
        companionTicks = ticks;
        companionId = p.getUUID();
        companionIsDate = date;
        dateGain = 0;
        frozen = false;
        removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        removeEffect(MobEffects.INVISIBILITY);
        hearts(5);
        playAnim(ANIM_HAND, ticks); // reaches a hand out toward the player while they walk together
    }

    /** Steps in front of the player and hugs them: open arms, wrap around, hold, let go. */
    public void hug(ServerPlayer p) {
        if (level() instanceof ServerLevel sl) {
            Vec3 dir = p.getViewVector(1.0F);
            double flat = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
            if (flat < 1.0E-4) flat = 1.0;
            BlockPos ground = findGround(sl, Mth.floor(p.getX() + (dir.x / flat) * 1.1), Mth.floor(p.getY()),
                    Mth.floor(p.getZ() + (dir.z / flat) * 1.1));
            if (ground != null) relocate(ground, p);
        }
        startCompanion(p, 100, false);
        playAnim(ANIM_HUG, 100);
        hearts(10);
        hugSequence(p);
        hugEmotion(p);
    }

    /**
     * El abrazo cambia segun lo que siente: enojado/celoso (rojo oscuro, sin curar), triste (azul oscuro),
     * curativo (verde suave, si estas herido) o normal (rosado). La pantalla se tine y se oscurece un poco.
     */
    private void hugEmotion(ServerPlayer p) {
        ModNetwork.sendTo(p, new HugCamPacket(100));
        int mood = RomanceManager.mood(p);
        boolean hurt = p.getHealth() < p.getMaxHealth() - 1.0F;
        // rgb, alpha, vineta  (animacion de 100 ticks: sube 14, mantiene 64, baja 22)
        if (mood == RomanceManager.ANGRY) {
            ModNetwork.sendTo(p, new TintPacket(0xB0001C, 0.85F, 0.55F, 14, 64, 22));   // celoso: rojo oscuro
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1, false, false));
        } else if (mood == RomanceManager.SAD) {
            ModNetwork.sendTo(p, new TintPacket(0x1A2A6A, 0.80F, 0.60F, 14, 64, 22));   // triste: azul oscuro
        } else if (hurt) {
            ModNetwork.sendTo(p, new TintPacket(0x58F0A0, 0.70F, 0.25F, 14, 64, 22));   // curativo: verde suave
            Scheduler.later(34, () -> {
                if (isRemoved() || !isAlive() || p.hasDisconnected()) return;
                p.heal(6.0F);
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1, false, true));
                if (level() instanceof ServerLevel sl2) {
                    sl2.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1.0D, p.getZ(),
                            14, 0.4D, 0.6D, 0.4D, 0.0D);
                }
            });
        } else {
            ModNetwork.sendTo(p, new TintPacket(0xFF5C92, 0.75F, 0.30F, 14, 64, 22));   // normal: rosado
        }
    }

    /** Appears nearby for a romantic night event. */
    public void appearBeside(ServerPlayer p) {
        teleportRing(p, 2.5, 4.0);
        hearts(3);
    }

    /** The sounds and particles that go with the hug pose (timed to match KnockerModel's keyframes). */
    private void hugSequence(ServerPlayer p) {
        if (!(level() instanceof ServerLevel sl)) return;
        // arms open
        sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.8F, 1.4F);
        // arms close around the player
        Scheduler.later(12, () -> {
            if (isRemoved() || !isAlive() || p.hasDisconnected()) return;
            sl.playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.NEUTRAL, 0.9F, 0.8F);
            Vec3 mid = position().add(p.position()).scale(0.5D);
            sl.sendParticles(ParticleTypes.HEART, mid.x, mid.y + 1.4D, mid.z, 8, 0.3D, 0.3D, 0.3D, 0.0D);
        });
        // a soft lub-dub while they hold each other
        for (int t : new int[]{34, 40, 68, 74}) {
            Scheduler.later(t, () -> {
                if (isRemoved() || !isAlive() || p.hasDisconnected()) return;
                sl.playSound(null, blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.NEUTRAL, 0.45F, 1.1F);
            });
        }
        Scheduler.later(55, () -> {
            if (!isRemoved() && isAlive()) hearts(4);
        });
        // letting go
        Scheduler.later(92, () -> {
            if (isRemoved() || !isAlive()) return;
            sl.playSound(null, blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.NEUTRAL, 0.6F, 1.1F);
            hearts(3);
        });
    }

    @Nullable
    private ServerPlayer companion(ServerLevel sl) {
        if (companionId == null) return null;
        return sl.getServer().getPlayerList().getPlayer(companionId);
    }

    // --- 1.8.0: public API used by the logic classes ------------------------------------------------

    /** Hostile in the sense of the safety rules (never villagers, golems, tame pets, calm neutrals...). */
    public static boolean isHostile(LivingEntity e) {
        return isHostileMob(e);
    }

    /** Doing something of its own (fighting, lying down, walking to an item...). */
    public boolean isBusy() {
        return rushTicks > 0 || berserkTicks > 0 || companionTicks > 0 || defendTicks > 0 || lyingTicks > 0
                || peekTicks > 0 || collectItem != null || shelterTicks > 0 || getTarget() != null;
    }

    /** Free to start something new: not busy and not in the middle of an emotional moment. */
    public boolean isIdle() {
        return !isBusy() && attitudeTicks <= 0;
    }

    private boolean combatActive() {
        return defendTicks > 0 || rushTicks > 0 || berserkTicks > 0;
    }

    /** Movement goals (approaching the player) must stand down. */
    private boolean movementLocked() {
        return dayHidden || frozen || companionTicks > 0 || lyingTicks > 0 || peekTicks > 0 || shelterTicks > 0
                || collectItem != null
                || (attitudeTicks > 0 && (attitude == ATT_STARE || attitude == ATT_WITHDRAW));
    }

    private void startAttitude(int att, int ticks, @Nullable Vec3 focus, int anim) {
        attitude = att;
        attitudeTicks = ticks;
        attitudeFocus = focus;
        attitudeNext = ATT_NONE;
        attitudeNextTicks = 0;
        frozen = false;
        removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (anim != ANIM_NONE) playAnim(anim, defaultAnimTicks(anim));
    }

    /**
     * What its emotion looks like: tension = stares at what bothered it; annoyance = turns away and keeps its
     * distance; sadness = head down, drifts away; jealousy = stares, then stays close watching you;
     * possessiveness = glued to you, tense.
     */
    public void showEmotion(Emotions.Kind kind, @Nullable Vec3 focus) {
        if (level().isClientSide || dayHidden || lyingTicks > 0 || isBusy()) return;
        switch (kind) {
            case TENSE -> startAttitude(ATT_STARE, 70, focus, ANIM_ALERT);
            case ANNOYED -> startAttitude(ATT_WITHDRAW, 160, focus, ANIM_NONE);
            case SAD -> startAttitude(ATT_WITHDRAW, 120, null, ANIM_SAD);
            case JEALOUS -> {
                startAttitude(ATT_STARE, 60, focus, ANIM_ALERT);
                attitudeNext = ATT_HOVER;
                attitudeNextTicks = 180;
            }
            case POSSESSIVE -> startAttitude(ATT_HOVER, 280, null, ANIM_ALERT);
            default -> {
            }
        }
    }

    private void tickAttitude(ServerLevel sl) {
        if (attitudeTicks <= 0) return;
        ServerPlayer p = nearestServerPlayer(sl, 48.0);
        if (p == null || dayHidden || combatActive() || lyingTicks > 0) {
            attitudeTicks = 0;
            attitudeNext = ATT_NONE;
            return;
        }
        attitudeTicks--;
        switch (attitude) {
            case ATT_STARE -> {
                getNavigation().stop();
                Vec3 f = attitudeFocus != null ? attitudeFocus : p.getEyePosition();
                getLookControl().setLookAt(f.x, f.y, f.z, 40.0F, 40.0F);
            }
            case ATT_HOVER -> getLookControl().setLookAt(p, 40.0F, 40.0F); // ApproachPlayerGoal closes the distance
            case ATT_WITHDRAW -> {
                if (tickCount % 10 == 0) {
                    if (distanceTo(p) < 8.0) stepAway(sl, p, 10.0);
                    else getNavigation().stop();
                }
                Vec3 f = attitudeFocus != null ? attitudeFocus
                        : new Vec3(getX() + (getX() - p.getX()), getEyeY() - 0.9, getZ() + (getZ() - p.getZ()));
                getLookControl().setLookAt(f.x, f.y, f.z, 25.0F, 25.0F);
            }
            default -> {
            }
        }
        if (attitudeTicks <= 0) {
            if (attitudeNext != ATT_NONE) {
                attitude = attitudeNext;
                attitudeTicks = attitudeNextTicks;
                attitudeFocus = null;
                attitudeNext = ATT_NONE;
            } else {
                attitude = ATT_NONE;
                attitudeFocus = null;
            }
        }
    }

    private void stepAway(ServerLevel sl, Player from, double dist) {
        Vec3 dir = position().subtract(from.position());
        double flat = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        if (flat < 1.0E-4) return;
        BlockPos g = findGround(sl, Mth.floor(getX() + dir.x / flat * dist), Mth.floor(getY()),
                Mth.floor(getZ() + dir.z / flat * dist));
        if (g != null) getNavigation().moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, 1.1D);
    }

    /** Ends a long stare (the vigil next to a sleeping player). */
    public void endWatch() {
        if (attitude == ATT_STARE && attitudeTicks > 100) {
            attitudeTicks = 0;
            attitudeNext = ATT_NONE;
            attitude = ATT_NONE;
        }
    }

    // --- lying in a bed -----------------------------------------------------------------------------

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || lyingTicks > 0;
    }

    /** Lies down in the given bed (the head block) like a sleeping villager. */
    public boolean lieInBed(BlockPos head) {
        if (!(level() instanceof ServerLevel sl) || !isIdle() || dayHidden) return false;
        if (!(sl.getBlockState(head).getBlock() instanceof net.minecraft.world.level.block.BedBlock)) return false;
        getNavigation().stop();
        removeEffect(MobEffects.INVISIBILITY);
        removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        frozen = false;
        stopAnim();
        lyingTicks = 6000;
        startSleeping(head);
        return true;
    }

    /** Gets out of bed (if it was in one) and stands up beside it. */
    public void getUpFromBed() {
        if (level().isClientSide) return;
        boolean was = lyingTicks > 0 || isSleeping();
        lyingTicks = 0;
        if (was && isSleeping()) stopSleeping();
    }

    private void tickLying(ServerLevel sl) {
        if (isSleeping() && lyingTicks <= 0 && tickCount > 5) { // restored from a save while asleep
            stopSleeping();
            return;
        }
        if (lyingTicks <= 0) return;
        if (!isSleeping()) { // something woke it (a hit, the bed broke...)
            lyingTicks = 0;
            return;
        }
        getNavigation().stop();
        if (--lyingTicks <= 0) {
            getUpFromBed();
            return;
        }
        if (tickCount % 40 == 0 && lyingTicks < 5900) {
            boolean anySleeper = false;
            for (ServerPlayer sp : sl.players()) {
                if (sp.isSleeping() && sp.distanceTo(this) < 16.0) {
                    anySleeper = true;
                    break;
                }
            }
            if (!anySleeper) getUpFromBed();
        }
    }

    /** Stands beside the bed where the player sleeps, watching. */
    public boolean watchBed(BlockPos head, ServerPlayer p) {
        if (!(level() instanceof ServerLevel sl) || !isIdle() || dayHidden) return false;
        for (int attempt = 0; attempt < 10; attempt++) {
            double ang = getRandom().nextDouble() * Math.PI * 2.0;
            double r = 1.6 + getRandom().nextDouble() * 1.2;
            BlockPos g = findGround(sl, Mth.floor(head.getX() + 0.5 + Math.cos(ang) * r), head.getY(),
                    Mth.floor(head.getZ() + 0.5 + Math.sin(ang) * r));
            if (g == null || g.equals(head)) continue;
            removeEffect(MobEffects.INVISIBILITY);
            relocate(g, p);
            startAttitude(ATT_STARE, 2400, Vec3.atCenterOf(head), ANIM_NONE);
            return true;
        }
        return false;
    }

    // --- shadow guardian ---------------------------------------------------------------------------

    /**
     * Steps out of the dark beside the mob, shoves it away (and from Familiar up hits it: once, twice at Obsessed),
     * says its line and slips away again. Only called by ShadowGuard, which has already made sure it is not
     * stepping on a fight the player started.
     */
    public void ambush(ServerPlayer p, LivingEntity mob, int tier, String pool) {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 away = mob.position().subtract(p.position());
        double flat = Math.sqrt(away.x * away.x + away.z * away.z);
        if (flat < 1.0E-4) return;
        double ax = away.x / flat;
        double az = away.z / flat;
        double side = getRandom().nextBoolean() ? 1.6 : -1.6;
        BlockPos ground = findGround(sl, Mth.floor(mob.getX() + ax * 0.8 - az * side), Mth.floor(mob.getY()),
                Mth.floor(mob.getZ() + az * 0.8 + ax * side));
        if (ground == null) return;
        removeEffect(MobEffects.INVISIBILITY);
        removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        frozen = false;
        relocate(ground, null);
        lookAt(EntityAnchorArgument.Anchor.EYES, mob.getEyePosition());
        sl.playSound(null, blockPosition(), ModSounds.WHISTLE.get(), SoundSource.HOSTILE, 0.5F, 0.7F);

        int hits = tier >= 3 ? 2 : (tier == 2 ? 1 : 0);
        Scheduler.later(4, () -> shove(mob, hits > 0));
        if (hits > 1) Scheduler.later(14, () -> shove(mob, true));
        Scheduler.later(10, () -> {
            if (isRemoved() || !isAlive() || p.hasDisconnected()) return;
            Reactions.fire(this, p, pool, 0L, 0, tier >= 2 ? ANIM_ALERT : ANIM_NONE, 48.0D, false);
        });
        Scheduler.later(hits > 1 ? 26 : 18, () -> retreatAfterAmbush(p, tier));
    }

    private void shove(LivingEntity mob, boolean hit) {
        if (isRemoved() || !isAlive() || !mob.isAlive()) return;
        swing(InteractionHand.MAIN_HAND);
        if (hit) doHurtTarget(mob);
        mob.knockback(1.1D, getX() - mob.getX(), getZ() - mob.getZ());
    }

    private void retreatAfterAmbush(ServerPlayer p, int tier) {
        if (isRemoved() || !isAlive() || p.hasDisconnected() || p.level() != level()) return;
        setTarget(null);
        defendTicks = 0;
        defendTarget = null;
        addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false, false));
        if (tier >= 3) teleportRing(p, 2.5, 4.5); // protective: stays close
        else teleportBehind(p, tier <= 1 ? 14.0 : 9.0);
    }

    /** Vanishes (a short invisibility flicker) and reappears behind the player, 'dist' blocks away. */
    public void slipAway(ServerPlayer p, double dist) {
        addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false, false));
        teleportBehind(p, dist);
    }

    // --- keepsakes ----------------------------------------------------------------------------------

    public void startCollect(ItemEntity item, ServerPlayer p, String kind) {
        if (!isIdle() || dayHidden) return;
        collectItem = item;
        collectFor = p.getUUID();
        collectKind = kind;
        collectTicks = 400;
        frozen = false;
        removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        glanceAt(item.position(), 40);
        BondManager.setLong(p, "mem_cd", level().getGameTime());
    }

    private void tickCollect(ServerLevel sl) {
        if (collectItem == null) return;
        if (--collectTicks <= 0 || collectItem.isRemoved() || !collectItem.isAlive() || dayHidden || combatActive()) {
            collectItem = null;
            collectFor = null;
            return;
        }
        getLookControl().setLookAt(collectItem, 30.0F, 30.0F);
        if (distanceToSqr(collectItem) < 2.6) {
            ItemEntity it = collectItem;
            ServerPlayer p = collectFor == null ? null : sl.getServer().getPlayerList().getPlayer(collectFor);
            collectItem = null;
            collectFor = null;
            if (p != null && p.isAlive()) Memories.take(this, p, it, collectKind);
            return;
        }
        if (tickCount % 5 == 0) getNavigation().moveTo(collectItem, 1.05D);
    }

    // --- rain ---------------------------------------------------------------------------------------

    public void seekShelter(BlockPos pos, int ticks) {
        if (!isIdle() || dayHidden) return;
        shelterPos = pos;
        shelterTicks = ticks;
        frozen = false;
        removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
    }

    private void tickShelter(ServerLevel sl) {
        if (shelterTicks <= 0) return;
        if (--shelterTicks <= 0 || shelterPos == null || dayHidden || !sl.isRaining() || combatActive() || companionTicks > 0) {
            shelterTicks = 0;
            shelterPos = null;
            return;
        }
        if (distanceToSqr(shelterPos.getX() + 0.5, shelterPos.getY(), shelterPos.getZ() + 0.5) > 2.25) {
            if (tickCount % 10 == 0) getNavigation().moveTo(shelterPos.getX() + 0.5, shelterPos.getY(), shelterPos.getZ() + 0.5, 1.1D);
        } else {
            getNavigation().stop();
        }
    }

    // --- watching through a window ------------------------------------------------------------------

    /** Appears outside, facing the player through the glass. */
    public boolean startPeek(BlockPos stand, ServerPlayer p, int ticks) {
        if (!isIdle() || dayHidden) return false;
        removeEffect(MobEffects.INVISIBILITY);
        relocate(stand, p);
        peekTicks = ticks;
        peekFor = p.getUUID();
        return true;
    }

    private void tickPeek(ServerLevel sl) {
        if (peekTicks <= 0) return;
        ServerPlayer p = peekFor == null ? null : sl.getServer().getPlayerList().getPlayer(peekFor);
        if (p == null || !p.isAlive() || p.level() != level() || dayHidden || combatActive() || --peekTicks <= 0) {
            peekTicks = 0;
            peekFor = null;
            if (p != null && p.isAlive() && p.level() == level() && !dayHidden) {
                addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false, false));
                teleportBehind(p, 20.0);
            }
            return;
        }
        getNavigation().stop();
        getLookControl().setLookAt(p, 40.0F, 40.0F);
        if (tickCount % 5 == 0 && isSeenBy(p)) peekCaught(p);
    }

    /** The player looks straight at it (even through the glass). */
    private boolean isSeenBy(ServerPlayer p) {
        Vec3 to = getEyePosition().subtract(p.getEyePosition());
        double dist = to.length();
        if (dist > 14.0 || dist < 0.5) return false;
        return p.getViewVector(1.0F).dot(to.scale(1.0 / dist)) > 0.94;
    }

    /** Caught spying: covers its face, says something, then leaves, backs off or (Obsessed) stays. */
    private void peekCaught(ServerPlayer p) {
        peekTicks = 0;
        peekFor = null;
        int tier = BondManager.getTier(p);
        playAnim(ANIM_COVER, defaultAnimTicks(ANIM_COVER));
        Reactions.fire(this, p, "peekSeen", 0L, 0, ANIM_NONE, 24.0D, false);
        Scheduler.later(45, () -> {
            if (isRemoved() || !isAlive() || p.hasDisconnected() || p.level() != level()) return;
            if (tier <= 1) slipAway(p, 16.0);
            else if (tier == 2) startAttitude(ATT_WITHDRAW, 100, null, ANIM_NONE);
        });
    }

    // --- copying the player's sneak -----------------------------------------------------------------

    private void mimicStep(ServerLevel sl) {
        ServerPlayer p = nearestServerPlayer(sl, 10.0);
        boolean want = Config.NIGHT_WATCH.get() && p != null && tierCache >= 1 && p.isShiftKeyDown() && !p.isSleeping()
                && !dayHidden && lyingTicks <= 0 && isIdle() && !frozen;
        if (want) {
            mimicTicks = 3;
            if (getPose() != Pose.CROUCHING) {
                setPose(Pose.CROUCHING);
                Reactions.fire(this, p, "evMimic", 9000L, 1, ANIM_NONE, 12.0D, false);
            }
        } else if (getPose() == Pose.CROUCHING && --mimicTicks <= 0) {
            setPose(Pose.STANDING);
        }
    }

    // --- being named --------------------------------------------------------------------------------

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        if (name == null || level().isClientSide || tickCount < 40 || !(level() instanceof ServerLevel sl)) return;
        ServerPlayer p = nearestServerPlayer(sl, 12.0);
        if (p == null) return;
        if (BondManager.getTier(p) <= 1) Emotions.stir(p, 18, Emotions.BIAS_GENERAL);
        Scheduler.later(25, () -> Reactions.fire(this, p, "nameGiven", 1200L, 0, ANIM_TILT, 16.0D, true));
    }

    // --- spawning -------------------------------------------------------------------------

    @Override
    public boolean checkSpawnRules(LevelAccessor level, MobSpawnType type) {
        if (type == MobSpawnType.CHUNK_GENERATION) return false;
        if (type == MobSpawnType.NATURAL) {
            if (level.getLevelData().getGameTime() < Config.FIRST_APPEARANCE_TICKS.get()) return false;
            MinecraftServer server = level.getServer();
            if (server != null && findAny(server) != null) return false;
        }
        return super.checkSpawnRules(level, type);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.CHUNK_GENERATION) {
            this.bypass = true;
        }
        this.spawnSoundDelay = 2;
        return super.finalizeSpawn(level, difficulty, type, data, tag);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    // --- goals ----------------------------------------------------------------------------

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // This goal only runs when serverTick assigns a hostile mob that has attacked the player.
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15D, true));
        this.goalSelector.addGoal(3, new KnockDoorGoal(this));
        this.goalSelector.addGoal(4, new OpenDoorGoal(this, false));
        this.goalSelector.addGoal(5, new ApproachPlayerGoal(this));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 20.0F, 0.30F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        // Intentionally no NearestAttackableTargetGoal: never hunt nearby mobs autonomously.
    }

    /**
     * Only genuinely hostile mobs are ever fair game. Cows, sheep, villagers, pets, golems and
     * every other passive or neutral animal are left alone, even in berserk mode.
     * Neutral monsters (endermen, zombified piglins...) only count once they are actually angry.
     */
    private static boolean isHostileMob(LivingEntity e) {
        if (e instanceof Player || e instanceof KnockerEntity) return false;
        if (e instanceof AbstractVillager || e instanceof IronGolem) return false;
        if (e instanceof TamableAnimal t && t.isTame()) return false;
        if (!(e instanceof Enemy)) return false;
        if (e instanceof NeutralMob n && !n.isAngry()) return false;
        return true;
    }

    /** Algo que de verdad le hizo dano al jugador/Knocker: se le puede devolver el golpe (nunca jugadores, aldeanos ni mascotas). */
    private static boolean isFairAttacker(LivingEntity e, @Nullable Player owner) {
        if (e instanceof Player || e instanceof KnockerEntity || e instanceof AbstractVillager) return false;
        if (e instanceof TamableAnimal t && t.isTame()) return false;
        return true;
    }

    private boolean isValidDefenseTarget(LivingEntity e) {
        return isHostileMob(e) || (defendTarget != null && e == defendTarget && !(e instanceof Player));
    }

    /** Algo lo ataco a EL (monstruo, esqueleto con flechas, lo que sea): responde y no se queda quieto. */
    private void retaliate(LivingEntity attacker) {
        if (level().isClientSide || !isAlive() || attacker == this) return;
        if (!isFairAttacker(attacker, null) || !attacker.isAlive()) return;
        defendTarget = attacker;
        defendTicks = 400;
        companionTicks = 0;
        companionIsDate = false;
        frozen = false;
        dayHidden = false;
        removeEffect(MobEffects.INVISIBILITY);
        setTarget(attacker);
    }

    private boolean shouldHuntMob(LivingEntity e) {
        if (!isHostileMob(e)) return false;
        if (berserkTicks > 0) {
            return e.distanceToSqr(this) < 32.0 * 32.0;
        }
        if (romanceStage >= 2 && partnerRef != null && partnerRef.isAlive() && !dayHidden) {
            return e.distanceToSqr(partnerRef) < 24.0 * 24.0;
        }
        if (tierCache == 3 && !dayHidden) {
            return e.distanceToSqr(this) < 16.0 * 16.0;
        }
        return false;
    }

    /** Wanders freely only while Stranger / Watched; bonded Knockers stay near their player. */
    private static class GatedStrollGoal extends WaterAvoidingRandomStrollGoal {
        private final KnockerEntity knocker;

        GatedStrollGoal(KnockerEntity knocker, double speed) {
            super(knocker, speed);
            this.knocker = knocker;
        }

        @Override
        public boolean canUse() {
            return knocker.tierCache <= 1 && !knocker.frozen && super.canUse();
        }
    }

    /** Familiar / Obsessed: drift toward the player until reasonably close. */
    private static class ApproachPlayerGoal extends Goal {
        private final KnockerEntity k;
        private Player target;

        ApproachPlayerGoal(KnockerEntity k) {
            this.k = k;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        private double preferred() {
            if (k.attitudeTicks > 0 && k.attitude == ATT_HOVER) return 1.6; // jealous / possessive: right next to you
            return 2.8 - k.afkClose; // and a little closer for every moment you stay AFK
        }

        @Override
        public boolean canUse() {
            if (k.movementLocked()) return false;
            Player p = k.level().getNearestPlayer(k, 48.0);
            if (p == null || p.isSpectator()) return false;
            this.target = p;
            if (k.distanceTo(p) <= preferred()) {
                this.target = null;
                return false;
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && target.isAlive() && !target.isSpectator() && !k.movementLocked()
                    && k.distanceTo(target) > preferred() - 0.5;
        }

        @Override
        public void start() {
            k.getNavigation().moveTo(target, 1.05D);
        }

        @Override
        public void tick() {
            if (k.tickCount % 5 == 0 && k.distanceTo(target) > 3.2) k.getNavigation().moveTo(target, 1.05D);
        }

        @Override
        public void stop() {
            target = null;
        }
    }

    /** At night it walks to a door near the player and knocks on it. */
    private static class KnockDoorGoal extends Goal {
        private final KnockerEntity k;
        private BlockPos door;
        private int phase;
        private int timer;

        KnockDoorGoal(KnockerEntity k) {
            this.k = k;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (k.knockCooldown > 0 || k.dayHidden || k.frozen || k.rushTicks > 0 || k.berserkTicks > 0 || k.companionTicks > 0
                    || k.lyingTicks > 0 || k.peekTicks > 0) return false;
            if (k.getRandom().nextInt(300) != 0) return false;
            Player p = k.level().getNearestPlayer(k, 75.0);
            if (p == null || p.isSpectator()) return false;
            door = k.findDoorNear(p.blockPosition());
            return door != null;
        }

        @Override
        public boolean canContinueToUse() {
            return door != null && timer < 700 && !k.dayHidden && k.rushTicks <= 0 && k.berserkTicks <= 0;
        }

        @Override
        public void start() {
            phase = 0;
            timer = 0;
            k.getNavigation().moveTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, 1.4D);
        }

        @Override
        public void tick() {
            timer++;
            double dx = door.getX() + 0.5, dy = door.getY(), dz = door.getZ() + 0.5;
            if (phase == 0) {
                if (k.distanceToSqr(dx, dy, dz) <= 6.25D) {
                    phase = 1;
                    timer = 0;
                    k.getNavigation().stop();
                } else if (!k.frozen && k.getNavigation().isDone()) {
                    k.getNavigation().moveTo(dx, dy, dz, 1.4D);
                }
            } else {
                k.getLookControl().setLookAt(dx, dy + 1.0, dz);
                if (timer == 5 || timer == 50) {
                    k.level().playSound(null, door, ModSounds.DOOR.get(), SoundSource.HOSTILE, 2.66F, 1.0F);
                }
                if (timer >= 150) {
                    k.finishKnock();
                    door = null;
                }
            }
        }

        @Override
        public void stop() {
            k.knockCooldown = 1200;
            door = null;
        }
    }

    @Nullable
    private BlockPos findDoorNear(BlockPos center) {
        RandomSource r = getRandom();
        for (int i = 0; i < 100; i++) {
            BlockPos p = center.offset(r.nextInt(49) - 24, r.nextInt(13) - 6, r.nextInt(49) - 24);
            if (!level().hasChunkAt(p)) continue;
            BlockState s = level().getBlockState(p);
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) return p;
        }
        return null;
    }

    private void finishKnock() {
        Player p = level().getNearestPlayer(this, 75.0);
        if (p instanceof ServerPlayer sp) {
            BondManager.addBond(sp, 1);
            int tier = BondManager.getTier(sp);
            this.tierCache = tier;
            giftRoll(sp, tier);
            if (isPartner(sp) && romanceStage >= 1) leaveLoveNote(sp);
            String[] line = switch (tier) {
                case 1 -> new String[]{"I've been watching you."};
                case 2 -> new String[]{"I missed this place."};
                case 3 -> new String[]{"I can't stay away."};
                default -> null;
            };
            if (line != null && getRandom().nextInt(3) == 0) broadcastSay(line[0]);
        }
    }

    private void leaveLoveNote(ServerPlayer p) {
        net.minecraft.world.item.Item[] flowers = {Items.POPPY, Items.DANDELION, Items.BLUE_ORCHID, Items.AZURE_BLUET,
                Items.CORNFLOWER, Items.LILY_OF_THE_VALLEY, Items.ALLIUM, Items.OXEYE_DAISY, Items.PINK_TULIP};
        give(p, new ItemStack(flowers[getRandom().nextInt(flowers.length)]));
        Say.love(p, Dialogue.pick("note", romanceStage, getRandom()));
        RomanceManager.gain(p, 1);
        hearts(4);
        playAnim(ANIM_GIFT, defaultAnimTicks(ANIM_GIFT));
    }

    private void giftRoll(ServerPlayer p, int tier) {
        RandomSource r = getRandom();
        if (tier == 2) {
            if (giftVisits > 0) {
                giftVisits--;
                return;
            }
            int g = 1 + r.nextInt(8);
            ItemStack stack = switch (g) {
                case 1 -> new ItemStack(Items.BREAD, 3);
                case 2 -> new ItemStack(Items.COOKED_CHICKEN, 2);
                case 3 -> new ItemStack(Items.APPLE, 4);
                default -> ItemStack.EMPTY;
            };
            if (stack.isEmpty()) return;
            give(p, stack);
            playAnim(ANIM_GIFT, defaultAnimTicks(ANIM_GIFT));
            broadcastSay("I thought you might be hungry.");
            if (g == 2) broadcastSay("Don't read into it.");
            giftVisits = 8;
        } else if (tier == 3) {
            int g = 1 + r.nextInt(5);
            List<ItemStack> items = new ArrayList<>();
            switch (g) {
                case 1 -> {
                    items.add(new ItemStack(Items.EMERALD, 1));
                    items.add(new ItemStack(Items.GOLDEN_APPLE, 1));
                }
                case 2 -> {
                    items.add(new ItemStack(Items.DIAMOND, 1));
                    items.add(new ItemStack(Items.COOKED_BEEF, 3));
                }
                case 3 -> {
                    items.add(new ItemStack(Items.ENDER_PEARL, 2));
                    items.add(new ItemStack(Items.BREAD, 4));
                }
                default -> {
                }
            }
            if (items.isEmpty()) return;
            for (ItemStack s : items) give(p, s);
            playAnim(ANIM_GIFT, defaultAnimTicks(ANIM_GIFT));
            String[] lines = {"I left something for you.", "I know what you need.",
                    "Don't say I never gave you anything.", "I was thinking about you.", "Take it."};
            broadcastSay(lines[giftLineIndex % lines.length]);
            giftLineIndex++;
        }
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    // --- interaction & damage ---------------------------------------------------------------

    /**
     * Right click opens the Whisper menu (as always).
     * Sneak + right click with a flower, sweet or any food offers it as a gift;
     * sneak + right click with an empty hand touches it.
     */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp) {
            ItemStack held = sp.getItemInHand(hand);
            if (sp.isShiftKeyDown() && held.isEmpty()) {
                touch(sp);
            } else if (sp.isShiftKeyDown() && offerGift(sp, held)) {
                // gift handled
            } else {
                MenuActions.openMenu(sp, 0);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Hand over a flower / sweet / food / any item it has an opinion about. False = it would not take it. */
    private boolean offerGift(ServerPlayer sp, ItemStack held) {
        if (dayHidden || held.isEmpty()) return false;
        boolean love = RomanceManager.isLoveGift(held);
        ItemReactions.Gift gift = love ? null : ItemReactions.gift(held);
        if (!love && gift == null) return false;

        long now = level().getGameTime();
        if (now - BondManager.getLong(sp, "hand_gift", -1_000_000L) < 600L) {
            sp.displayClientMessage(Component.literal(Lang.t("\u00a77It's still holding your last gift.")), true);
            return true;
        }
        BondManager.setLong(sp, "hand_gift", now);

        int tier = BondManager.getTier(sp);
        RandomSource r = getRandom();
        glanceAt(sp.getEyePosition(), 60);
        if (love) {
            if (!sp.getAbilities().instabuild) held.shrink(1);
            BondManager.addBond(sp, 3);
            Emotions.soothe(sp, 30);
            hearts(6);
            level().playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.9F, 1.3F);
            if (isPartner(sp) && romanceStage >= 0) {
                Say.love(sp, Dialogue.pick("gift", romanceStage, r));
                RomanceManager.gain(sp, 5);
            } else {
                Say.sayEntry(sp, Dialogue.pick(Dialogue.has("giftFlower") ? "giftFlower" : "giftLove", tier, r), tier);
            }
            playAnim(ANIM_SHY, defaultAnimTicks(ANIM_SHY));
        } else {
            // keeps the item if it refuses it (totems, weapons); otherwise takes one
            boolean edible = held.getItem().isEdible(); // read before shrinking: an emptied stack reads as air
            if (gift.consume() && !sp.getAbilities().instabuild) held.shrink(1);
            if (gift.bond() > 0) {
                BondManager.addBond(sp, gift.bond());
                Emotions.soothe(sp, 15);
            }
            if (gift.hearts() > 0) hearts(gift.hearts());
            if (gift.consume()) {
                level().playSound(null, blockPosition(),
                        edible ? SoundEvents.GENERIC_EAT : SoundEvents.ITEM_PICKUP,
                        SoundSource.NEUTRAL, 0.8F, 1.0F);
            }
            String pool = Dialogue.has(gift.pool()) ? gift.pool() : "giftFood";
            Say.sayEntry(sp, Dialogue.pick(pool, tier, r), tier);
            playAnim(gift.anim(), defaultAnimTicks(gift.anim()));
        }
        return true;
    }

    /** Sneak + right click with an empty hand. */
    private void touch(ServerPlayer sp) {
        if (touchCooldown > 0 || dayHidden) return;
        touchCooldown = 60;
        int tier = BondManager.getTier(sp);
        RandomSource r = getRandom();
        if (isPartner(sp) && romanceStage >= 1) {
            Say.love(sp, Dialogue.pick("touchLove", romanceStage, r));
            hearts(5);
            RomanceManager.gain(sp, 1);
            playAnim(ANIM_SHY, defaultAnimTicks(ANIM_SHY));
        } else {
            Say.sayEntry(sp, Dialogue.pick("touch", tier, r), tier);
            if (tier >= 2) {
                hearts(2);
                BondManager.addBond(sp, 1);
                playAnim(ANIM_SHY, defaultAnimTicks(ANIM_SHY));
            } else {
                playAnim(ANIM_TILT, defaultAnimTicks(ANIM_TILT));
            }
        }
        level().playSound(null, blockPosition(), ModSounds.IDLE.get(), SoundSource.HOSTILE, 0.5F, tier >= 2 ? 1.2F : 0.8F);
    }

    private boolean isImmuneTo(DamageSource src) {
        return src.is(DamageTypeTags.IS_FALL) || src.is(DamageTypeTags.IS_EXPLOSION)
                || src.is(DamageTypeTags.IS_PROJECTILE) || src.is(DamageTypeTags.IS_FIRE)
                || src.is(DamageTypeTags.IS_DROWNING) || src.is(DamageTypes.IN_WALL)
                || src.is(DamageTypes.MAGIC) || src.is(DamageTypes.INDIRECT_MAGIC)
                || src.is(DamageTypes.WITHER) || src.is(DamageTypes.LIGHTNING_BOLT)
                || src.is(DamageTypes.THORNS) || src.is(DamageTypes.LAVA);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && source.getEntity() instanceof LivingEntity att && !(att instanceof Player)) {
            retaliate(att); // aunque el golpe no le haga dano (flechas, etc.), responde
        }
        if (isImmuneTo(source)) return false;
        boolean result = super.hurt(source, amount);
        if (result && !level().isClientSide && source.getEntity() instanceof ServerPlayer sp) {
            onHitByPlayer(sp);
        }
        return result;
    }

    private void onHitByPlayer(ServerPlayer sp) {
        if (hitCooldown > 0) return;
        hitCooldown = 400;
        if (isPartner(sp)) {
            Say.love(sp, Dialogue.pick("hurt", Math.max(0, romanceStage), getRandom()));
            RomanceManager.setMood(sp, RomanceManager.ANGRY, 12000);
            RomanceManager.lose(sp, 15);
        }
        RandomSource r = getRandom();
        int roll = 1 + r.nextInt(13);
        switch (roll) {
            case 2 -> addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 2, true, false));
            case 4 -> addEffect(new MobEffectInstance(MobEffects.JUMP, 160, 2, true, false));
            case 5 -> addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, true, false));
            case 6 -> teleportBehind(sp, 1.0);
            default -> {
            }
        }
        if (BondManager.getTier(sp) < 3) BondManager.addBond(sp, -8);
        // Being hit by the player does not trigger an autonomous attack in companion mode.
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (target instanceof ServerPlayer sp && BondManager.isPacifist(sp)) {
            sendThreat(sp);
            return false;
        }
        // safety net: never melee anything that is not a player or a hostile mob
        if (target instanceof LivingEntity living && !(target instanceof Player) && !isValidDefenseTarget(living)) {
            setTarget(null);
            return false;
        }
        this.level().playSound(null, this.blockPosition(), ModSounds.IDLE.get(), SoundSource.HOSTILE, 0.9F, 1.0F);
        return super.doHurtTarget(target);
    }

    private void sendThreat(ServerPlayer sp) {
        if (threatCooldown > 0) return;
        threatCooldown = 40;
        Say.threat(sp, BondManager.getTier(sp), getRandom());
    }

    // --- sounds -----------------------------------------------------------------------------

    @Override
    protected SoundEvent getAmbientSound() {
        return dayHidden ? null : ModSounds.BREATH.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.HIT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.DEATH.get();
    }

    @Override
    protected float getSoundVolume() {
        return 0.7F;
    }

    // --- main server tick -------------------------------------------------------------------

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (frozen && rushTicks <= 0 && berserkTicks <= 0 && companionTicks <= 0 && defendTicks <= 0) {
            this.getNavigation().stop();
            this.getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0.0D);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !(level() instanceof ServerLevel sl)) return;
        serverTick(sl);
    }

    private void serverTick(ServerLevel sl) {
        if (hitCooldown > 0) hitCooldown--;
        if (threatCooldown > 0) threatCooldown--;
        if (knockCooldown > 0) knockCooldown--;
        if (touchCooldown > 0) touchCooldown--;
        if (defendTicks > 0 && --defendTicks == 0) {
            setTarget(null);
            defendTarget = null;
        }
        LivingEntity activeTarget = getTarget();
        if (activeTarget != null && defendTicks > 0) {
            ServerPlayer guard = partnerRef != null && partnerRef.isAlive() ? partnerRef : nearestServerPlayer(sl, 48.0);
            // La pelea sigue hasta que el enemigo muera (o se aleje muchisimo / no quede jugador cerca).
            if (guard == null || !activeTarget.isAlive() || !isValidDefenseTarget(activeTarget)
                    || distanceTo(activeTarget) > 40.0 || guard.distanceTo(activeTarget) > 40.0) {
                setTarget(null);
                defendTarget = null;
                defendTicks = 0;
            } else if (defendTicks < 100) {
                defendTicks = 100; // mientras siga vivo no se rinde
            }
        }
        if (animTicksLeft > 0 && --animTicksLeft == 0) {
            this.entityData.set(DATA_ANIM, ANIM_NONE);
        }
        tickGlance();
        tickLying(sl);
        tickAttitude(sl);
        tickCollect(sl);
        tickShelter(sl);
        tickPeek(sl);

        if (spawnSoundDelay > 0 && --spawnSoundDelay == 0 && !bypass) {
            sl.playSound(null, blockPosition(), ModSounds.SPAWN.get(), SoundSource.HOSTILE, 2.0F, 1.0F);
        }
        if (tickCount == 3 && !bypass) dedupe();

        if (berserkTicks > 0) berserkTicks--;

        if (tickCount % 20 == 0) {
            dayHidden = sl.isDay() && berserkTicks <= 0 && defendTicks <= 0;
            Player nearest = sl.getNearestPlayer(this, 128.0);
            tierCache = nearest != null ? BondManager.getTier(nearest) : 0;
            if (dayHidden) {
                addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, true, false, false));
            }
            if (dayHidden && lyingTicks > 0) getUpFromBed(); // dawn: it leaves the bed
            applyTierSlowness();
            guardianNudge(sl);
            updateRomance(sl);
            livingWorld(sl);
            // never keep a passive / neutral animal as a target
            LivingEntity current = getTarget();
            if (current != null && !(current instanceof Player) && !isValidDefenseTarget(current)) setTarget(null);
        }
        tickCompanion(sl);
        if (tickCount % 5 == 0) mimicStep(sl);

        if (dayHidden) {
            frozen = false;
            if (getTarget() instanceof Player) setTarget(null);
            if (animTicksLeft > 0) stopAnim();
            return;
        }

        // an active rush ends after a few seconds, then it slips away
        if (rushTicks > 0) {
            rushTicks--;
            if (rushTicks == 0) endRush(sl);
        }

        if (tickCount % 5 == 0 && !(defendTicks > 0 && getTarget() != null)) stalkStep(sl);
        defendPlayerIfAttacked(sl);
        if (tickCount % 10 == 0) {
            ServerPlayer shadowFor = nearestServerPlayer(sl, 32.0);
            if (shadowFor != null) ShadowGuard.tick(this, sl, shadowFor);
        }
        ambientRolls(sl);
    }

    // --- living-world reactions -------------------------------------------------------------

    @Nullable
    private ServerPlayer nearestServerPlayer(ServerLevel sl, double range) {
        Player p = sl.getNearestPlayer(this, range);
        return p instanceof ServerPlayer sp && sp.isAlive() ? sp : null;
    }

    /**
     * Once a second: it notices dusk and dawn, the weather turning, and how the nearest player is doing
     * (hurt, hungry, deep underground, standing still for ages, just came back from the dead).
     * Every line has its own cooldown in {@link Reactions}, so it never turns into spam.
     */
    private void livingWorld(ServerLevel sl) {
        ServerPlayer p = nearestServerPlayer(sl, 48.0);
        long dayTime = sl.getDayTime() % 24000L;

        if (prevDayTime >= 0 && p != null) {
            if (prevDayTime < 13000L && dayTime >= 13000L) {
                Reactions.fire(this, p, "evSunset", 4000, 1, ANIM_LOOK, 48.0, false);
            } else if (prevDayTime < 23000L && dayTime >= 23000L) {
                Reactions.fire(this, p, "evSunrise", 4000, 1, ANIM_NONE, 48.0, true);
            }
        }
        prevDayTime = dayTime;

        boolean raining = sl.isRaining();
        boolean thundering = sl.isThundering();
        if (weatherKnown && p != null) {
            if (thundering && !wasThundering) {
                Reactions.fire(this, p, "evThunder", 3000, 1, ANIM_COVER, 32.0, false);
            } else if (raining && !wasRaining) {
                Reactions.fire(this, p, "evRain", 6000, 1, ANIM_LOOK, 32.0, false);
            }
        }
        wasRaining = raining;
        wasThundering = thundering;
        weatherKnown = true;

        if (p == null || distanceTo(p) > 32.0) {
            idleSeconds = 0;
            afkSeconds = 0;
            afkClose = 0.0D;
            lastWatchPos = null;
            return;
        }

        // peligros, cuevas, objetos en la mano... (ver EnvironmentReactions)
        if (!dayHidden && Config.ENVIRONMENT_REACTIONS.get()) env.tick(this, sl, p);

        // a gentle note about the player's state
        if (!dayHidden) {
            if (p.getHealth() <= 6.0F) {
                Reactions.fire(this, p, "evLowHealth", 2400, 1, ANIM_ALERT, 32.0, false);
            } else if (p.getFoodData().getFoodLevel() <= 6) {
                Reactions.fire(this, p, "evHungry", 4800, 2, ANIM_TILT, 32.0, false);
            }
            if (p.getY() < 0.0D) {
                Reactions.fire(this, p, "evDeep", 9000, 1, ANIM_LOOK, 24.0, false);
            }
            // standing perfectly still for a long time
            Vec3 pos = p.position();
            if (lastWatchPos != null && pos.distanceToSqr(lastWatchPos) < 0.04D) {
                idleSeconds++;
                afkSeconds++;
            } else {
                idleSeconds = 0;
                afkSeconds = 0;
                afkLineDone = false;
            }
            lastWatchPos = pos;
            // AFK: from the 20th second on it creeps a little closer each moment (down to ~1.5 blocks)
            afkClose = (Config.NIGHT_WATCH.get() && tierCache >= 1 && afkSeconds >= 20)
                    ? Math.min(1.3D, (afkSeconds - 20) * 0.04D) : 0.0D;
            if (afkSeconds >= 75 && !afkLineDone && distanceTo(p) <= 2.6) {
                afkLineDone = Reactions.fire(this, p, "afkNear", 6000, 1, ANIM_TILT, 6.0D, false);
            }
            if (idleSeconds >= 45 && Reactions.fire(this, p, "evIdle", 6000, 1, ANIM_TILT, 24.0, false)) {
                idleSeconds = 0;
            }
        }

        // it noticed that the player died / came back after a long time (flags survive the respawn / relog)
        Reactions.checkReturns(this, p, sl);
    }

    private void dedupe() {
        MinecraftServer server = level().getServer();
        if (server == null) return;
        for (ServerLevel level : server.getAllLevels()) {
            for (KnockerEntity other : level.getEntities(ModEntities.KNOCKER.get(), Entity::isAlive)) {
                if (other != this && (other.bypass || other.getUUID().compareTo(this.getUUID()) < 0)) {
                    this.discard();
                    return;
                }
            }
        }
    }

    private void applyTierSlowness() {
        if (frozen || rushTicks > 0 || berserkTicks > 0 || companionTicks > 0) return;
        int amp = switch (tierCache) {
            case 0 -> 2;
            case 1 -> 1;
            case 2 -> 0;
            default -> -1;
        };
        if (amp >= 0) addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, amp, true, false, false));
    }

    // --- stalking ---------------------------------------------------------------------------

    /** True when the player's view ray hits this Knocker without a block in between. */
    private boolean isLookedAtBy(Player p) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getViewVector(1.0F).scale(STALK_MAX_DISTANCE));
        AABB box = getBoundingBox().inflate(0.25D);
        Optional<Vec3> hit = box.clip(eye, end);
        if (hit.isEmpty()) return false;
        HitResult block = level().clip(new ClipContext(eye, hit.get(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return block.getType() == HitResult.Type.MISS;
    }

    private void stalkStep(ServerLevel sl) {
        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer p : sl.players()) {
            if (p.isAlive() && !p.isSpectator()) players.add(p);
        }
        if (players.isEmpty()) return;

        boolean watched = false;
        double watcherDist = Double.MAX_VALUE;
        ServerPlayer watcher = null;
        double closestDist = Double.MAX_VALUE;
        ServerPlayer closest = null;

        for (ServerPlayer p : players) {
            double d = p.distanceTo(this);
            if (d > STALK_MAX_DISTANCE) continue;
            if (d < closestDist) {
                closestDist = d;
                closest = p;
            }
            boolean trusted = isPartner(p) && romanceStage >= 1; // a partner's gaze never freezes it
            if (!trusted && isLookedAtBy(p) && d < watcherDist) {
                watcherDist = d;
                watcher = p;
                watched = true;
            }
        }

        // while attacking, ignore the stare mechanic
        if (rushTicks > 0 || berserkTicks > 0 || companionTicks > 0 || lyingTicks > 0 || attitudeTicks > 0
                || shelterTicks > 0 || peekTicks > 0) {
            frozen = false;
            wasWatched = watched;
            return;
        }

        if (watched) {
            if (!wasWatched) {
                // just caught it: snap to face whoever spotted it and freeze
                this.lookAt(EntityAnchorArgument.Anchor.EYES, watcher.getEyePosition());
                this.setYBodyRot(getYRot());
                if (isPartner(watcher) && romanceStage == 0 && getRandom().nextInt(3) == 0) {
                    Say.love(watcher, Dialogue.pick("shy", 0, getRandom()));
                    hearts(3);
                }
                sl.playSound(null, blockPosition(), ModSounds.WHISTLE.get(), SoundSource.HOSTILE, 0.4F, 1.3F);
            }
            frozen = true;
            addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 9, true, false, false));
            this.getNavigation().stop();
        } else {
            if (frozen) {
                frozen = false;
                removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            }
            if (closest != null && isPartner(closest) && romanceStage >= 1) {
                // it just wants to be near its partner: no tricks, no scares
                wasWatched = watched;
                return;
            }
            if (closest != null) {
                int tier = BondManager.getTier(closest);
                long now = sl.getGameTime();
                boolean cooledDown = now - lastReposition >= STALK_REPOSITION_CD;
                if (tier >= 1 && cooledDown && closestDist > JUMPSCARE_RANGE) {
                    double targetDist = tier >= 3 ? 7 : (tier == 2 ? 12 : 18);
                    teleportBehind(closest, targetDist);
                    lastReposition = now;
                } else if (tier >= 2 && !isPartner(closest) && closestDist <= JUMPSCARE_RANGE && players.size() == 1) {
                    long last = BondManager.getLong(closest, "jumpscare", -JUMPSCARE_COOLDOWN);
                    if (now - last >= JUMPSCARE_COOLDOWN) jumpscare(closest, tier);
                }
            }
        }
        wasWatched = watched;
    }

    /** Teleports to a spot behind the player's facing, 'dist' blocks out, on solid ground. */
    private void teleportBehind(ServerPlayer p, double dist) {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 view = p.getViewVector(1.0F);
        double flat = Math.sqrt(view.x * view.x + view.z * view.z);
        if (flat < 1.0E-4) flat = 1.0;
        double backX = -(view.x / flat);
        double backZ = -(view.z / flat);
        for (int attempt = 0; attempt < 6; attempt++) {
            double spread = (getRandom().nextDouble() - 0.5) * 0.7;
            double x = p.getX() + backX * dist - backZ * spread * dist;
            double z = p.getZ() + backZ * dist + backX * spread * dist;
            BlockPos ground = findGround(sl, Mth.floor(x), Mth.floor(p.getY()), Mth.floor(z));
            if (ground != null) {
                relocate(ground, p);
                return;
            }
        }
    }

    /** Teleports onto a random ring around the player. */
    private void teleportRing(Player p, double minR, double maxR) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = getRandom().nextDouble() * Math.PI * 2.0;
            double r = minR + getRandom().nextDouble() * (maxR - minR);
            BlockPos ground = findGround(sl, Mth.floor(p.getX() + Math.cos(angle) * r), Mth.floor(p.getY()),
                    Mth.floor(p.getZ() + Math.sin(angle) * r));
            if (ground != null) {
                relocate(ground, p);
                return;
            }
        }
    }

    private void relocate(BlockPos ground, Player lookTarget) {
        this.getNavigation().stop();
        this.moveTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, getYRot(), 0.0F);
        if (lookTarget != null) {
            this.lookAt(EntityAnchorArgument.Anchor.EYES, lookTarget.getEyePosition());
            this.setYBodyRot(getYRot());
        }
    }

    private void jumpscare(ServerPlayer p, int tier) {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 dir = p.getViewVector(1.0F);
        double flat = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        if (flat < 1.0E-4) flat = 1.0;
        double x = p.getX() + (dir.x / flat) * 1.3;
        double z = p.getZ() + (dir.z / flat) * 1.3;
        BlockPos ground = findGround(sl, Mth.floor(x), Mth.floor(p.getY()), Mth.floor(z));
        if (ground == null) return;
        relocate(ground, p);

        ModNetwork.sendTo(p, new ShakePacket(10, 0.7F));
        sl.playSound(null, blockPosition(), ModSounds.SCARE.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
        Say.say(p, JUMPSCARE_LINES[getRandom().nextInt(JUMPSCARE_LINES.length)], tier, 0);
        BondManager.setLong(p, "jumpscare", sl.getGameTime());

        // retreat half a second later, covered by a brief invisibility flicker
        Scheduler.later(12, () -> {
            if (!isRemoved() && isAlive() && p.isAlive()) {
                addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false, false));
                teleportBehind(p, 24.0);
            }
        });
    }

    // --- companion defense ------------------------------------------------------------------

    /**
     * Defend only the nearby player when a hostile mob has actually damaged them.
     * The Knocker never selects mobs merely because they are nearby and never chases
     * a target beyond a short leash around its player.
     */
    private void defendPlayerIfAttacked(ServerLevel sl) {
        // Hand-holding/date animations must never prevent the Knocker from protecting its player.
        if (tickCount % 5 != 0 || dayHidden || rushTicks > 0) return;
        ServerPlayer owner = partnerRef != null && partnerRef.isAlive() && partnerRef.level() == level()
                ? partnerRef : nearestServerPlayer(sl, 32.0);
        if (owner == null) return;

        LivingEntity attacker = owner.getLastHurtByMob();
        int hurtTimestamp = owner.getLastHurtByMobTimestamp();
        if (attacker == null || !attacker.isAlive() || !isFairAttacker(attacker, owner)) return;
        if (hurtTimestamp == lastProtectedPlayerHurtTimestamp) return;
        if (owner.distanceTo(this) > 40.0 || attacker.distanceTo(owner) > 32.0) return;

        lastProtectedPlayerHurtTimestamp = hurtTimestamp;
        defendTarget = attacker;
        defendTicks = 400;
        companionTicks = 0; // interrupt hand-holding/date movement only for the duration of danger
        companionIsDate = false;
        frozen = false;
        removeEffect(MobEffects.INVISIBILITY);
        setTarget(attacker);
    }

    /** Called when the player actively hits a hostile mob: assist that exact target, never nearby mobs. */
    public void assistPlayerAttack(ServerPlayer player, LivingEntity target) {
        if (level().isClientSide || !isAlive() || dayHidden || target == null || !target.isAlive()) return;
        if (!isHostileMob(target) || player == null || !player.isAlive() || player.level() != level()) return;
        if (player.distanceTo(this) > 18.0 || target.distanceTo(player) > 14.0) return;
        // Do not steal the Knocker away from a different player's fight.
        if (partnerRef != null && partnerRef.isAlive() && partnerRef != player) return;
        companionTicks = 0;
        companionIsDate = false;
        frozen = false;
        defendTicks = 60;
        removeEffect(MobEffects.INVISIBILITY);
        setTarget(target);
    }

    // --- combat -----------------------------------------------------------------------------

    private void startRush(ServerPlayer p) {
        if (BondManager.isPacifist(p)) return;
        rushTicks = 70;
        frozen = false;
        removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        removeEffect(MobEffects.INVISIBILITY);
        setTarget(p);
    }

    private void endRush(ServerLevel sl) {
        setTarget(null);
        Player p = sl.getNearestPlayer(this, 64.0);
        addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false, false));
        if (p != null) teleportRing(p, 4.0, 10.0);
    }

    /** Watched / Familiar Knockers occasionally lunge at players that come too close. */
    private void maybeRush(ServerLevel sl) {
        if (rushTicks > 0 || berserkTicks > 0) return;
        Player near = sl.getNearestPlayer(this, 4.0);
        if (!(near instanceof ServerPlayer p) || p.isSpectator() || isPartner(p)) return;
        int tier = BondManager.getTier(p);
        double d = distanceTo(p);
        RandomSource r = getRandom();

        if (BondManager.isPacifist(p)) {
            // combat is off: it only threatens
            double reach = tier == 1 ? 4.0 : (tier == 2 ? 3.0 : 2.0);
            double chance = tier == 1 ? 0.004 : (tier == 2 ? 0.012 : 0.046);
            if (tier >= 1 && d <= reach && r.nextDouble() < chance) sendThreat(p);
            return;
        }
        if (tier != 1 && tier != 2) return; // Stranger is an observer, Obsessed is protective
        double chance = 0;
        if (d <= 4.0) chance += 0.004;
        if (d <= 3.0) chance += 0.012;
        if (d <= 2.0) chance += 0.046;
        if (chance > 0 && r.nextDouble() < chance) startRush(p);
    }

    // --- atmosphere -------------------------------------------------------------------------

    private void ambientRolls(ServerLevel sl) {
        Player near = sl.getNearestPlayer(this, 64.0);
        if (!(near instanceof ServerPlayer p) || p.isSpectator()) return;
        RandomSource r = getRandom();
        int spook = 1 + r.nextInt(4000);
        double d = distanceTo(p);
        int tier = tierCache;

        if (frozen || berserkTicks > 0 || rushTicks > 0 || companionTicks > 0 || lyingTicks > 0 || attitudeTicks > 0
                || peekTicks > 0 || shelterTicks > 0) return;

        if (partnerRef != null && romanceStage >= 0 && partnerRef.isAlive()) {
            if (spook == 600 && distanceTo(partnerRef) <= 10) {
                Say.love(partnerRef, Dialogue.pick("ambient", romanceStage, r));
                hearts(2);
            }
            if (spook == 500 && romanceStage >= 2 && !isPartner(p) && distanceTo(partnerRef) <= 16) {
                Say.love(partnerRef, Dialogue.pick("jealous", 2, r));
            }
        }

        // subtle breath when it is close but unseen
        if (spook == 1 && d <= 24) {
            sl.playSound(null, blockPosition(), ModSounds.BREATH.get(), SoundSource.HOSTILE, 0.3F, 1.0F);
        }
        // rare whistle heard from a distance
        if (spook == 2 && d <= 48 && d >= 12) {
            for (ServerPlayer sp : sl.players()) {
                if (distanceTo(sp) <= 48) sp.playNotifySound(ModSounds.WHISTLE.get(), SoundSource.HOSTILE, 0.6F, 1.0F);
            }
        }
        if (spook == 3 && d <= 32) {
            for (ServerPlayer sp : sl.players()) {
                if (distanceTo(sp) <= 32) sp.displayClientMessage(Component.literal(Lang.t("\u00a78...")), true);
            }
        }
        // "You are not alone" - only Stranger (roll 1) and Familiar (roll 2)
        int alone = 1 + r.nextInt(4000);
        if ((alone == 1 && tier == 0) || (alone == 2 && tier == 2)) {
            if (d <= 20) p.displayClientMessage(Component.literal(Lang.t("\u00a74You are not alone.")), true);
        }
        // darkness flicker when very close
        if (spook == 7 && d <= 8) {
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, true, false, false));
        }

        // tier-based drifting
        switch (tier) {
            case 0 -> {
                if (spook == 400 && d <= 20) teleportRing(p, 20, 40);
            }
            case 1 -> {
                if (spook == 410 && d <= 12) teleportRing(p, 12, 24);
            }
            case 2 -> {
                if (spook >= 44 && spook <= 60 && d <= 6) teleportRing(p, 6, 14);
            }
            default -> {
                if (((spook >= 18 && spook <= 35) || (spook >= 300 && spook <= 320)) && d <= 2) teleportRing(p, 2, 6);
            }
        }

        // sleep watching
        sleepLines(sl, spook, tier);
    }

    private void sleepLines(ServerLevel sl, int spook, int tier) {
        double radius = tier == 1 ? 10 : (tier == 2 ? 6 : (tier == 3 ? 4 : 0));
        if (radius <= 0) return;
        boolean sleeperNear = false;
        for (ServerPlayer sp : sl.players()) {
            if (sp.isSleeping() && distanceTo(sp) <= radius) {
                sleeperNear = true;
                break;
            }
        }
        if (!sleeperNear) return;
        String line = null;
        if (tier == 1) {
            if (spook == 411) line = "Sleep well.";
            else if (spook == 413) line = "I'll be here when you wake up.";
        } else if (tier == 2) {
            line = switch (spook) {
                case 421 -> "You look peaceful when you sleep.";
                case 422 -> "I could watch you like this forever.";
                case 423 -> "Don't wake up yet.";
                case 424 -> "Shh. Sleep.";
                default -> null;
            };
        } else {
            line = switch (spook) {
                case 431 -> "I'm right here.";
                case 432 -> "Sleep. I'm not going anywhere.";
                case 433 -> "I've been here all night.";
                case 434 -> "You're so still when you sleep.";
                case 435 -> "I won't let anything touch you.";
                case 436 -> "...";
                case 437 -> "You don't even know I'm here. That's fine.";
                default -> null;
            };
        }
        if (line != null) broadcastSay(line);
    }

    /** Obsessed: if its player wandered more than 16 blocks away, it quietly reappears nearby. */
    private void guardianNudge(ServerLevel sl) {
        if (tierCache != 3 || dayHidden || frozen || rushTicks > 0 || berserkTicks > 0 || lyingTicks > 0 || peekTicks > 0) return;
        if (getRandom().nextInt(200) != 0) return;
        Player p = sl.getNearestPlayer(this, 64.0);
        if (p != null && distanceTo(p) > 16.0) teleportRing(p, 4.0, 8.0);
    }

    /** Equivalent of Bedrock's "say": a chat line to everyone nearby. */
    private void broadcastSay(String text) {
        if (!(level() instanceof ServerLevel sl)) return;
        for (ServerPlayer sp : sl.players()) {
            if (distanceTo(sp) <= 48.0) Say.say(sp, text, BondManager.getTier(sp), 0);
        }
    }

    // --- romance ----------------------------------------------------------------------------

    /** Once a second: refresh who the partner is and grow Affection while they are close at night. */
    private void updateRomance(ServerLevel sl) {
        ServerPlayer partner = RomanceManager.activePartner(sl.getServer());
        partnerRef = partner;
        romanceStage = partner != null ? RomanceManager.stageOf(BondManager.getAffection(partner)) : -1;
        if (partner != null && partner.level() == level() && distanceTo(partner) <= 10.0 && !dayHidden) {
            if (++loveTimer >= 20) {
                loveTimer = 0;
                RomanceManager.gain(partner, 1);
            }
        }
        if (partner != null) RomanceManager.tickRomance(this, partner, sl, romanceStage, !dayHidden);
    }

    private void tickCompanion(ServerLevel sl) {
        if (companionTicks <= 0) return;
        companionTicks--;
        ServerPlayer c = companion(sl);
        if (c == null || !c.isAlive() || c.level() != level() || dayHidden) {
            companionTicks = 0;
            stopAnim();
            return;
        }
        this.getLookControl().setLookAt(c, 30.0F, 30.0F);
        if (distanceTo(c) > 2.6 && tickCount % 5 == 0) {
            this.getNavigation().moveTo(c, 1.15D);
        }
        if (tickCount % 40 == 0) hearts(2);
        if (companionIsDate && companionTicks > 0 && companionTicks % 160 == 0 && dateGain < 6) {
            Say.love(c, Dialogue.pick("date", Math.max(1, romanceStage), getRandom()));
            RomanceManager.gain(c, 1);
            dateGain++;
        }
        if (companionTicks == 0 && companionIsDate) {
            Say.love(c, Dialogue.pick("dateEnd", Math.max(1, romanceStage), getRandom()));
            RomanceManager.gain(c, 2);
            hearts(8);
        }
    }

    // --- persistence ------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Bypass", bypass);
        tag.putInt("Berserk", berserkTicks);
        tag.putInt("GiftVisits", giftVisits);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        bypass = tag.getBoolean("Bypass");
        berserkTicks = tag.getInt("Berserk");
        giftVisits = tag.getInt("GiftVisits");
    }
}
