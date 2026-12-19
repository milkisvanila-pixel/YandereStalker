package com.yanderestalker.entity;

import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;

public final class StalkerEntity extends PathfinderMob {
    public StalkerEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
}
