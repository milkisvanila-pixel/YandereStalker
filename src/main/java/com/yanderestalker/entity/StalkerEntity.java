package com.yanderestalker.entity;

import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.network.syncher.*;

public final class StalkerEntity extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> HUG = SynchedEntityData.defineId(StalkerEntity.class,EntityDataSerializers.BOOLEAN);
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(HUG,false);
    }
    public void hugging(boolean active) { entityData.set(HUG,active); }
    public boolean hugging() { return entityData.get(HUG); }

    public StalkerEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
}
