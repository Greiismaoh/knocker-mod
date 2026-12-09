package dev.knocker.obsessed.registry;

import dev.knocker.obsessed.ObsessedKnockerMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ObsessedKnockerMod.MODID);

    public static final RegistryObject<SoundEvent> IDLE = reg("knocker.idle");
    public static final RegistryObject<SoundEvent> HIT = reg("knocker.hit");
    public static final RegistryObject<SoundEvent> DEATH = reg("knocker.death");
    public static final RegistryObject<SoundEvent> SPAWN = reg("knocker.spawn");
    public static final RegistryObject<SoundEvent> BREATH = reg("knocker.breath");
    public static final RegistryObject<SoundEvent> WHISTLE = reg("knocker.whistle");
    public static final RegistryObject<SoundEvent> SCARE = reg("knocker.scare");
    public static final RegistryObject<SoundEvent> DOOR = reg("knocker.door");
    public static final RegistryObject<SoundEvent> WINDOW = reg("knocker.window");

    private static RegistryObject<SoundEvent> reg(String name) {
        return SOUNDS.register(name, () ->
                SoundEvent.createVariableRangeEvent(new ResourceLocation(ObsessedKnockerMod.MODID, name)));
    }

    private ModSounds() {}
}
