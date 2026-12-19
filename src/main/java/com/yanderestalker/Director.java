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
import com.yanderestalker.chat.PhoneAI;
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
    private boolean asleep, wake;
    private int delay = 10 + random.nextInt(30);
    private int remaining;

    private final boolean allowRetaliation = Boolean.getBoolean("yandere.allowRetaliation");
    private int hugging;
    private long nextHug;
    private int hitDelay;
    private LivingEntity threat;
    private long threatUntil;
    private boolean intimate(ServerPlayer p) {
        return p.getUUID().equals(state.selection.favorite()) && p.isAlive() && !p.isSpectator()
            && near(p, 3) && p.hasLineOfSight(actor) && state.bond.canHug();
    }

    private void hug(ServerPlayer p) {
        if (hugging > 0) { endHug(); return; }
        if (!intimate(p)) {
            p.sendSystemMessage(Component.literal("Давай сначала узнаем друг друга получше."), true);
            return;
        }
        if (server.getTickCount() < nextHug) return;
        nextHug = server.getTickCount()+200;
        hugging = 10;
        remaining = Math.max(remaining,16);
        actor.getNavigation().stop();
        actor.hugging(true);
        signal(p,"hug",60,3);
        p.sendSystemMessage(Component.literal("Он бережно обнимает тебя."),true);
    }

    private void endHug() {
        hugging = 0;
        if (actor != null) actor.hugging(false);
    }
    private boolean protect() {
        if (hitDelay > 0) hitDelay--;
        if (threat == null || !threat.isAlive() || threat.level()!=actor.level()
            || threat.distanceTo(focus)>15 || server.getTickCount()>threatUntil) {
            threat = focus.level().getEntitiesOfClass(Mob.class, focus.getBoundingBox().inflate(10),
                mob -> mob.isAlive() && mob.getTarget()==focus && !focus.isAlliedTo(mob))
                .stream().min(Comparator.comparingDouble(m -> m.distanceTo(focus))).orElse(null);
            threatUntil = server.getTickCount()+120;
        }
        if (threat == null || threat==focus) return false;
        if (threat instanceof ServerPlayer other && (!allowRetaliation || other.isCreative() || other.isSpectator()
                || !focus.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.PVP)
                || !focus.canHarmPlayer(other) || focus.isAlliedTo(other) || state.bond.aggression<75)) return false;
        actor.getNavigation().moveTo(threat,1.25);
        if (hitDelay==0 && actor.distanceTo(threat)<2.4 && actor.hasLineOfSight(threat)) {
            actor.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
            actor.doHurtTarget(focus.level(),threat);
            hitDelay = 3;
            if (threat instanceof ServerPlayer) threat = null;
        }
        return true;
    }

    private final Optional<PhoneAI> ai;
    private boolean waiting;
    private final Memory memory;
    private final Memory.State state;
    private final MinecraftServer server;
    Director(MinecraftServer server) {
        this.server = server;
        ai = PhoneAI.load(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
        memory = server.overworld().getDataStorage().computeIfAbsent(Memory.TYPE);
        state = memory.state;
    }

    void sync(ServerPlayer p) {
        int visible = p.getUUID().equals(state.selection.favorite()) ? state.skin : -1;
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new com.yanderestalker.network.Appearance(visible));
    }

    private int lastRequest=-10, lastReply=-200;
    void phone(ServerPlayer p, com.yanderestalker.network.Request input) {
        if (!p.getUUID().equals(state.selection.favorite()) || !p.isAlive() || p.isSpectator()) return;
        int now=server.getTickCount();
        if (now-lastRequest<3) return;
        lastRequest=now;
        var story=state.story;
        int page=input.action();
        if (!story.unlocked) {
            p.sendSystemMessage(Component.literal("Пока только тишина…"),true);
            return;
        }
        if (page>=10 && page<=12) {
            skin(p,page-10);
            page=2;
        } else if (page==7) {
            page=1;
            var text=input.text().strip().replaceAll("[\\p{Cntrl}§]","");
            if (!waiting && !text.isBlank() && text.length()<=100 && now-lastReply>=160) {
                lastReply=now;
                String fallback=story.reply(state.bond,text);
                var owner=server.getSingleplayerProfile();
                if (ai.isPresent() && owner!=null && p.getUUID().equals(owner.id()) && !Keywords.rejects(text))
                    generate(p,text,fallback,ai.get());
                else story.say(p,fallback);
                memory.setDirty();
            } else {
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,
                    new com.yanderestalker.network.Reply(-1,"Подожди немного…"));
                return;
            }
        } else if (page==8) {
            deliver(p);
            page=5;
        }
        if (page<0 || page>6) return;
        String body=switch(page) {
            case 1 -> String.join("\n",story.messages)+(waiting ? "\nПечатает…" : "");
            case 2 -> "";
            case 3 -> story.status(state.bond);
            case 4 -> story.quest();
            case 5 -> state.bread+state.iron+state.stone==0 ? "Сейчас здесь пусто." : "Хлеб × "+state.bread+"   Железо × "+state.iron+"   Булыжник × "+state.stone;
            case 6 -> String.join("\n",story.history);
            default -> "На связи • Твой сталкер";
        };
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new com.yanderestalker.network.Reply(page,body));
    }

    private void generate(ServerPlayer p,String text,String fallback,PhoneAI bot) {
        UUID id=p.getUUID();
        String context="Настроение: "+state.bond.mood()+". "+(near(p,10)?"Ты рядом.":"Ты вдали.")+
            (p.level().isDarkOutside()?" Сейчас темно.":" Сейчас светло.")+" Задание: "+state.story.quest();
        waiting=true;
        bot.ask(text,context).thenAccept(answer -> server.execute(() -> {
            waiting=false;
            if (!id.equals(state.selection.favorite())) return;
            boolean local=answer.isBlank();
            String line=local ? fallback : answer;
            if (!local) bot.remember(text,line);
            var current=server.getPlayerList().getPlayer(id);
            if (current==null) state.story.rememberAnswer(line);
            else {
                state.story.say(current,line);
                var body=String.join("\n",state.story.messages)+(local?"\nНет связи с ИИ • локальный ответ":"");
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(current,
                    new com.yanderestalker.network.Reply(-2,body));
            }
            memory.setDirty();
        }));
    }

    void building(ServerPlayer p) {
        if (p.getUUID().equals(state.selection.favorite()) && near(p,10) && state.stone>0 && state.bond.trust>=45
                && !p.isCreative() && !p.isSpectator() && p.getMainHandItem().getItem()==net.minecraft.world.item.Items.COBBLESTONE
                && p.getMainHandItem().getCount()<=4) {
            if (p.addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE))) {
                state.stone--;
                state.story.note("Он подал булыжник для стройки.");
                memory.setDirty();
            }
        }
    }

    private void deliver(ServerPlayer p) {
        if (state.bread+state.iron+state.stone==0) return;
        boolean food = state.bread>0;
        boolean stone = !food && state.iron==0;
        var gift = new net.minecraft.world.item.ItemStack(food ? net.minecraft.world.item.Items.BREAD : stone ? net.minecraft.world.item.Items.COBBLESTONE : net.minecraft.world.item.Items.IRON_INGOT);
        if (!p.addItem(gift)) return;
        if (food) state.bread--; else if(stone) state.stone--; else state.iron--;
        state.story.note(food ? "Получен хлеб." : stone ? "Получен булыжник." : "Получено железо.");
        memory.setDirty();
    }

    private int skin(ServerPlayer p, int index) {
        if (!p.getUUID().equals(state.selection.favorite())) return 0;
        state.skin = index;
        memory.setDirty();
        sync(p);
        p.sendSystemMessage(Component.literal("Облик изменён."));
        return 1;
    }

    private boolean signal(ServerPlayer p, String type, int seconds, int points) {
        if (p.isSpectator() || !p.isAlive()) return false;
        if (!state.selection.accept(p.getUUID(), type, server.overworld().getGameTime(), seconds*20, points)) return false;
        memory.setDirty();
        if (type.equals("gift"))
            p.sendSystemMessage(Component.literal("Он бережно забирает подарок."));
        if (state.selection.favorite()!=null) {
            if (points<0) state.bond.adjust(-2,-10,0,15);
            else if (!type.equals("time")) state.bond.reassure(points);
            else state.bond.adjust(1,0,0,0);
        }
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
        if (p.getUUID().equals(state.selection.favorite()) && near(p,24) && !looking
                && p.level().players().stream().anyMatch(o -> o!=p && o.distanceTo(p)<6 && text.contains(o.getScoreboardName()))) {
            state.bond.adjust(0,0,4,0);
            memory.setDirty();
        }
        if (near(p,32) && Keywords.kind(text,looking)) signal(p,"chat",40,4);
    }

    void touch(ServerPlayer p) {
        if (p.isShiftKeyDown() && p.getMainHandItem().isEmpty() && p.getUUID().equals(state.selection.favorite())) {
            if (near(p,3)) hug(p);
            return;
        }
        if (near(p,4) && p.hasLineOfSight(actor) && signal(p,"touch",35,3)) {
            actor.getNavigation().stop();
            remaining = Math.max(remaining,12);
            if (state.selection.favorite()!=null) {
                p.sendSystemMessage(Component.literal(state.bond.canHug()
                    ? "Он раскрывает руки. Присядь и нажми ПКМ пустой рукой."
                    : "Он тихо сжимает твою ладонь."),true);
            }
        }
    }

    void damage(ServerPlayer p, LivingEntity victim) {
        if (victim instanceof ServerPlayer target && target.getUUID().equals(state.selection.favorite()) && p!=target) {
            threat = p;
            threatUntil = server.getTickCount()+200;
            state.bond.adjust(0,0,12,28);
            memory.setDirty();
        }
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
        if (state.selection.favorite()!=null && !online.isEmpty() && server.getTickCount()%20==0) {
            var loved = online.getFirst();
            if (asleep && !loved.isSleeping() && random.nextBoolean()) {
                wake=true;
                delay=1;
            }
            asleep=loved.isSleeping();
            state.bond.ignored++;
            state.story.second(loved,state.bond,near(loved,6));
            if (state.bond.ignored>=180 || state.bond.refusals>1) delay=Math.min(delay,10);
            if (state.bond.refusals>=3 && state.story.seconds%35==0) {
                loved.level().playSound(null,loved.blockPosition(),SoundEvents.WARDEN_HEARTBEAT,net.minecraft.sounds.SoundSource.HOSTILE,.6F,.6F);
                loved.level().sendParticles(ParticleTypes.ASH,loved.getX(),loved.getY()+1,loved.getZ(),50,2,1,2,.02);
            }
            if (state.bond.ignored%20==0) {
                boolean company = loved.level().players().stream().anyMatch(other -> other!=loved && !other.isSpectator() && other.distanceTo(loved)<5);
                state.bond.adjust(0,0,company ? 6 : -4,-2);
                if (company && state.bond.jealousy>=45 && state.bond.ignored%60==0)
                    loved.sendSystemMessage(Component.literal("Почему ты всё время рядом с ними?"));
            }
            memory.setDirty();
        }
        if (actor != null) {
            if (!actor.isAlive() || !online.contains(focus) || actor.level()!=focus.level() || actor.distanceTo(focus)>60) { vanish(); return; }
            Gifts.scan(actor,state,(p,points) -> signal(p,"gift",60,points),(p,bread) -> {
                if (state.story.unlocked && (bread && state.story.task==0 || !bread && state.story.task==3))
                    state.story.complete(p,state.bond);
            });
            for (var p : online) {
                if (near(p,12) && p.hasLineOfSight(actor)) signal(p,"time",20,1);
            }
            if (state.selection.favorite()==null && remaining%16==0 && near(focus,16)
                    && focus.hasLineOfSight(actor) && !focus.isShiftKeyDown())
                focus.sendSystemMessage(Component.literal("Присядь и подойди тихо. Он боится резких движений."),true);
            if (hugging>0) {
                if (!intimate(focus) || --hugging==0) endHug();
                else {
                    actor.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,focus.getEyePosition());
                    if (actor.distanceTo(focus)>1.35) actor.getNavigation().moveTo(focus,.8);
                    else actor.getNavigation().stop();
                    focus.level().sendParticles(ParticleTypes.HEART,actor.getX(),actor.getY()+2,actor.getZ(),1,.25,.15,.25,0);
                    return;
                }
            }
            if (--remaining <= 0) { vanish(); return; }
            boolean chosen = focus.getUUID().equals(state.selection.favorite());
            if (chosen && protect()) return;
            if (chosen && state.bond.refusals>=2 && !near(focus,6)) {
                actor.getNavigation().moveTo(focus,1.0);
                return;
            }
            if (chosen && near(focus,6) && (state.bond.trust>=20 || state.bond.refusals>=2)) {
                actor.getNavigation().stop();
                actor.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,focus.getEyePosition());
                return;
            }
            if (!watch.update(actor, focus)) vanish();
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
            if (player.getUUID().equals(state.selection.favorite())) {
                state.story.visits++;
                if (state.story.visits==1) state.story.say(player,"Видишь силуэт? Это я.");
                if (state.bond.trust>45 && player.getFoodData().needsFood() && state.bread>0) deliver(player);
                memory.setDirty();
            }
            if (state.selection.favorite()==null && state.selection.score(player.getUUID())>=12 && random.nextBoolean())
                player.sendSystemMessage(Component.literal("Я снова нашёл тебя."),true);
            watch = new Watch(random.nextBoolean() || state.bond.trust>=45);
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
        endHug();
        actor = null;
        focus = null;
        threat = null;
        delay = state.selection.favorite() == null ? 32 + random.nextInt(120) : 12 + random.nextInt(state.bond.jealousy>45 ? 18 : 48);
    }

    private boolean spawn(ServerPlayer player) {
        var world = player.level();
        var candidate = YandereStalker.STALKER.create(world, EntitySpawnReason.EVENT);
        if (candidate == null) return false;
        boolean chosen=player.getUUID().equals(state.selection.favorite());
        if (wake || random.nextInt(4)<(chosen ? 3 : 1)) {
            var spot=com.yanderestalker.ai.House.find(player,wake);
            wake=false;
            if (spot!=null) {
                candidate.snapTo(spot.feet(),0,0);
                if (world.noCollision(candidate) && world.addFreshEntity(candidate)) {
                    actor=candidate;
                    if (spot.door() && state.bread>0 && state.selection.score(player.getUUID())>=10) {
                        var food=actor.spawnAtLocation(world,net.minecraft.world.item.Items.BREAD);
                        if (food!=null) {
                            food.setTarget(player.getUUID());
                            state.bread--;
                            state.story.note("У двери оставлен хлеб.");
                            memory.setDirty();
                        }
                    }
                    return true;
                }
            }
        }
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
