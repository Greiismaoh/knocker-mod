package dev.knocker.obsessed.logic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** World-wide record of who the Knocker's romance partner is (only one at a time). */
public class RomanceData extends SavedData {
    private static final String NAME = "obsessedknocker_romance";
    private UUID partner;

    public static RomanceData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RomanceData::load, RomanceData::new, NAME);
    }

    public static RomanceData load(CompoundTag tag) {
        RomanceData data = new RomanceData();
        if (tag.hasUUID("Partner")) data.partner = tag.getUUID("Partner");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (partner != null) tag.putUUID("Partner", partner);
        return tag;
    }

    public UUID getPartner() {
        return partner;
    }

    public void setPartner(UUID id) {
        this.partner = id;
        this.setDirty();
    }
}
