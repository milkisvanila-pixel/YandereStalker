package com.yanderestalker.ai;

import com.yanderestalker.entity.StalkerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;

public final class Watch {
    private final boolean approach;
    private double lastDistance;
    private int retreat;

    public Watch(boolean approach) { this.approach = approach; }

    public static boolean shouldFlee(double distance, double closing, boolean quiet, boolean sprint) {
        if (quiet && !sprint) return false;
        return distance < 5 || distance < 11 && (sprint || closing > 1.4);
    }

    public boolean update(StalkerEntity actor, ServerPlayer player) {
        actor.lookAt(Anchor.EYES, player.getEyePosition());
        var nav = actor.getNavigation();
        double distance = actor.distanceTo(player);
        if (retreat > 0) return --retreat > 0;
        if (shouldFlee(distance, lastDistance-distance, player.isShiftKeyDown(), player.isSprinting())) {
            nav.stop();
            if (!cover(actor, player)) return false;
            retreat = 7;
        } else if (approach && distance > 9) {
            nav.moveTo(player, 0.78);
        } else nav.stop();
        lastDistance = distance;
        return true;
    }

    private boolean cover(StalkerEntity actor, ServerPlayer player) {
        var level = player.level();
        for (int i = 0; i < 20; i++) {
            var pos = actor.blockPosition().offset(actor.getRandom().nextInt(13)-6, 0, actor.getRandom().nextInt(13)-6);
            if (!level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)
                    || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())
                    || !level.getBlockState(pos.below()).isSolidRender()) continue;
            var feet = Vec3.atBottomCenterOf(pos);
            if (feet.distanceTo(player.position()) < 5) continue;
            var hit = level.clip(new ClipContext(player.getEyePosition(), feet.add(0,1.6,0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK &&
                actor.getNavigation().moveTo(feet.x, feet.y, feet.z, 1.2)) return true;
        }
        return false;
    }
}
