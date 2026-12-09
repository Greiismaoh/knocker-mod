package dev.knocker.obsessed.registry;

import dev.knocker.obsessed.ObsessedKnockerMod;
import dev.knocker.obsessed.entity.KnockerEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ObsessedKnockerMod.MODID);

    public static final RegistryObject<EntityType<KnockerEntity>> KNOCKER = ENTITIES.register("knocker",
            () -> EntityType.Builder.of(KnockerEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .fireImmune()
                    .build("knocker"));

    private ModEntities() {}
}
