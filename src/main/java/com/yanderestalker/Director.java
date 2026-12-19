package com.yanderestalker;

import com.yanderestalker.entity.StalkerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.core.BlockPos;

final class Director {
    private StalkerEntity actor;

    void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0 || actor != null && !actor.isRemoved()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isAlive() && !player.isSpectator() && spawn(player)) break;
        }
    }

    private boolean spawn(ServerPlayer player) {
        var world = player.level();
        var candidate = YandereStalker.STALKER.create(world, EntitySpawnReason.EVENT);
        if (candidate == null) return false;
        for (int i = 0; i < 24; i++) {
            double angle = player.getRandom().nextDouble() * Math.PI * 2;
            int radius = 8 + player.getRandom().nextInt(13);
            BlockPos base = player.blockPosition().offset((int)(radius*Math.cos(angle)), 0, (int)(radius*Math.sin(angle)));
            for (int dy : new int[]{0,1,-1,2,-2,3,-3}) {
                var pos = base.above(dy);
                if (!world.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4) || !world.getWorldBorder().isWithinBounds(pos)
                    || !world.getBlockState(pos.below()).isSolidRender()
                    || !world.isEmptyBlock(pos) || !world.isEmptyBlock(pos.above())) continue;
                candidate.snapTo(pos, 0, 0);
                if (world.noCollision(candidate) && world.addFreshEntity(candidate)) {
                    actor = candidate;
                    return true;
                }
            }
        }
        return false;
    }
}
