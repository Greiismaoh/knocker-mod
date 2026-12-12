package dev.knocker.obsessed.client;

import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.WeakHashMap;

/**
 * The normal player-shaped model plus hand-made, procedural life.
 *
 * <p>Layers, applied in this order every frame:
 * <ol>
 *   <li>Head tracking is smoothed with a critically damped spring (no more robotic 10 deg/tick snaps).</li>
 *   <li>Vanilla walking / running ({@code super.setupAnim}) is kept as the base.</li>
 *   <li>Gait extras: torso counter-twist, forward lean when running, hip sway, lean into turns.</li>
 *   <li>Idle life when standing still: breathing, tiny head drift, glances around, weight shifting, stretching.</li>
 *   <li>Gestures triggered by the server through the synced animation id (hug, wave, shy, reaching out a
 *       hand, offering a gift, curious head tilt). Every gesture blends in from whatever the body is
 *       already doing and blends back out, so nothing pops.</li>
 *   <li>The torso follows the head a little, the legs follow the torso lean, and the outer skin layers
 *       (hat, jacket, sleeves, pants) are re-synced to the base parts.</li>
 * </ol>
 *
 * Arm rotation cheat-sheet (vanilla model space): xRot negative = arm swings forward (-1.57 = horizontal,
 * -3.14 = straight up); on the RIGHT arm zRot positive = raised outward and yRot positive = swung inward
 * (mirror both signs for the left arm).
 */
public class KnockerModel extends PlayerModel<KnockerEntity> {
    private static final float RAD = (float) (Math.PI / 180.0);

    /** Per-entity smoothing state. Keys are weak so removed Knockers are forgotten. */
    private final WeakHashMap<KnockerEntity, Motion> motions = new WeakHashMap<>();

    public KnockerModel(ModelPart root) {
        super(root, false);
    }

    // ------------------------------------------------------------------------------------------
    // main entry point
    // ------------------------------------------------------------------------------------------

    @Override
    public void setupAnim(KnockerEntity e, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        Motion m = motions.computeIfAbsent(e, k -> new Motion());

        int anim = e.getAnim();
        float t = 0.0F;
        float len = 1.0F;
        if (anim != KnockerEntity.ANIM_NONE) {
            t = Math.max(0.0F, ageInTicks - e.getAnimStartTick());
            len = e.getAnimLength();
        }

        // 1) Smooth the head target. wrapDegrees first: an unwrapped difference (e.g. 350 instead of -10)
        //    would be clamped to the wrong side and make the head whip around.
        float yawIn = Mth.clamp(Mth.wrapDegrees(netHeadYaw), -65.0F, 65.0F);
        float pitchIn = Mth.clamp(headPitch, -35.0F, 35.0F);
        float move = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
        stepSprings(m, e, ageInTicks, yawIn, pitchIn, move, anim == KnockerEntity.ANIM_HAND);

        // 2) Vanilla pose (walk / run / arm bob) with the smoothed head.
        this.crouching = e.isCrouching(); // 1.8.0: it copies the player's sneak
        super.setupAnim(e, limbSwing, limbSwingAmount, ageInTicks, m.headYaw.value, m.headPitch.value);

        // Vanilla does NOT reset head.zRot / body.zRot every frame, and everything below adds to them with +=.
        // Without this reset the values pile up frame after frame and the head ends up rolled sideways.
        this.head.zRot = 0.0F;
        this.body.zRot = 0.0F;
        // Shoulders are re-derived from the torso yaw (identical to vanilla, including its attack swing), so
        // twistTorso() can never leave a stale position behind.
        placeShoulders();

        // 1.8.0: lying in a bed (the renderer already lays the body down): just rest, no idle life
        if (e.hasPose(net.minecraft.world.entity.Pose.SLEEPING)) {
            this.head.xRot = 0.0F;
            syncOuterLayers();
            return;
        }

        boolean grounded = e.onGround() && !e.isPassenger();
        float still = grounded ? 1.0F - sm(move, 0.04F, 0.30F) : 0.0F;
        int seed = e.getId() & 1023;
        float clock = ageInTicks + seed * 7.13F;

        float w = anim == KnockerEntity.ANIM_NONE ? 0.0F : poseWeight(m, anim, t, len);

        // 3) gait extras
        float twist = grounded ? gait(m, limbSwing, move) : 0.0F;

        // 4) idle life (fades out while moving or while a gesture is playing)
        idleMotion(m, clock, seed, still * (1.0F - w));

        // 5) gestures
        switch (anim) {
            case KnockerEntity.ANIM_HUG -> hug(t, len, w);
            case KnockerEntity.ANIM_WAVE -> wave(t, len, w);
            case KnockerEntity.ANIM_SHY -> shy(t, w);
            case KnockerEntity.ANIM_HAND -> reachOut(m, t, w);
            case KnockerEntity.ANIM_GIFT -> offerGift(t, len, w);
            case KnockerEntity.ANIM_TILT -> tilt(t, w);
            case KnockerEntity.ANIM_COVER -> cover(t, w);
            case KnockerEntity.ANIM_LOOK -> lookAround(t, w);
            case KnockerEntity.ANIM_STARTLE -> startle(t, w);
            case KnockerEntity.ANIM_SAD -> sad(t, w);
            case KnockerEntity.ANIM_ALERT -> alert(t, w);
            default -> {
            }
        }

        // 6) torso follows the head a little (not while hugging), legs follow the torso lean
        if (anim != KnockerEntity.ANIM_HUG) {
            twist += Mth.clamp(this.head.yRot * 0.20F, -0.20F, 0.20F) * (1.0F - 0.6F * w);
        }
        twistTorso(twist);
        followLean();
        syncOuterLayers();
    }

    // ------------------------------------------------------------------------------------------
    // smoothing state
    // ------------------------------------------------------------------------------------------

    /** Critically damped spring (the classic "smooth damp"): eases in and out, never overshoots. */
    private static final class Spring {
        float value;
        float vel;

        void snap(float v) {
            value = v;
            vel = 0.0F;
        }

        void update(float target, float smoothTime, float dt) {
            float omega = 2.0F / Math.max(0.0001F, smoothTime);
            float x = omega * dt;
            float exp = 1.0F / (1.0F + x + 0.48F * x * x + 0.235F * x * x * x);
            float change = value - target;
            float temp = (vel + omega * change) * dt;
            vel = (vel - omega * temp) * exp;
            value = target + (change + temp) * exp;
        }
    }

    private static final class Motion {
        final Spring headYaw = new Spring();
        final Spring headPitch = new Spring();
        final Spring turnLean = new Spring();
        // where the nearest player is, relative to the Knocker's body (used by the hand-holding pose)
        final Spring fwd = new Spring();
        final Spring right = new Spring();
        final Spring near = new Spring();
        float tFwd;
        float tRight;
        float tNear;
        float lastAge = Float.NaN;
        float queryAge = -1000.0F;
        boolean sideActive;
        // current glance (scratch values, recomputed every frame)
        float gYaw;
        float gPitch;
        float gEnv;
    }

    private void stepSprings(Motion m, KnockerEntity e, float age, float yawIn, float pitchIn, float move,
                             boolean needSide) {
        float dt = age - m.lastAge;
        boolean fresh = Float.isNaN(m.lastAge) || dt < 0.0F || dt > 8.0F; // first frame, reload or long pause
        if (fresh) {
            m.headYaw.snap(yawIn);
            m.headPitch.snap(pitchIn);
            m.turnLean.snap(0.0F);
            m.sideActive = false;
            m.lastAge = age;
            if (needSide) queryPlayer(m, e, age);
            return;
        }
        if (dt <= 0.0F) return; // same frame rendered twice (shadow pass etc.)
        m.lastAge = age;

        m.headYaw.update(yawIn, 4.5F, dt);
        m.headPitch.update(pitchIn, 5.5F, dt);

        // Lean slightly into turns while moving. yBodyRot grows when turning right; leaning right = negative zRot.
        float turn = Mth.wrapDegrees(e.yBodyRot - e.yBodyRotO);
        m.turnLean.update(Mth.clamp(-turn * 0.012F, -0.09F, 0.09F) * move, 6.0F, dt);

        if (needSide) {
            if (age - m.queryAge >= 4.0F || age < m.queryAge) queryPlayer(m, e, age);
            if (!m.sideActive) {
                m.fwd.snap(m.tFwd);
                m.right.snap(m.tRight);
                m.near.snap(m.tNear);
                m.sideActive = true;
            } else {
                m.fwd.update(m.tFwd, 7.0F, dt);
                m.right.update(m.tRight, 7.0F, dt);
                m.near.update(m.tNear, 6.0F, dt);
            }
        } else {
            m.sideActive = false;
        }
    }

    private void queryPlayer(Motion m, KnockerEntity e, float age) {
        m.queryAge = age;
        Player p = e.level().getNearestPlayer(e, 8.0D);
        if (p == null) {
            m.tNear = 0.0F;
            return;
        }
        double dx = p.getX() - e.getX();
        double dz = p.getZ() - e.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        m.tNear = 1.0F - sm((float) dist, 3.0F, 4.5F); // fades out when the player is far away
        if (dist < 1.0E-3D) {
            m.tFwd = 0.5F;
            m.tRight = 0.0F;
            return;
        }
        // Minecraft: forward = (-sin yaw, cos yaw); the entity's right hand = (-cos yaw, -sin yaw)
        float yaw = e.yBodyRot * RAD;
        float s = Mth.sin(yaw);
        float c = Mth.cos(yaw);
        m.tFwd = (float) ((-s * dx + c * dz) / dist);
        m.tRight = (float) ((-c * dx - s * dz) / dist);
    }

    // ------------------------------------------------------------------------------------------
    // gait
    // ------------------------------------------------------------------------------------------

    /**
     * Extra life on top of vanilla walking. Returns the torso twist to apply (opposite to the arm swing,
     * like a real walk). Running is detected by the vanilla limb amount saturating near 1; if it kicks in
     * too early or too late for the Knocker's speed, tune the 0.88 threshold.
     */
    private float gait(Motion m, float limbSwing, float move) {
        // lean into turns (smoothed); the head follows part of it
        this.body.zRot += m.turnLean.value;
        this.head.zRot += m.turnLean.value * 0.6F;

        if (move < 0.01F) return 0.0F;

        float run = sm(move, 0.88F, 1.0F);
        this.body.xRot += 0.03F * move + 0.13F * run;

        // hip sway at stride frequency, head follows only a bit so it stays calm
        float sway = Mth.cos(limbSwing * 0.6662F) * 0.035F * move;
        this.body.zRot += sway;
        this.head.zRot += sway * 0.4F;

        // gentle head bob at step frequency
        this.head.xRot += Mth.sin(limbSwing * 1.3324F) * 0.02F * move;

        // arms swing one way, shoulders counter-rotate: torso yRot is negative when the right arm is forward
        return (this.rightArm.xRot - this.leftArm.xRot) * 0.07F;
    }

    // ------------------------------------------------------------------------------------------
    // idle life
    // ------------------------------------------------------------------------------------------

    /** k = how much idle behaviour is allowed right now (0 while walking or gesturing). */
    private void idleMotion(Motion m, float clock, int seed, float k) {
        if (k <= 0.001F) return;

        // breathing (about one breath every four seconds)
        float breath = Mth.sin(clock * 0.08F);
        this.body.xRot += breath * 0.014F * k;
        float shoulders = (0.02F + breath * 0.012F) * k;
        this.rightArm.zRot += shoulders;
        this.leftArm.zRot -= shoulders;

        // head: slow organic drift plus an occasional glance. Glances are skipped while the head is
        // already busy tracking something.
        float calm = 1.0F - sm(Math.abs(m.headYaw.value), 8.0F, 24.0F);
        glance(m, clock, seed);
        this.head.yRot += (noise(clock * 0.017F, seed) * 0.06F + m.gYaw * m.gEnv * calm) * k;
        this.head.xRot += (noise(clock * 0.013F, seed + 77) * 0.04F + m.gPitch * m.gEnv * calm) * k;
        this.head.zRot += noise(clock * 0.011F, seed + 151) * 0.025F * k;

        // shifting the weight from one leg to the other
        float ws = weightShift(clock, seed) * k;
        this.body.zRot += ws * 0.03F;
        this.head.zRot -= ws * 0.015F;
        float loadRight = Math.max(ws, 0.0F);
        float loadLeft = Math.max(-ws, 0.0F);
        this.leftLeg.xRot -= 0.07F * loadRight;
        this.leftLeg.zRot -= 0.03F * loadRight;
        this.rightLeg.xRot -= 0.07F * loadLeft;
        this.rightLeg.zRot += 0.03F * loadLeft;

        // a real stretch: arms rise overhead, back arches, head tips back, with a little tremble
        float s = stretchEnv(clock, seed) * k * k;
        if (s > 0.001F) {
            float tremble = Mth.sin(clock * 0.9F) * 0.015F * s;
            setArm(this.rightArm, s, -2.75F + tremble, 0.0F, 0.28F);
            setArm(this.leftArm, s, -2.75F + tremble, 0.0F, -0.28F);
            this.head.xRot -= 0.22F * s;
            this.body.xRot -= 0.07F * s;
        }
    }

    /** Fills m.gYaw / gPitch / gEnv: a look to the side that eases in, holds for a few seconds and eases out. */
    private static void glance(Motion m, float t, int seed) {
        final float slotLen = 170.0F;
        final float dur = 80.0F;
        int slot = (int) Math.floor(t / slotLen);
        float phase = t - slot * slotLen;
        m.gEnv = 0.0F;
        if (hash(slot * 7 + seed) > 0.62F) return; // only some slots contain a glance
        float start = hash(slot * 13 + seed) * (slotLen - dur);
        m.gEnv = Mth.clamp(sm(phase, start, start + 16.0F) - sm(phase, start + dur - 24.0F, start + dur), 0.0F, 1.0F);
        m.gYaw = (hash(slot * 31 + seed + 5) - 0.5F) * 0.9F;
        m.gPitch = (hash(slot * 17 + seed + 9) - 0.35F) * 0.3F;
    }

    /** -1..1: which leg carries the weight. Changes every ~18 s with a slow transition. */
    private static float weightShift(float t, int seed) {
        final float slotLen = 360.0F;
        int slot = (int) Math.floor(t / slotLen);
        float phase = t - slot * slotLen;
        return Mth.lerp(sm(phase, 0.0F, 50.0F), shiftSide(slot - 1, seed), shiftSide(slot, seed));
    }

    private static float shiftSide(int slot, int seed) {
        float r = hash(slot * 5 + seed);
        return r < 0.3F ? 0.0F : (r < 0.65F ? -1.0F : 1.0F);
    }

    /** 0..1 envelope of a stretch: roughly every 45 s, 4 s long, at a hashed moment inside each slot. */
    private static float stretchEnv(float t, int seed) {
        final float slotLen = 900.0F;
        final float dur = 80.0F;
        int slot = (int) Math.floor(t / slotLen);
        float phase = t - slot * slotLen;
        if (hash(slot * 11 + seed) > 0.7F) return 0.0F;
        float start = 100.0F + hash(slot * 3 + seed) * (slotLen - dur - 120.0F);
        return Mth.clamp(sm(phase, start, start + 24.0F) - sm(phase, start + dur - 30.0F, start + dur), 0.0F, 1.0F);
    }

    // ------------------------------------------------------------------------------------------
    // gestures
    // ------------------------------------------------------------------------------------------

    /** How strongly the current gesture is posed: 0 -> 1 -> 0 over its length. */
    private static float poseWeight(Motion m, int anim, float t, float len) {
        return switch (anim) {
            case KnockerEntity.ANIM_HUG -> env(t, len, 10.0F, 8.0F);
            case KnockerEntity.ANIM_WAVE -> env(t, len, 7.0F, 9.0F);
            case KnockerEntity.ANIM_SHY -> env(t, len, 12.0F, 12.0F);
            case KnockerEntity.ANIM_HAND -> env(t, len, 14.0F, 12.0F) * Mth.clamp(m.near.value, 0.0F, 1.0F);
            case KnockerEntity.ANIM_GIFT -> env(t, len, 10.0F, 10.0F);
            case KnockerEntity.ANIM_TILT -> env(t, len, 10.0F, 12.0F);
            case KnockerEntity.ANIM_COVER -> env(t, len, 8.0F, 12.0F);
            case KnockerEntity.ANIM_LOOK -> env(t, len, 12.0F, 14.0F);
            case KnockerEntity.ANIM_STARTLE -> env(t, len, 3.0F, 14.0F);
            case KnockerEntity.ANIM_SAD -> env(t, len, 16.0F, 18.0F);
            case KnockerEntity.ANIM_ALERT -> env(t, len, 8.0F, 12.0F);
            default -> 0.0F;
        };
    }

    /**
     * Hug: lean in and open the arms wide (0-10), sweep them around the other person (10-22), hold with a
     * slow squeeze, a deeper breath and the head resting to the side, then ease out. Timing matches the
     * sounds scheduled in KnockerEntity.hugSequence.
     */
    private void hug(float t, float len, float w) {
        float raise = w;
        float close = Mth.clamp(sm(t, 10.0F, 22.0F) - sm(t, len - 16.0F, len - 8.0F), 0.0F, 1.0F);
        float squeeze = (Mth.sin(t * 0.16F) * 0.5F + 0.5F) * 0.06F * close;

        float pitch = -1.30F - 0.15F * close;
        float yaw = Mth.lerp(close, -0.95F, 0.78F + squeeze); // open wide first, then wrap around
        float open = 0.30F * (1.0F - close);                  // arms also a bit out to the side while open

        setArm(this.rightArm, raise, pitch, yaw, open);
        setArm(this.leftArm, raise, pitch, -yaw, -open);

        // lean toward the other person; the head tucks onto their shoulder
        this.body.xRot += 0.10F * raise + 0.04F * close;
        this.body.xRot += Mth.sin(t * 0.12F) * 0.015F * close;
        this.body.zRot += Mth.sin(t * 0.09F) * 0.02F * close;
        this.head.yRot = Mth.lerp(0.7F * close, this.head.yRot, 0.32F);
        this.head.xRot = Mth.lerp(0.6F * close, this.head.xRot, 0.16F);
        this.head.zRot += 0.16F * close;
    }

    /** Right arm up and waving. The swing only starts once the arm is raised. */
    private void wave(float t, float len, float w) {
        float swing = Mth.clamp(sm(t, 6.0F, 14.0F) - sm(t, len - 14.0F, len - 8.0F), 0.0F, 1.0F);
        setArm(this.rightArm, w, -0.30F, 0.10F, 2.25F + Mth.sin(t * 0.7F) * 0.30F * swing);
        this.body.zRot += 0.04F * w;
        this.head.zRot += 0.10F * w;
        this.head.xRot -= 0.04F * w;
    }

    /** Hands clasped low in front, chin down, shoulders hunched, looking away and back, swaying a little. */
    private void shy(float t, float w) {
        float sway = Mth.sin(t * 0.07F);
        setArm(this.rightArm, w, -0.55F, 0.60F, 0.05F);
        setArm(this.leftArm, w, -0.55F, -0.60F, -0.05F);
        this.head.xRot += 0.30F * w;
        this.head.yRot += (0.25F + Mth.sin(t * 0.06F) * 0.15F) * w;
        this.head.zRot += 0.10F * w;
        this.body.xRot += 0.06F * w;
        this.body.zRot += sway * 0.03F * w;
        // one foot shuffles
        this.leftLeg.xRot += Mth.sin(t * 0.14F) * 0.05F * w;
    }

    /**
     * Holding hands while walking together. The arm on the player's side hangs relaxed and reaches toward
     * them (more forward when they are ahead, more sideways when they are beside), and keeps a little of the
     * walking swing so it never looks like a stiff plank. Fades out if the player is far away.
     */
    private void reachOut(Motion m, float t, float w) {
        float reach = Mth.clamp(m.fwd.value, 0.0F, 1.0F);
        float lateral = Mth.clamp(Math.abs(m.right.value), 0.0F, 1.0F);
        float wr = sm(m.right.value, -0.6F, 0.1F); // weight of the right arm (default when the player is ahead)
        float drift = Mth.sin(t * 0.08F) * 0.02F;

        float x = -0.20F - 0.75F * reach + drift;
        float y = 0.05F + 0.20F * reach;
        float z = 0.10F + 0.50F * lateral;

        // 25% of the current (walking) swing is kept
        setArm(this.rightArm, w * wr, x + this.rightArm.xRot * 0.25F, y, z);
        setArm(this.leftArm, w * (1.0F - wr), x + this.leftArm.xRot * 0.25F, -y, -z);
    }

    /** Both hands cupped in front, a small bow, a gentle presenting motion. */
    private void offerGift(float t, float len, float w) {
        float present = sm(t, len * 0.35F, len * 0.55F) * (1.0F - sm(t, len * 0.7F, len - 8.0F));
        float bob = Mth.sin(t * 0.30F) * 0.03F;
        float x = -1.15F - 0.12F * present + bob;
        setArm(this.rightArm, w, x, 0.35F, 0.0F);
        setArm(this.leftArm, w, x, -0.35F, 0.0F);
        this.body.xRot += (0.10F + 0.06F * present) * w;
        this.head.xRot += 0.18F * w;
    }

    /** Curious head tilt with a slow settle. */
    private void tilt(float t, float w) {
        this.head.zRot += 0.34F * w * (1.0F + 0.10F * Mth.sin(t * 0.12F));
        this.head.yRot += 0.10F * w;
        this.head.xRot -= 0.05F * w;
        this.body.zRot -= 0.03F * w;
    }

    /** Arms folded over the head, crouched a little, trembling (thunder, lightning, explosions). */
    private void cover(float t, float w) {
        float shake = Mth.sin(t * 1.15F) * 0.025F * w;
        setArm(this.rightArm, w, -2.55F + shake, 0.55F, 0.12F);
        setArm(this.leftArm, w, -2.55F - shake, -0.55F, -0.12F);
        this.head.xRot += 0.38F * w;
        this.body.xRot += 0.20F * w;
        this.body.zRot += shake;
        this.rightLeg.xRot -= 0.12F * w;
        this.leftLeg.xRot -= 0.12F * w;
    }

    /** Slowly looks to one side and then the other, with a small upward tip (rain, dark caves, nightfall). */
    private void lookAround(float t, float w) {
        float sweep = Mth.sin(t * 0.085F);
        this.head.yRot += sweep * 0.85F * w;
        this.head.xRot += (-0.10F + Mth.sin(t * 0.17F) * 0.05F) * w;
        this.head.zRot += sweep * 0.05F * w;
        this.body.zRot += sweep * 0.025F * w;
        setArm(this.rightArm, w * 0.5F, -0.15F, 0.0F, 0.12F);
        setArm(this.leftArm, w * 0.5F, -0.15F, 0.0F, -0.12F);
    }

    /** A sudden flinch: arms thrown out, torso and head snap backward, then it settles. */
    private void startle(float t, float w) {
        setArm(this.rightArm, w, -0.85F, 0.0F, 0.95F);
        setArm(this.leftArm, w, -0.85F, 0.0F, -0.95F);
        this.body.xRot -= 0.20F * w;
        this.head.xRot -= 0.18F * w;
        this.rightLeg.xRot -= 0.14F * w;
        this.leftLeg.xRot += 0.10F * w;
    }

    /** Head hanging, shoulders slumped, arms limp and a little inward, a slow sigh. */
    private void sad(float t, float w) {
        float sigh = Mth.sin(t * 0.05F);
        setArm(this.rightArm, w, 0.08F, 0.0F, 0.06F);
        setArm(this.leftArm, w, 0.08F, 0.0F, -0.06F);
        this.head.xRot += (0.46F + sigh * 0.03F) * w;
        this.head.zRot += 0.05F * w;
        this.body.xRot += (0.11F + sigh * 0.02F) * w;
    }

    /** Guard stance: forearms up in front, body tight, chin level, ready. */
    private void alert(float t, float w) {
        float tense = Mth.sin(t * 0.9F) * 0.012F * w;
        setArm(this.rightArm, w, -1.05F + tense, 0.45F, 0.10F);
        setArm(this.leftArm, w, -1.05F - tense, -0.45F, -0.10F);
        this.body.xRot += 0.05F * w;
        this.head.xRot -= 0.07F * w;
    }

    // ------------------------------------------------------------------------------------------
    // shared helpers
    // ------------------------------------------------------------------------------------------

    /** Blends one arm from its current rotation toward the given one. */
    private static void setArm(ModelPart arm, float w, float x, float y, float z) {
        arm.xRot = Mth.lerp(w, arm.xRot, x);
        arm.yRot = Mth.lerp(w, arm.yRot, y);
        arm.zRot = Mth.lerp(w, arm.zRot, z);
    }

    /**
     * Twists the torso and keeps the shoulders attached the same way vanilla does for the attack swing
     * (arm positions follow body.yRot; the arms themselves turn with the torso).
     */
    private void twistTorso(float a) {
        if (Math.abs(a) < 1.0E-4F) return;
        this.body.yRot += a;
        placeShoulders();
        this.rightArm.yRot += a;
        this.leftArm.yRot += a;
    }

    /** Shoulder positions for the current torso yaw (at yaw 0 this is the normal -5 / +5). */
    private void placeShoulders() {
        float y = this.body.yRot;
        this.rightArm.z = Mth.sin(y) * 5.0F;
        this.rightArm.x = -Mth.cos(y) * 5.0F;
        this.leftArm.z = -Mth.sin(y) * 5.0F;
        this.leftArm.x = Mth.cos(y) * 5.0F;
    }

    /** When the torso leans forward its bottom swings back; the hips (legs) must go with it. */
    private void followLean() {
        if (this.crouching) return; // vanilla already compensates when crouching
        float back = Mth.sin(this.body.xRot) * 12.0F;
        this.rightLeg.z += back;
        this.leftLeg.z += back;
    }

    /**
     * PlayerModel renders its outer skin layers as separate ModelParts. They must follow the
     * animated base parts every frame, including frames with no gesture, or the jacket/hat/sleeves/pants
     * appear detached while the body and limbs move.
     */
    private void syncOuterLayers() {
        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftPants.copyFrom(this.leftLeg);
        this.rightPants.copyFrom(this.rightLeg);
    }

    /** 0 -> 1 smooth step between a and b. */
    private static float sm(float t, float a, float b) {
        float x = Mth.clamp((t - a) / (b - a), 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    /** Fade in over 'in' ticks, fade out over the last 'out' ticks. */
    private static float env(float t, float len, float in, float out) {
        return Mth.clamp(sm(t, 0.0F, in) - sm(t, len - out, len), 0.0F, 1.0F);
    }

    /** Deterministic 0..1 hash of an integer (no per-frame random numbers, so motion is stable). */
    private static float hash(int n) {
        n = (n << 13) ^ n;
        int v = (n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff;
        return v / 2147483647.0F;
    }

    /** Smooth 1D value noise in -1..1. */
    private static float noise(float x, int seed) {
        int i = (int) Math.floor(x);
        float f = x - i;
        float u = f * f * (3.0F - 2.0F * f);
        return Mth.lerp(u, hash(i + seed), hash(i + 1 + seed)) * 2.0F - 1.0F;
    }
}
