package dev.knocker.obsessed.client;

import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The normal player-shaped model plus a few hand-made poses that the server triggers through the
 * synced animation id of {@link KnockerEntity}: hug, wave, shy, reaching out a hand, offering a gift
 * and a curious head tilt.
 *
 * Arm rotation cheat-sheet (vanilla model space): xRot negative = arm swings forward,
 * zRot positive on the right arm = arm raised outward, yRot positive on the right arm = arm swings inward.
 */
public class KnockerModel extends PlayerModel<KnockerEntity> {
    public KnockerModel(ModelPart root) {
        super(root, false);
    }

    @Override
    public void setupAnim(KnockerEntity e, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        super.setupAnim(e, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        // Procedural motion stack: breathing, weight transfer, head/shoulder follow-through,
        // and a fuller gait. All values are additive so they blend with the vanilla player cycle.
        float walk = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
        float idle = 1.0F - walk;
        float phase = ageInTicks;

        // Idle breathing: chest rises gently while shoulders and arms lag a little behind.
        float breath = Mth.sin(phase * 0.105F) * 0.045F * idle;
        float breathOut = Mth.sin(phase * 0.105F - 0.55F) * 0.025F * idle;
        this.body.xRot += breath;
        this.body.yRot += Mth.sin(phase * 0.035F) * 0.018F * idle;
        this.body.zRot += Mth.sin(phase * 0.052F) * 0.028F * idle;
        this.head.xRot += breathOut;
        this.head.zRot += Mth.sin(phase * 0.061F + 0.7F) * 0.035F * idle;
        this.rightArm.xRot += Mth.sin(phase * 0.105F + 0.8F) * 0.035F * idle;
        this.leftArm.xRot += Mth.sin(phase * 0.105F) * 0.035F * idle;
        this.rightArm.zRot += Mth.sin(phase * 0.052F + 1.2F) * 0.018F * idle;
        this.leftArm.zRot -= Mth.sin(phase * 0.052F + 1.2F) * 0.018F * idle;

        // Tiny spontaneous posture shifts: a slow lean, a glance, then a return to neutral.
        float glance = Mth.sin(phase * 0.021F + 1.1F) * Mth.sin(phase * 0.008F) * idle;
        this.head.yRot += glance * 0.11F;
        this.body.yRot -= glance * 0.035F;
        float settle = Mth.sin(phase * 0.047F + 2.0F) * 0.012F * idle;
        this.body.xRot += settle;

        // More readable walk cycle: torso counter-rotation, soft body bounce and arm follow-through.
        float stride = limbSwing * 0.6662F;
        float swing = Mth.cos(stride);
        float opposite = Mth.cos(stride + Mth.PI);
        this.body.xRot += Mth.cos(stride * 2.0F) * 0.035F * walk;
        this.body.yRot += Mth.sin(stride) * 0.045F * walk;
        this.body.z += Mth.abs(Mth.sin(stride)) * 0.035F * walk;
        this.rightArm.xRot += opposite * 0.16F * walk;
        this.leftArm.xRot += swing * 0.16F * walk;
        this.rightArm.zRot += Mth.sin(stride) * 0.025F * walk;
        this.leftArm.zRot -= Mth.sin(stride) * 0.025F * walk;

        // A slight anticipation/settle when movement starts or stops keeps transitions less robotic.
        float movementEase = Mth.sin(Mth.clamp(walk, 0.0F, 1.0F) * Mth.PI);
        this.head.xRot += movementEase * 0.025F;

        int anim = e.getAnim();
        if (anim == KnockerEntity.ANIM_NONE) {
            this.hat.copyFrom(this.head);
            this.jacket.copyFrom(this.body);
            this.leftSleeve.copyFrom(this.leftArm);
            this.rightSleeve.copyFrom(this.rightArm);
            return;
        }

        float t = Math.max(0.0F, ageInTicks - e.getAnimStartTick());
        float len = e.getAnimLength();

        switch (anim) {
            case KnockerEntity.ANIM_HUG -> hug(t, len);
            case KnockerEntity.ANIM_WAVE -> wave(t, len);
            case KnockerEntity.ANIM_SHY -> shy(t, len);
            case KnockerEntity.ANIM_HAND -> reachOut(t, len);
            case KnockerEntity.ANIM_GIFT -> offerGift(t, len);
            case KnockerEntity.ANIM_TILT -> tilt(t, len);
            default -> {
            }
        }

        // the overlay layers were copied before we moved the base parts: glue them back on
        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightSleeve.copyFrom(this.rightArm);
    }

    /** 0 -> 1 smooth step between a and b. */
    private static float sm(float t, float a, float b) {
        float x = Mth.clamp((t - a) / (b - a), 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    /**
     * Hug: arms rise and open wide (0-10), swing in and wrap around the other person (10-22),
     * hold with a tiny sway and the head resting to one side, then let go in the last few ticks.
     */
    private void hug(float t, float len) {
        float raise = sm(t, 0.0F, 10.0F) - sm(t, len - 8.0F, len);
        float close = sm(t, 10.0F, 22.0F) - sm(t, len - 16.0F, len - 8.0F);
        float sway = Mth.sin(t * 0.18F) * 0.035F * close;

        float pitch = -1.38F * raise + sway;
        float yaw = Mth.lerp(close, -0.95F, 0.72F) * raise; // open wide first, then wrap around

        this.rightArm.xRot = pitch;
        this.leftArm.xRot = pitch;
        this.rightArm.yRot = yaw;
        this.leftArm.yRot = -yaw;
        this.rightArm.zRot = 0.0F;
        this.leftArm.zRot = 0.0F;

        this.head.xRot += 0.28F * close; // chin tucked in
        this.head.zRot = 0.14F * close;  // head resting to the side
    }

    /** Right arm up and waving side to side. */
    private void wave(float t, float len) {
        float in = sm(t, 0.0F, 6.0F) - sm(t, len - 8.0F, len);
        this.rightArm.xRot = Mth.lerp(in, this.rightArm.xRot, 0.0F);
        this.rightArm.yRot = Mth.lerp(in, this.rightArm.yRot, 0.0F);
        this.rightArm.zRot = Mth.lerp(in, this.rightArm.zRot, 2.45F + Mth.sin(t * 0.75F) * 0.32F);
        this.head.zRot = 0.1F * in;
    }

    /** Hands behind the back, chin down, small glances to the side. */
    private void shy(float t, float len) {
        float in = sm(t, 0.0F, 10.0F) - sm(t, len - 10.0F, len);
        this.rightArm.xRot = Mth.lerp(in, this.rightArm.xRot, 0.42F);
        this.leftArm.xRot = Mth.lerp(in, this.leftArm.xRot, 0.42F);
        this.rightArm.yRot = Mth.lerp(in, this.rightArm.yRot, 0.18F);
        this.leftArm.yRot = Mth.lerp(in, this.leftArm.yRot, -0.18F);
        this.head.xRot += 0.32F * in;
        this.head.yRot += Mth.sin(t * 0.11F) * 0.14F * in;
        this.head.zRot = 0.06F * in;
    }

    /** One arm stretched out toward the player (hand holding / night date). */
    private void reachOut(float t, float len) {
        float in = sm(t, 0.0F, 10.0F) - sm(t, len - 10.0F, len);
        float sway = Mth.sin(t * 0.12F) * 0.04F;
        this.rightArm.xRot = Mth.lerp(in, this.rightArm.xRot, -0.95F + sway);
        this.rightArm.yRot = Mth.lerp(in, this.rightArm.yRot, 0.28F);
    }

    /** Both hands held out in front, as if offering something. */
    private void offerGift(float t, float len) {
        float in = sm(t, 0.0F, 8.0F) - sm(t, len - 8.0F, len);
        float bob = Mth.sin(t * 0.35F) * 0.04F;
        this.rightArm.xRot = Mth.lerp(in, this.rightArm.xRot, -1.1F + bob);
        this.leftArm.xRot = Mth.lerp(in, this.leftArm.xRot, -1.1F + bob);
        this.rightArm.yRot = Mth.lerp(in, this.rightArm.yRot, 0.3F);
        this.leftArm.yRot = Mth.lerp(in, this.leftArm.yRot, -0.3F);
        this.head.xRot += 0.2F * in;
    }

    /** Curious head tilt. */
    private void tilt(float t, float len) {
        float in = sm(t, 0.0F, 8.0F) - sm(t, len - 10.0F, len);
        this.head.zRot = 0.38F * in;
        this.head.xRot -= 0.06F * in;
    }
}
