package dev.knocker.obsessed.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * The Bedrock geometry is a standard 64x64 player skin layout, so the Java player model
 * reproduces it exactly (the PNG is simply a 2x resolution version of that layout).
 * KnockerModel is the player model plus the hug / wave / shy / ... poses.
 */
public class KnockerRenderer extends MobRenderer<KnockerEntity, KnockerModel> {
    private static final ResourceLocation DEFAULT =
            new ResourceLocation(ObsessedKnockerMod.MODID, "textures/entity/knocker.png");
    private static final ResourceLocation ANGRY =
            new ResourceLocation(ObsessedKnockerMod.MODID, "textures/entity/knocker_angry.png");

    public KnockerRenderer(EntityRendererProvider.Context context) {
        super(context, new KnockerModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(KnockerEntity entity) {
        return entity.isAggressive() ? ANGRY : DEFAULT;
    }

    @Override
    protected void scale(KnockerEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
    }
}
