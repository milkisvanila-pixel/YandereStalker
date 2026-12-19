package com.yanderestalker.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;

// Search only loaded blocks near a bed or the player, once per visit.
public record House(BlockPos feet, boolean door) {
    public static House find(ServerPlayer player, boolean wake) {
        var level=player.level();
        var origin=player.blockPosition();
        var bed=player.getRespawnConfig();
        if (bed!=null && bed.respawnData().dimension().equals(level.dimension())
                && bed.respawnData().pos().closerThan(origin,20)) origin=bed.respawnData().pos();
        House best=null;
        int value=-1;
        for (var pos : BlockPos.betweenClosed(origin.offset(-9,-2,-9),origin.offset(9,3,9))) {
            if (!level.getChunkSource().hasChunk(pos.getX()>>4,pos.getZ()>>4)) continue;
            var state=level.getBlockState(pos);
            boolean door=state.is(BlockTags.DOORS);
            boolean window=state.getBlock()==Blocks.GLASS || state.getBlock()==Blocks.GLASS_PANE;
            if (!door && !window && !state.is(BlockTags.FENCES) && !state.is(BlockTags.LOGS)) continue;
            int priority=window && wake ? 12 : door ? 7 : window ? 6 : 1;
            priority+=player.getRandom().nextInt(4);
            if (priority<=value) continue;
            for (var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var feet=pos.relative(side).below(window ? 1 : 0);
                if (!level.getChunkSource().hasChunk(feet.getX()>>4,feet.getZ()>>4)
                    || !level.getWorldBorder().isWithinBounds(feet) || feet.closerThan(player.blockPosition(),3)
                    || !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())
                    || !level.getBlockState(feet.below()).isSolidRender()) continue;
                value=priority;
                best=new House(feet.immutable(),door);
                if (wake && window) return best;
                break;
            }
        }
        return best;
    }
}
