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
import com.yanderestalker.data.Memory;
import com.yanderestalker.chat.Keywords;
import com.yanderestalker.gifts.Gifts;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

final class Director {
    private StalkerEntity actor;

    private final Random random = new Random();
    private final Set<UUID> observed = new HashSet<>();
    private ServerPlayer focus;
    private Watch watch;
    private int delay = 10 + random.nextInt(30);
    private int remaining;

    private final Memory memory;
    private final Memory.State state;
    private final MinecraftServer server;
    Director(MinecraftServer server) {
        this.server = server;
        memory = server.overworld().getDataStorage().computeIfAbsent(Memory.TYPE);
        state = memory.state;
    }

    void sync(ServerPlayer p) {
        int visible = p.getUUID().equals(state.selection.favorite()) ? state.skin : -1;
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new com.yanderestalker.network.Appearance(visible));
    }

    int skin(ServerPlayer p, int index) {
        if (!p.getUUID().equals(state.selection.favorite())) return 0;
        state.skin = index;
        memory.setDirty();
        sync(p);
        p.sendSystemMessage(Component.literal("Облик изменён."));
        return 1;
    }

    private boolean signal(ServerPlayer p, String type, int seconds, int points) {
        if (!state.selection.accept(p.getUUID(), type, server.overworld().getGameTime(), seconds*20, points)) return false;
        memory.setDirty();
        if (points > 1 && state.selection.favorite() == null)
            p.sendSystemMessage(Component.literal(state.selection.score(p.getUUID()) >= 16 ?
                "Он задержал на тебе взгляд." : "Кажется, он тебя заметил."), true);
        return true;
    }

    private boolean near(ServerPlayer p, int range) {
        return actor != null && actor.isAlive() && actor.level()==p.level() && p.distanceTo(actor) <= range;
    }

    void chat(ServerPlayer p, String text) {
        boolean looking = near(p,14) && p.hasLineOfSight(actor)
            && p.getLookAngle().dot(actor.getEyePosition().subtract(p.getEyePosition()).normalize()) > .96;
        if (near(p,32) && Keywords.kind(text,looking)) signal(p,"chat",40,4);
    }

    void touch(ServerPlayer p) {
        if (near(p,5)) signal(p,"touch",35,3);
    }

    void damage(ServerPlayer p, LivingEntity victim) {
        if (victim == actor) signal(p,"attack",2,-8);
        else if (near(p,20) && victim instanceof Mob mob && mob.getTarget()==actor) signal(p,"protect",30,6);
    }

    void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        var online = server.getPlayerList().getPlayers().stream()
            .filter(p -> p.isAlive() && !p.isSpectator()).toList();
        if (state.selection.decide()) {
            memory.setDirty();
            var chosen = server.getPlayerList().getPlayer(state.selection.favorite());
            if (chosen != null) sync(chosen);
            if (chosen != null) chosen.sendSystemMessage(Component.literal("Теперь я вижу только тебя."));
        }
        if (state.selection.favorite() != null)
            online = online.stream().filter(p -> p.getUUID().equals(state.selection.favorite())).toList();
        if (actor != null) {
            if (!actor.isAlive()) { vanish(); return; }
            Gifts.scan(actor,state,(p,points) -> signal(p,"gift",60,points));
            for (var p : online) {
                if (near(p,12) && p.hasLineOfSight(actor)) signal(p,"time",20,1);
            }
            if (!actor.isAlive() || !online.contains(focus) || actor.level() != focus.level()
                    || actor.distanceTo(focus) > 60 || --remaining <= 0 || !watch.update(actor, focus)) vanish();
            return;
        }
        if (online.isEmpty() || --delay > 0) return;
        var choices = new ArrayList<>(online);
        if (choices.stream().allMatch(p -> observed.contains(p.getUUID()))) observed.clear();
        choices.removeIf(p -> observed.contains(p.getUUID()));
        Collections.shuffle(choices, random);
        if (random.nextBoolean()) choices.sort(Comparator.comparingInt(p -> -state.selection.score(p.getUUID())));
        delay = 8;
        for (var player : choices) {
            if (!spawn(player)) {
                observed.add(player.getUUID());
                continue;
            }
            observed.add(player.getUUID());
            focus = player;
            watch = new Watch(random.nextBoolean());
            remaining = 20 + random.nextInt(38) + Math.min(25,state.selection.score(player.getUUID()));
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
        delay = state.selection.favorite() == null ? 32 + random.nextInt(120) : 12 + random.nextInt(48);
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
