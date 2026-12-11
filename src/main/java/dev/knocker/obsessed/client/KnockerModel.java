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
        // Keep the head tracking expressive but bounded. Unbounded look angles can make the
        // head spin around the neck when the entity changes its body yaw while following a player.
        float safeHeadYaw = Mth.clamp(netHeadYaw, -65.0F, 65.0F);
        float safeHeadPitch = Mth.clamp(headPitch, -35.0F, 35.0F);
        super.setupAnim(e, limbSwing, limbSwingAmount, ageInTicks, safeHeadYaw, safeHeadPitch);

        int anim = e.getAnim();
        if (anim == KnockerEntity.ANIM_NONE) {
            syncOuterLayers();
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

        syncOuterLayers();
    }

    /**
     * PlayerModel renders its outer skin layers as separate ModelParts. They must follow the
     * animated base parts every frame, including frames with no gesture, or the jacket/hat/sleeves
     * appear detached while the body and limbs move.
     */
    private void syncOuterLayers() {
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
