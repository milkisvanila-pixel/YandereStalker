package com.yanderestalker;

import com.yanderestalker.entity.StalkerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.particles.ParticleTypes;
import com.yanderestalker.ai.Watch;
import java.util.*;

final class Director {
    private StalkerEntity actor;

    private final Random random = new Random();
    private final Set<UUID> observed = new HashSet<>();
    private ServerPlayer focus;
    private Watch watch;
    private int delay = 10 + random.nextInt(30);
    private int remaining;

    void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        var online = server.getPlayerList().getPlayers().stream()
            .filter(p -> p.isAlive() && !p.isSpectator()).toList();
        if (actor != null) {
            if (!actor.isAlive() || !online.contains(focus) || actor.level() != focus.level()
                    || actor.distanceTo(focus) > 60 || --remaining <= 0 || !watch.update(actor, focus)) vanish();
            return;
        }
        if (online.isEmpty() || --delay > 0) return;
        var choices = new ArrayList<>(online);
        if (choices.stream().allMatch(p -> observed.contains(p.getUUID()))) observed.clear();
        choices.removeIf(p -> observed.contains(p.getUUID()));
        Collections.shuffle(choices, random);
        delay = 8;
        for (var player : choices) {
            if (!spawn(player)) {
                observed.add(player.getUUID());
                continue;
            }
            observed.add(player.getUUID());
            focus = player;
            watch = new Watch(random.nextBoolean());
            remaining = 20 + random.nextInt(38);
            actor.playSound(SoundEvents.ENDERMAN_AMBIENT, 0.35F, 0.65F);
            break;
        }
    }

    private void vanish() {
        if (!actor.isRemoved()) {
            actor.playSound(SoundEvents.ENDERMAN_TELEPORT, 0.35F, 0.7F);
            ((net.minecraft.server.level.ServerLevel) actor.level()).sendParticles(ParticleTypes.SMOKE, actor.getX(), actor.getY()+1, actor.getZ(), 12, .2,.5,.2,.01);
            actor.discard();
        }
        actor = null;
        focus = null;
        delay = 32 + random.nextInt(120);
    }

    private boolean spawn(ServerPlayer player) {
        var world = player.level();
        var candidate = YandereStalker.STALKER.create(world, EntitySpawnReason.EVENT);
        if (candidate == null) return false;
        for (int i = 0; i < 24; i++) {
            double angle = player.getRandom().nextDouble() * Math.PI * 2;
            if (i < 8) angle = Math.toRadians(player.getYRot()+90) + random.nextDouble() - .5;
            int radius = 6 + random.nextInt(19);
            BlockPos base = player.blockPosition().offset((int)(radius*Math.cos(angle)), 0, (int)(radius*Math.sin(angle)));
            for (int dy : new int[]{0,1,-1,2,-2,3,-3}) {
                var pos = base.above(dy);
                if (!world.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4) || !world.getWorldBorder().isWithinBounds(pos)
                    || !world.getBlockState(pos.below()).isSolidRender()
                    || !world.isEmptyBlock(pos) || !world.isEmptyBlock(pos.above())) continue;
                candidate.snapTo(pos, 0, 0);
                if (i < 6 && !player.hasLineOfSight(candidate)) continue;
                if (world.noCollision(candidate) && world.addFreshEntity(candidate)) {
                    actor = candidate;
                    return true;
                }
            }
        }
        return false;
    }
}
