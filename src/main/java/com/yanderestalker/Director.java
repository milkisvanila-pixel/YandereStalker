package com.yanderestalker;

import com.yanderestalker.network.Look;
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
    private UUID confirmReset;
    private int resetUntil;

    String debug(ServerPlayer p,String action) {
        if(action.startsWith("ai ")) return aiCommand(p,action);
        String[] words=action.split(" ");
        memory.setDirty();
        switch(action) {
            case "reset": confirmReset=p.getUUID(); resetUntil=server.getTickCount()+300;
                return "Сброс удалит спутника, вещи и отношения. В течение 15 с введи /yandere reset confirm";
            case "reset confirm":
                if(!p.getUUID().equals(confirmReset) || server.getTickCount()>resetUntil) return "Сначала /yandere reset";
                if(actor!=null) actor.discard();
                actor=null; memory.actor=null; memory.state=state=new Memory.State();
                ai.ifPresent(PhoneAI::clear);
                confirmReset=null; observed.clear(); delay=20; hugging=0; threat=null;
                server.getPlayerList().getPlayers().forEach(this::sync);
                return "Состояние сброшено.";
            case "locate": snapshot(); return state.identity==null?"Пока не появлялся":state.identity+" • "+state.dimension+
                " "+state.x+" "+state.y+" "+state.z+(state.dead?" • погиб":state.hidden?" • скрыт":actor==null?" • выгружен":"");
            case "spawn": if(state.identity!=null || actor!=null) return "Уже существует. Используй /yandere summon";
            case "summon": return summon(p)?"Рядом. "+state.identity:"Нет свободного места или нужен revive";
            case "despawn": snapshot(); state.hidden=true; if(actor!=null) actor.discard(); actor=null; return "Скрыт до summon.";
            case "revive":
                if(!state.dead) return "Он жив.";
                if(actor!=null) actor.discard();
                actor=null; state.dead=false;
                if(!summon(p)) { state.dead=true; return "Нет места."; }
            case "heal": if(actor==null) return "Сначала summon";
                actor.setHealth(actor.getMaxHealth()); actor.hunger=20; actor.removeAllEffects(); return "Здоровье восстановлено.";
            case "inventory": if(!near(p,7)) return "Подойди ближе."; actor.open(p); return "Инвентарь открыт";
            case "horror enable": state.horror=1; return "Хоррор включён.";
            case "horror disable": case "event stop": state.horror=0; return "Хоррор выключен.";
            case "event list": return "heartbeat, whisper, knock";
            case "skip cooldowns": state.selection.clearTimers(); nextHug=0; delay=0; lastReply=-200; return "Задержки сброшены.";
            case "progression list": return String.join(" → ",Journey.STEPS);
        }
        if(action.startsWith("progression ")) {
            state.progression=Math.clamp(words[1].equals("next")?state.progression+1:Integer.parseInt(words[2])-1,0,16);
            return Journey.STEPS[state.progression];
        }
        if(state.selection.favorite()!=null && !p.getUUID().equals(state.selection.favorite())) return "Уже выбрал другого игрока.";
        if(action.startsWith("emotion ")) {
            state.bond.set(words[2],Integer.parseInt(words[3]));
            return state.story.status(state.bond);
        }
        if(action.startsWith("stage ") || action.equals("relationship max") || action.equals("skip intro")) {
            int value=action.equals("relationship max") ? 6 : action.equals("skip intro") ? 3 :
                words[1].equals("set") ? Integer.parseInt(words[2]) : state.stage+(words[1].equals("next")?1:-1);
            state.stage=Math.clamp(value,0,6);
            state.selection.bind(p.getUUID()); sync(p);
            state.story.unlocked=true;
            state.story.visits=2;
            state.bond=new com.yanderestalker.relationship.Bond();
            state.bond.love=state.bond.trust=state.bond.attachment=state.stage*100/6;
            if(!state.dead) summon(p);
            return "Этап "+state.stage+" • "+state.story.status(state.bond);
        }
        if(state.selection.favorite()==null) return "Сначала /yandere skip intro";
        if(action.startsWith("interaction ")) return interact(p,words[1]);
        if(action.startsWith("event trigger ")) {
            var sound=switch(words[2]) {
                case "knock" -> SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR;
                case "whisper" -> SoundEvents.ENDERMAN_STARE;
                default -> SoundEvents.WARDEN_HEARTBEAT;
            };
            p.level().playSound(null,p.blockPosition(),sound,net.minecraft.sounds.SoundSource.HOSTILE,.5F,.7F);
            return words[2];
        }
        if(action.equals("home")) return setHome(p);
        if(action.startsWith("task ")) {
            if(words.length==2) return order(p,words[1]);
            if(words[1].equals("attack")) {
                if(actor==null) return "Сначала summon";
                threat=p.level().getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(12),
                    m -> m instanceof net.minecraft.world.entity.monster.Enemy && !m.isAlliedTo(p)
                        && m.getType().getDescriptionId().endsWith("."+words[2])).stream().findFirst().orElse(null);
                if(threat==null) return "Цель не найдена.";
                threatUntil=server.getTickCount()+300;
                return order(p,"defend");
            }
            String job=words[2].replace("_ore","").replace("oak_log","wood").replace("oak_planks","planks").replace("house","hut").replace("stick","sticks");
            return state.jobs.propose(Collections.nCopies(words.length>3?Integer.parseInt(words[3]):1,job));
        }
        return "Неизвестное действие";
    }

    private String setHome(ServerPlayer p) {
        var pos=p.blockPosition();
        state.hx=pos.getX();state.hy=pos.getY();state.hz=pos.getZ();
        state.homeDimension=p.level().dimension().identifier().toString();
        state.story.note("Дом • "+pos.toShortString());
        memory.setDirty();
        return "Наш дом • "+pos.toShortString();
    }

    private String order(ServerPlayer p,String action) {
        if(hugging>0 || actor!=null && actor.isSleeping()) return "Сначала закончим жест или сон.";
        if(action.equals("home") && !state.homeDimension.equals(p.level().dimension().identifier().toString()))
            return "Сначала отметь дом в этом измерении.";
        if(Jobs.VERBS.contains(action)) return state.jobs.propose(List.of(action));
        if(action.equals("confirm")) {
            if(!state.jobs.pending.isEmpty()) state.task="work";
            return state.jobs.confirm(p);
        }
        state.jobs.clear();
        state.task=action.equals("cancel")?"wait":action;
        if(actor!=null) actor.getNavigation().stop();
        memory.setDirty();
        return switch(state.task) {
            case "follow" -> "Иду с тобой.";
            case "home" -> "Возвращаюсь домой.";
            case "defend" -> "Я прикрою тебя.";
            default -> "Подожду здесь.";
        };
    }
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
        if(actor.isSleeping()) return;
        if (!intimate(p)) {
            p.sendSystemMessage(Component.literal("Давай сначала узнаем друг друга получше."), true);
            return;
        }
        if (server.getTickCount() < nextHug) return;
        nextHug = server.getTickCount()+200;
        hugging = 10;
        remaining = Math.max(remaining,16);
        actor.getNavigation().stop();
        actor.stopUsingItem();
        actor.hugging(true);
        signal(p,"hug",60,3);
        p.sendSystemMessage(Component.literal("Он бережно обнимает тебя."),true);
    }

    private void endHug() {
        hugging = 0;
        if (actor != null) actor.hugging(false);
    }
    private int warnAfter,lootUntil;
    private void survival(ServerPlayer p) {
        if(actor.isUsingItem() && (threat==null || !threat.isAlive() || actor.distanceTo(threat)>5))
            actor.stopUsingItem();
        if(server.getTickCount()<lootUntil) {
            for(var item:p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,actor.getBoundingBox().inflate(2))) {
                if(item.getOwner()!=null || item.hasPickUpDelay() || item.getAge()>100 || !actor.hasLineOfSight(item)) continue;
                var rest=actor.bag.addItem(item.getItem().copy());
                if(rest.isEmpty()) item.discard(); else item.setItem(rest);
                break;
            }
        }
        if(server.getTickCount()%80!=0) return;
        for(int i=0;i<36;i++) {
            var stack=actor.bag.getItem(i);
            if(stack.isEmpty()) continue;
            if(actor.getHealth()<12 && stack.is(net.minecraft.world.item.Items.POTION)) {
                var contents=stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
                if(contents!=null && (contents.is(net.minecraft.world.item.alchemy.Potions.HEALING)
                        || contents.is(net.minecraft.world.item.alchemy.Potions.STRONG_HEALING))) {
                    actor.bag.setItem(i,stack.finishUsingItem(p.level(),actor));
                    return;
                }
            }
            if(p.getFoodData().getFoodLevel()<10 && actor.hunger>=14 && near(p,4)
                && stack.is(net.minecraft.world.item.Items.BREAD) && p.addItem(stack.copyWithCount(1))) {
                stack.shrink(1); state.story.say(p,"Поешь. Я не хочу потерять тебя."); return;
            }
        }
    }

    private boolean shoot() {
        if(!(threat instanceof net.minecraft.world.entity.monster.Enemy) || actor.distanceTo(threat)<5 ||
            !actor.hasLineOfSight(threat) || actor.bag.countItem(net.minecraft.world.item.Items.ARROW)==0) return false;
        for(int i=0;i<36;i++) {
            var stack=actor.bag.getItem(i);
            if(!stack.is(net.minecraft.world.item.Items.BOW) && !stack.is(net.minecraft.world.item.Items.CROSSBOW)) continue;
            actor.hand(i);
            actor.getNavigation().stop();
            if(hitDelay>0) return true;
            var ammo=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW);
            var shot=net.minecraft.world.entity.projectile.ProjectileUtil.getMobArrow(actor,ammo,1f,stack);
            var direction=threat.getBoundingBox().getCenter().subtract(shot.position());
            double ticks=direction.horizontalDistance()/1.8;
            double drop=.025*ticks*Math.max(0,ticks-1);
            shot.shoot(direction.x,direction.y+drop,direction.z,1.8f,1f);
            if(focus.level().addFreshEntity(shot)) {
                actor.bag.removeItemType(net.minecraft.world.item.Items.ARROW,1);
                stack.hurtAndBreak(1,actor,net.minecraft.world.InteractionHand.MAIN_HAND);
                actor.playSound(SoundEvents.SKELETON_SHOOT,.5f,1);
            }
            hitDelay=4;
            return true;
        }
        return false;
    }

    private boolean protect() {
        if (hitDelay > 0) hitDelay--;
        if (threat == null || !threat.isAlive() || threat.level()!=actor.level()
            || threat.distanceTo(focus)>15 || server.getTickCount()>threatUntil) {
            threat = focus.level().getEntitiesOfClass(Mob.class, focus.getBoundingBox().inflate(10),
                mob -> mob.isAlive() && (mob.getTarget()==focus || mob.getTarget()==actor || state.task.equals("defend") && mob instanceof net.minecraft.world.entity.monster.Enemy) && !focus.isAlliedTo(mob))
                .stream().min(Comparator.comparingDouble(m -> m.distanceTo(focus))).orElse(null);
            threatUntil = server.getTickCount()+120;
        }
        if (threat == null || threat==focus) return false;
        if (threat instanceof ServerPlayer other && (!allowRetaliation || other.isCreative() || other.isSpectator()
                || !focus.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.PVP)
                || !focus.canHarmPlayer(other) || focus.isAlliedTo(other) || state.bond.aggression<75)) return false;
        if(server.getTickCount()>warnAfter) {
            warnAfter=server.getTickCount()+400;
            focus.sendSystemMessage(Component.literal("Осторожно! ").append(threat.getDisplayName()),true);
            state.story.note("Опасность • "+threat.blockPosition().toShortString());
        }
        lootUntil=server.getTickCount()+120;
        if(actor.getHealth()<9 || threat.getType().getDescriptionId().endsWith(".creeper") && actor.distanceTo(threat)<5) {
            var away=actor.position().subtract(threat.position()).normalize().scale(6).add(actor.position());
            actor.getNavigation().moveTo(away.x,away.y,away.z,1.4);
            state.bond.fear=Math.min(100,state.bond.fear+3);
            return true;
        }
        actor.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,threat.getEyePosition());
        if(shoot()) return true;
        if(hitDelay>0 && actor.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD) && !actor.isUsingItem())
            actor.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
        for(int i=0;i<36;i++) {
            var held=actor.bag.getItem(i);
            if(held.is(net.minecraft.tags.ItemTags.SWORDS) || held.is(net.minecraft.tags.ItemTags.AXES)) { actor.hand(i); break; }
        }
        actor.getNavigation().moveTo(threat,1.25);
        if (hitDelay==0 && actor.distanceTo(threat)<2.4 && actor.hasLineOfSight(threat)) {
            actor.stopUsingItem();
            actor.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
            if(actor.doHurtTarget(focus.level(),threat) && !(threat instanceof ServerPlayer)) state.jobs.skills.xp++;
            hitDelay = 3;
            if (threat instanceof ServerPlayer) threat = null;
        }
        return true;
    }

    private Optional<PhoneAI> ai;
    private boolean addressedChat;
    private boolean waiting;
    private PhoneAI testing;
    private final Memory memory;
    private Memory.State state;
    private final MinecraftServer server;
    Director(MinecraftServer server) {
        this.server = server;
        ai = PhoneAI.load(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
        try { addressedChat=com.yanderestalker.chat.ChatSettings.load(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()).chat; }
        catch(Exception ignored) { addressedChat=false; }
        memory = server.overworld().getDataStorage().computeIfAbsent(Memory.TYPE);
        state = memory.state;
    }

    private boolean soloOwner(ServerPlayer p) {
        var profile=server.getSingleplayerProfile();
        return profile!=null && profile.id().equals(p.getUUID()) && state.selection.favorite()==null;
    }
    private boolean canStyle(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && (soloOwner(p) || p.getUUID().equals(state.selection.favorite()));
    }
    private int lastLook=-100;
    void look(ServerPlayer p,Look look) {
        if(!canStyle(p) || server.getTickCount()-lastLook<40
            || look.pixels().length!=16384 || !look.name().matches("[\\p{L}0-9 _-]{1,24}") || look.name().isBlank()) return;
        lastLook=server.getTickCount();
        state.pickedSkin=true; state.skin=3;
        state.pixels=Base64.getEncoder().encodeToString(look.pixels());
        state.name=look.name().strip(); state.slim=look.slim();
        memory.setDirty();
        server.getPlayerList().getPlayers().forEach(this::sync);
    }

    void sync(ServerPlayer p) {
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,
            new Look(state.name,state.slim,Base64.getDecoder().decode(state.pixels)));
        int visible = (p.getUUID().equals(state.selection.favorite()) || soloOwner(p) && state.pickedSkin) ? state.skin : -1;
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new com.yanderestalker.network.Appearance(visible));
    }

    private int lastStatus=-20;
    private void status(ServerPlayer p,int action) {
        if(!p.getUUID().equals(state.selection.favorite())) {
            if(action==60) p.sendSystemMessage(Component.literal("Сначала познакомься со спутником • K → Начать чат"),true);
            return;
        }
        int now=server.getTickCount();
        if(now==lastStatus) return;
        lastStatus=now;
        var jobs=state.jobs;
        var skills=jobs.skills;
        if(action>=61 && action<=63) skills.train(action-60);
        if(action==64) jobs.clearPath=!jobs.clearPath;
        if(action>=61 && action<=64) memory.setDirty();
        boolean live=actor!=null && actor.isAlive() && !actor.isRemoved();
        var pos=live?actor.blockPosition():new BlockPos(state.x,state.y,state.z);
        String where=live?actor.level().dimension().identifier().getPath():state.dimension;
        String distance=live && p.level()==actor.level()?Math.round(actor.distanceTo(p))+" м":"другое измерение";
        String label=state.dead?"Погиб":state.hidden?"Скрыт":!live?"Последняя позиция":distance;
        String hp=live?"Здоровье "+(int)actor.getHealth()+"/"+(int)actor.getMaxHealth()+"    Еда "+actor.hunger+"/20":"Нет связи";
        String work=jobs.activity.isBlank()?taskName():jobs.activity;
        panel(p,action==60?60:65,label+" • "+where+"\nXYZ  "+pos.toShortString()+"\n"+hp+"    Доверие "+state.bond.trust+
            "\n"+work+"\n"+skills.xp+"\n"+skills.points()+"\n"+skills.power+"\n"+skills.vitality+"\n"+skills.mining+"\n"+jobs.clearPath);
    }

    private int lastRequest=-10, lastReply=-200;
    void phone(ServerPlayer p, com.yanderestalker.network.Request input) {
        if (!canStyle(p)) return;
        int requested=input.action();
        if(requested>=60 && requested<=65) { status(p,requested); return; }
        boolean early=soloOwner(p) || !state.story.unlocked && !near(p,5);
        if(early && (requested==0 || requested==2 || requested>=10 && requested<=12)) {
            if(server.getTickCount()-lastRequest<3) return;
            lastRequest=server.getTickCount();
            if(requested>=10) skin(p,requested-10);
            panel(p,2,"early");
            return;
        }
        if(soloOwner(p)) return;
        int now=server.getTickCount();
        if (now-lastRequest<3) return;
        lastRequest=now;
        state.bond.ignored=0;
        var story=state.story;
        int page=input.action();
        if(page==20) page=1;
        else if(page==26) page=2;
        else if(page==27) page=6;
        else if(page>=19) { menu(p,page); return; }
        if (!story.unlocked && !near(p,5)) {
            p.sendSystemMessage(Component.literal("Пока только тишина…"),true);
            return;
        }
        if (page>=10 && page<=12) {
            skin(p,page-10);
            page=2;
        } else if (page==7) {
            page=1;
            var text=input.text().strip().replaceAll("[\\p{Cntrl}§]","");
            if (text.length()>100 || !talk(p,text)) {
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

    private static String items(net.minecraft.world.Container bag) {
        var list=new StringBuilder();
        for(int i=0;i<bag.getContainerSize() && list.length()<360;i++) {
            var stack=bag.getItem(i);
            if(!stack.isEmpty()) list.append(i).append('=').append(stack.getItem()).append('*').append(stack.getCount()).append(' ');
        }
        return list.toString();
    }
    private String context(ServerPlayer p) {
        var w=p.level();
        var pos=p.blockPosition();
        var around=new HashSet<String>();
        BlockPos.betweenClosedStream(pos.offset(-3,-1,-3),pos.offset(3,2,3))
            .filter(q -> w.getChunkSource().hasChunk(q.getX() >> 4,q.getZ() >> 4))
            .forEach(q -> around.add(w.getBlockState(q).getBlock().toString()));
        var mobs=w.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(10)).stream()
            .limit(10).map(m -> m.getType().getDescriptionId()+(m.getTarget()==p?"!":"")).toList();
        var notes=state.story.history;
        return " Игрок "+pos.toShortString()+" HP "+p.getHealth()+" еда "+p.getFoodData().getFoodLevel()+" "+items(p.getInventory())+
            " Спутник "+(actor==null?"вдали":actor.blockPosition().toShortString()+" HP "+actor.getHealth()+" еда "+actor.hunger+
            " слоты 27 рука 36-40 броня и вторая рука "+items(actor.bag))+" "+w.dimension().identifier()+" "+w.getBiome(pos).unwrapKey()+
            " дождь "+w.isRaining()+" блоки "+around.stream().limit(14).toList()+" мобы "+mobs+
            " доверие "+state.bond.trust+" цель "+Journey.STEPS[state.progression]+" задача "+state.task+state.jobs.queue+
            " память "+notes.subList(Math.max(0,notes.size()-3),notes.size());
    }

    private boolean eligible(ServerPlayer p,PhoneAI bot) {
        var owner=server.getSingleplayerProfile();
        return bot.enabled && (owner==null?bot.multiplayer:p.getUUID().equals(owner.id()));
    }
    private String aiCommand(ServerPlayer p,String action) {
        if(ai.isEmpty()) return "Проверь enabled, apiKey и baseUrl в config/yandere-ai.properties. Затем перезапусти мир.";
        var bot=ai.get();
        if(action.equals("ai disable")) bot.enabled=false;
        if(action.equals("ai enable")) bot.enabled=true;
        if(action.startsWith("ai ask ") || action.equals("ai test")) {
            if(!eligible(p,bot) || !p.getUUID().equals(state.selection.favorite())) return "Нужны разрешение ИИ и привязка.";
            if(waiting || testing!=null || bot.busy()) return "Уже жду ответа.";
            if(action.equals("ai test")) {
                bot.ask("Ответь: связь есть.","Проверка связи.").thenAccept(line->server.execute(()->
                    p.sendSystemMessage(Component.literal(line.isEmpty()?"Ошибка • "+bot.status:"Связь есть"))));
                return "Проверяю…";
            }
            String text=action.substring(7);
            if(text.length()>100) return "До 100 символов.";
            generate(p,text,state.story.reply(state.bond,text),bot);
            return "Проверяю…";
        }
        return bot.info();
    }

    // Invoked only via the in-process client on the integrated server thread.
    void configure(com.yanderestalker.chat.ChatSettings options,String key,int action,java.util.function.Consumer<String> reply) {
        var profile=server.getSingleplayerProfile();
        var player=profile==null?null:server.getPlayerList().getPlayer(profile.id());
        if(player==null) { reply.accept("Открой одиночный мир"); return; }
        if(testing!=null || waiting || ai.filter(PhoneAI::busy).isPresent()) { reply.accept("Дождись ответа ИИ"); return; }
        if(action==2 && !options.enabled) { reply.accept("Сначала включи ИИ"); return; }
        if(action==1 && state.selection.favorite()!=null && !player.getUUID().equals(state.selection.favorite())) {
            reply.accept("У спутника уже есть другой хозяин"); return;
        }
        try {
            if(action==2) {
                var probe=options.probe(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir(),key);
                probe.inheritRateLimit(ai.orElse(null));
                testing=probe;
                probe.ask("Ответь одним словом: привет","Проверка связи.").thenAccept(line -> server.execute(()->{
                    ai.ifPresent(current->current.copyUsage(probe));
                    testing=null;
                    reply.accept(line.isEmpty()?"Ошибка • "+probe.status:"Связь есть • нажми Сохранить");
                }));
                return;
            }
            var next=options.save(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir(),key);
            next.ifPresent(bot -> bot.inheritRateLimit(ai.orElse(null)));
            ai.ifPresent(old->old.enabled=false);
            ai=next;
            addressedChat=options.chat;
        } catch(IllegalArgumentException ex) { reply.accept(ex.getMessage()); return; }
        catch(Exception ex) { reply.accept("Не удалось сохранить настройки"); return; }
        if(action==1) {
            if(state.selection.favorite()==null) {
                state.selection.bind(player.getUUID());
                focus=player;
                sync(player);
                if(actor!=null) snapshot();
            }
            state.story.unlocked=true;
            state.story.visits=Math.max(state.story.visits,2);
            if(!state.dead && !state.hidden && !near(player,6) && state.task.equals("follow")) summon(player);
            memory.setDirty();
            state.story.say(player,"Я здесь. Напиши в чат «Сталкер, привет!»");
            reply.accept("Начали");
        } else reply.accept("Сохранено");
    }

    private boolean talk(ServerPlayer p,String text) { return talk(p,text,true); }
    private boolean talk(ServerPlayer p,String text,boolean online) {
        int now=server.getTickCount();
        String command=Keywords.instruction(text);
        if(text.isBlank() || text.length()>256 || command.isEmpty() && (waiting || testing!=null || now-lastReply<30)) return false;
        if(command.isEmpty()) lastReply=now;
        if(soloOwner(p) && (!command.isEmpty() || !Jobs.local(text).isEmpty())) {
            p.sendSystemMessage(Component.literal("Сначала познакомимся. Для быстрого старта нажми K → Начать чат."));
            return true;
        }
        if(!command.isEmpty()) {
            String result=switch(command) {
                case "hug","kiss" -> interact(p,command);
                default -> order(p,command);
            };
            state.story.say(p,result);
            memory.setDirty();
            return true;
        }
        String fallback=soloOwner(p)?"Я вижу тебя. А ты меня?":state.story.reply(state.bond,text);
        if(online && ai.isPresent() && eligible(p,ai.get()) && !Keywords.rejects(text))
            generate(p,text,fallback,ai.get());
        else {
            String job=Jobs.local(text);
            state.story.say(p,job.isEmpty() || Keywords.rejects(text)?fallback:order(p,job));
        }
        memory.setDirty();
        return true;
    }

    private void generate(ServerPlayer p,String text,String fallback,PhoneAI bot) {
        generate(p,text,fallback,bot,false);
    }
    private void generate(ServerPlayer p,String text,String fallback,PhoneAI bot,boolean proactive) {
        UUID id=p.getUUID();
        String context=(soloOwner(p)?"Вы ещё незнакомы. Наблюдай издалека, говори загадочно, без ласки. ":
            state.bond.canHug()?"Вы близки. ":"Держи дистанцию, без нежности и признаний. ")+"Настроение: "+state.bond.mood()+". "+(near(p,10)?"Ты рядом.":"Ты вдали.")+
            (p.level().isDarkOutside()?" Сейчас темно.":" Сейчас светло.")+" Задание: "+state.story.quest();
        if(bot.worldContext) context+=context(p);
        var original=state;
        waiting=true;
        bot.ask(text,context).thenAccept(answer -> server.execute(() -> {
            waiting=false;
            if (state!=original || !bot.enabled || (!id.equals(state.selection.favorite()) && !soloOwner(p))) return;
            var parsed=PhoneAI.parse(answer);
            boolean local=parsed.text().isBlank();
            String line=local ? fallback+" • "+bot.status : parsed.text();
            if(!proactive && !soloOwner(p) && bot.worldContext && !parsed.actions().isEmpty()) line+=" "+state.jobs.propose(parsed.actions());
            else if(!proactive && !soloOwner(p) && !Jobs.local(text).isEmpty()) line+=" "+state.jobs.propose(List.of(Jobs.local(text)));
            if (!local && !proactive) bot.remember(text,line);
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
        if (!canStyle(p)) return 0;
        state.pickedSkin=true;
        state.pixels=""; state.name="Яндере"; state.slim=false;
        state.skin = index;
        memory.setDirty();
        server.getPlayerList().getPlayers().forEach(this::sync);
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
        var profile=server.getSingleplayerProfile();
        boolean solo=profile!=null && p.getUUID().equals(profile.id()) && server.getPlayerList().getPlayerCount()==1;
        if(canStyle(p) && (addressedChat || solo)) {
            var message=com.yanderestalker.chat.ChatSettings.addressed(text,state.name);
            boolean named=!message.isEmpty();
            // Unaddressed public chat never goes to an external provider.
            if(!named && solo) {
                if(!Keywords.instruction(text).isEmpty() || Keywords.kind(text,true)
                    || !Jobs.local(text).isEmpty() && !Keywords.rejects(text))
                    message=text;
                else p.sendSystemMessage(Component.literal("Для ответа начни с «Сталкер, …» • K — настройки"),true);
            }
            if(!message.isEmpty()) {
                if(!talk(p,message,named && addressedChat)) p.sendSystemMessage(Component.literal("Подожди ответа и повтори сообщение."),true);
                if(!soloOwner(p)) return;
            }
        }
        boolean looking = near(p,14) && p.hasLineOfSight(actor)
            && p.getLookAngle().dot(actor.getEyePosition().subtract(p.getEyePosition()).normalize()) > .96;
        if (p.getUUID().equals(state.selection.favorite()) && near(p,24) && !looking
                && p.level().players().stream().anyMatch(o -> o!=p && o.distanceTo(p)<6 && text.contains(o.getScoreboardName()))) {
            state.bond.adjust(0,0,4,0);
            memory.setDirty();
        }
        if (near(p,32) && Keywords.kind(text,looking)) signal(p,"chat",40,4);
    }

    private static final String[] GESTURES={"hug","kiss","hold_hand","pat","compliment","gift","sorry","sit","sleep","end"};
    private int sleepUntil;
    private String interact(ServerPlayer p,String key) {
        if(!near(p,3) || !p.hasLineOfSight(actor)) return "Подойди поближе.";
        if(key.equals("end")) {
            if(actor.isSleeping()) actor.stopSleeping();
            endHug(); return "Я рядом.";
        }
        if(hugging>0 || actor.isSleeping()) return "Сначала закончим.";
        if(server.getTickCount()<nextHug) return "Дай мне пару секунд.";
        var b=state.bond;
        String answer;
        int pose=0;
        switch(key) {
            case "gift" -> {
                var item=p.getMainHandItem();
                if(item.isEmpty() || !actor.bag.addItem(item.copyWithCount(1)).isEmpty()) return "Проверь руку и место в рюкзаке.";
                state.story.note("Подарок • "+item.getHoverName().getString());
                item.shrink(1); answer="Ты выбрал это для меня?";
            }
            case "compliment" -> answer="Скажи это ещё раз…";
            case "sorry" -> { b.refusals=0; b.resentment=0; answer="Давай забудем об этом."; }
            default -> {
                if(!intimate(p) || (key.equals("kiss") && b.trust<70)) return "Пока рано. Давай узнаем друг друга.";
                switch(key) {
                    case "hug" -> { hug(p); return "Он обнимает тебя."; }
                    case "kiss" -> { pose=2; answer="Он нежно целует тебя."; }
                    case "hold_hand" -> { pose=3; answer="Он берёт тебя за руку."; }
                    case "pat" -> { pose=4; answer="Он гладит тебя по голове."; }
                    case "sit" -> { pose=5; answer="Посидим вместе."; }
                    default -> {
                        if(!p.level().isDarkOutside() || p.level().dimension()!=net.minecraft.world.level.Level.OVERWORLD)
                            return "Дождись ночи в обычном мире.";
                        var bed=BlockPos.betweenClosedStream(actor.blockPosition().offset(-3,-1,-3),actor.blockPosition().offset(3,1,3)).filter(pos -> {
                            var block=p.level().getBlockState(pos);
                            return block.getBlock() instanceof net.minecraft.world.level.block.BedBlock
                                && !block.getValue(net.minecraft.world.level.block.BedBlock.OCCUPIED)
                                && block.getValue(net.minecraft.world.level.block.BedBlock.PART)==net.minecraft.world.level.block.state.properties.BedPart.HEAD;
                        }).map(BlockPos::immutable).findFirst();
                        if(bed.isEmpty()) return "Нужна свободная кровать.";
                        actor.startSleeping(bed.get()); sleepUntil=server.getTickCount()+400;
                        answer="Ложись рядом на вторую кровать.";
                    }
                }
            }
        }
        if(pose>0) { hugging=pose==5?60:10; actor.gesture(pose); }
        actor.getNavigation().stop();
        nextHug=server.getTickCount()+160;
        b.reassure(2); b.love=Math.min(100,b.love+2); b.joy=Math.min(100,b.joy+5);
        actor.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP,.4f,1.3f);
        state.story.note(answer);
        memory.setDirty();
        return answer;
    }

    private void panel(ServerPlayer p,int page,String text) {
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p,new com.yanderestalker.network.Reply(page,text));
    }
    private String taskName() {
        return switch(state.task) {
            case "work" -> "работа "+state.jobs.queue;
            case "defend" -> "защита";
            case "home" -> "иду домой";
            case "wait" -> "жду здесь";
            default -> "иду с тобой";
        };
    }
    private void menu(ServerPlayer p,int id) {
        if(!near(p,5) || !p.hasLineOfSight(actor)) { panel(p,-1,"Подойди ближе."); return; }
        state.bond.ignored=0;
        String status=state.name+" • "+switch(state.bond.mood()) {
            case CALM -> "спокоен"; case CARING -> "заботлив"; case JEALOUS -> "ревнует";
            case OFFENDED -> "обижен"; case OBSESSED -> "одержим"; case AGGRESSIVE -> "злится";
        }+"\n"+Journey.STEPS[state.progression];
        switch(id) {
            case 19 -> panel(p,7,status);
            case 21 -> panel(p,8,"Вместе • доверие "+state.bond.trust);
            case 22 -> panel(p,9,state.jobs.pending.isEmpty()?"Сейчас • "+taskName():state.jobs.describe());
            case 23 -> actor.open(p);
            case 24 -> panel(p,10,"Здоровье "+(int)actor.getHealth()+" / "+(int)actor.getMaxHealth()+" • еда "+actor.hunger+
                "\n"+status+"\nЗанятие • "+taskName()+"\nЭффекты • "+actor.getActiveEffects()+"\n"+state.story.status(state.bond)+
                "\nРюкзак • четвёртый ряд — панель, пятый — шлем, корпус, ноги, обувь, вторая рука, запасы.");
            case 25 -> panel(p,7,setHome(p));
            default -> {
                if(id>=30 && id<40) {
                    boolean idle=hugging==0;
                    String result=interact(p,GESTURES[id-30]);
                    panel(p,idle && hugging>0 ? -3 : 8,result);
                }
                if(id>=40 && id<50) panel(p,9,order(p,new String[]{"follow","wait","home","defend","wood","farm","hut","light","confirm","cancel"}[id-40]));
            }
        }
    }

    void touch(ServerPlayer p) {
        if (p.isShiftKeyDown() && p.getMainHandItem().isEmpty() && p.getUUID().equals(state.selection.favorite())) {
            if (near(p,3)) hug(p);
            return;
        }
        if(p.getUUID().equals(state.selection.favorite())) { menu(p,19); return; }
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
        if (victim == actor) {
            if(signal(p,"attack",2,-8)) {
                state.bond.resentment=Math.min(100,state.bond.resentment+18);
                state.story.note("Ссора • "+p.blockPosition().toShortString());
            }
        }
        else if (near(p,20) && victim instanceof Mob mob && mob.getTarget()==actor) signal(p,"protect",30,6);
    }

    void snapshot() {
        if (actor==null || state.selection.favorite()==null) return;
        state.identity=actor.getUUID();
        state.dimension=actor.level().dimension().identifier().toString();
        state.x=actor.blockPosition().getX();
        state.y=actor.blockPosition().getY();
        state.z=actor.blockPosition().getZ();
        if (actor.getHealth()<=0) state.dead=true;
        var out=net.minecraft.world.level.storage.TagValueOutput.createWithContext(
            net.minecraft.util.ProblemReporter.DISCARDING,server.registryAccess());
        actor.saveWithoutId(out);
        memory.actor=out.buildResult();
        memory.setDirty();
    }

    void unloaded(StalkerEntity old) {
        if (old!=actor) return;
        snapshot();
        actor=null;
        hugging=0;
        threat=null;
    }

    private StalkerEntity create(net.minecraft.server.level.ServerLevel level) {
        var next=YandereStalker.STALKER.create(level,EntitySpawnReason.EVENT);
        if(next==null) return null;
        if(memory.actor!=null) next.load(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING,server.registryAccess(),memory.actor.copy()));
        if(!state.dead && next.getHealth()<=0) { next.setHealth(next.getMaxHealth()); next.deathTime=0; }
        if(state.identity!=null) next.setUUID(state.identity);
        return next;
    }

    private boolean restore() {
        if (state.identity==null || memory.actor==null) return false;
        for(var level:server.getAllLevels()) {
            if(!level.dimension().identifier().toString().equals(state.dimension)
                    || !level.isPositionEntityTicking(new BlockPos(state.x,state.y,state.z))) continue;
            var next=create(level);
            if(next!=null && level.addFreshEntity(next)) { actor=next; return true; }
        }
        return false;
    }

    private boolean summon(ServerPlayer p) {
        if(state.dead) return false;
        state.hidden=false;
        if(actor!=null && actor.isAlive() && near(p,4)) return true;
        if(actor!=null) { snapshot(); actor.discard(); actor=null; }
        if(!spawn(p)) return false;
        focus=p;
        watch=new Watch(true);
        remaining=50;
        state.identity=actor.getUUID();
        snapshot();
        return true;
    }

    private void companion(ServerPlayer p) {
        focus=p;
        if(actor==null) return;
        if(state.pixels.isEmpty()) { if(actor.hasCustomName()) actor.setCustomName(null); }
        else if(!actor.hasCustomName() || !actor.getName().getString().equals(state.name)) actor.setCustomName(Component.literal(state.name));
        actor.equip();
        var stats=state.jobs.skills;
        actor.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(5+stats.power);
        actor.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(40+4*stats.vitality);
        if(actor.isRemoved() || !actor.isAlive()) { unloaded(actor); return; }
        if(p==null || !p.isAlive() || p.isSpectator()) {
            actor.getNavigation().stop();
            if(hugging>0) endHug();
            return;
        }
        if(!near(p,48) && (state.task.equals("follow") || state.task.equals("defend"))) {
            if(server.getTickCount()%40==0) summon(p);
            return;
        }
        if(p.level()!=actor.level()) return;
        if(state.story.visits==0) {
            state.story.visits=1;
            state.story.say(p,"Я больше не буду исчезать. Теперь я рядом.");
        }
        if(state.story.seconds>=30 && near(p,12)) state.story.visits=Math.max(2,state.story.visits);
        if(server.getTickCount()%100==0) snapshot();
        if(server.getTickCount()%1200==0) actor.hunger=Math.max(0,actor.hunger-1);
        if(actor.hunger<16 || actor.getHealth()<actor.getMaxHealth()-4) {
            for(int i=0;i<36;i++) {
                var item=actor.bag.getItem(i);
                var food=item.get(net.minecraft.core.component.DataComponents.FOOD);
                if(food!=null && food.nutrition()>0) {
                    actor.hunger=Math.min(20,actor.hunger+food.nutrition());
                    actor.heal(food.nutrition());
                    item.shrink(1);
                    actor.playSound(SoundEvents.PLAYER_BURP,0.3f,1);
                    break;
                }
            }
        }
        if(near(p,10)) actor.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,p.getEyePosition());
        if(hugging>0) {
            if(!near(p,3) || !p.hasLineOfSight(actor) || --hugging==0) endHug();
            else {
                actor.getNavigation().stop();
                if(actor.gesture()==2 && hugging==6) actor.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP,.22f,1.8f);
                p.level().sendParticles(ParticleTypes.HEART,actor.getX(),actor.getY()+2,actor.getZ(),1,.2,.1,.2,0);
            }
            return;
        }
        if(actor.isSleeping()) { if(!p.isSleeping() && server.getTickCount()>sleepUntil) actor.stopSleeping(); else return; }
        survival(p);
        if(state.task.equals("wait")) { actor.getNavigation().stop(); return; }
        if(near(p,16) && protect()) return;
        if(state.task.equals("work")) {
            String result=state.jobs.step(p,actor);
            if(!result.isEmpty()) {
                state.story.note(result); state.story.say(p,result);
                state.task="follow";
            }
            memory.setDirty();
            return;
        }
        if(state.task.equals("home")) {
            if(state.homeDimension.equals(p.level().dimension().identifier().toString())) {
                if(actor.blockPosition().closerThan(new BlockPos(state.hx,state.hy,state.hz),3)) state.task="wait";
                else actor.getNavigation().moveTo(state.hx+.5,state.hy,state.hz+.5,1.05);
            }
            return;
        }
        if(!near(p,3)) actor.getNavigation().moveTo(p,1.1);
        else actor.getNavigation().stop();
    }

    private void feelings(ServerPlayer p,Memory.State state,boolean close) {
        var b=state.bond;
        int now=state.story.seconds;
        b.loneliness=Math.clamp(b.loneliness+(close?-3:1),0,100);
        b.fatigue=Math.clamp(b.fatigue+(p.isSleeping()?-20:state.task.equals("work")?2:-1),0,100);
        b.suspicion=Math.clamp(b.suspicion+(b.jealousy>55?2:-1),0,100);
        b.obsession=Math.clamp(b.obsession+(b.loneliness>60 && b.attachment>65?3:-1),0,100);
        b.fear=Math.max(0,b.fear-1);
        b.joy=Math.max(0,b.joy-1);
        if(now%180!=0) return;
        String line=b.loneliness>50?"Ты далеко. Когда вернёшься?":
            b.fear>30?"Пожалуйста, уйдём отсюда.":b.fatigue>55?"Я устал. Может, домой?":
            b.resentment>45?"Я всё ещё помню наш спор.":b.joy>20?"С тобой мне хорошо.":
            b.suspicion>35?"Ты от меня что-то скрываешь?":
            b.love>60?"Можно я побуду рядом?":"У нас ещё есть цель. "+Journey.STEPS[state.progression]+".";
        boolean available=testing==null && !waiting && !state.hidden && !state.dead && close && hugging==0 && !actor.isSleeping() && !p.isSleeping();
        if(ai.filter(bot -> eligible(p,bot) && bot.canInitiate(now,server.getTickCount()-lastReply,available,b.refusals)).isPresent()) {
            generate(p,"Начни разговор сам. Предложи одно совместное занятие. Не предлагай действий в actions.",line,ai.get(),true);
        } else state.story.say(p,line);
    }
    void death(LivingEntity victim) {
        if(victim instanceof ServerPlayer player && player.getUUID().equals(state.selection.favorite())) {
            state.story.note("Место смерти • "+player.level().dimension().identifier()+" "+player.blockPosition().toShortString());
            state.bond.fear=100;
            memory.setDirty();
        }
    }

    void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        var online = server.getPlayerList().getPlayers().stream()
            .filter(p -> p.isAlive() && !p.isSpectator()).toList();
        if (state.selection.decide()) {
            memory.setDirty();
            var chosen = server.getPlayerList().getPlayer(state.selection.favorite());
            snapshot();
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
            if(hugging>0 || waiting || actor!=null && actor.isSleeping()) state.bond.ignored=0;
            else state.bond.ignored++;
            state.story.second(loved,state.bond,near(loved,6));
            state.ownerName=loved.getScoreboardName();
            if(state.story.seconds%10==0) {
                Journey.update(loved,state);
                feelings(loved,state,near(loved,8));
            }
            if (state.bond.ignored>=180 || state.bond.refusals>1) delay=Math.min(delay,10);
            if (state.horror>0 && state.bond.refusals>=3 && state.story.seconds%35==0) {
                loved.level().playSound(null,loved.blockPosition(),SoundEvents.WARDEN_HEARTBEAT,net.minecraft.sounds.SoundSource.HOSTILE,.6F,.6F);
                loved.level().sendParticles(ParticleTypes.ASH,loved.getX(),loved.getY()+1,loved.getZ(),50,2,1,2,.02);
            }
            if (state.bond.ignored>0 && state.bond.ignored%20==0) {
                boolean company = loved.level().players().stream().anyMatch(other -> other!=loved && !other.isSpectator() && other.distanceTo(loved)<5);
                state.bond.adjust(0,0,company ? 6 : -4,-2);
                if (company && state.bond.jealousy>=45 && state.bond.ignored%60==0)
                    loved.sendSystemMessage(Component.literal("Почему ты всё время рядом с ними?"));
            }
            memory.setDirty();
        }
        if(state.hidden) return;
        if(state.dead) {
            if(Boolean.getBoolean("yandere.autoRevive") && !online.isEmpty() && server.getTickCount()%1200==0)
                debug(online.getFirst(),"revive");
            return;
        }
        if(actor==null && state.identity!=null && state.selection.favorite()!=null) restore();
        if(state.selection.favorite()!=null) {
            var p=online.isEmpty()?null:online.getFirst();
            if(actor==null && p!=null && (state.identity==null || state.task.equals("follow") || state.task.equals("defend"))
                && --delay<=0) { delay=10; summon(p); }
            if(actor!=null && p!=null && near(p,12)) {
                acceptGifts();
                if(p.hasLineOfSight(actor)) signal(p,"time",20,1);
            }
            companion(p);
            return;
        }
        if (actor != null) {
            if (!actor.isAlive() || !online.contains(focus) || actor.level()!=focus.level() || actor.distanceTo(focus)>60) { vanish(); return; }
            acceptGifts();
            for (var p : online) {
                if (near(p,12) && p.hasLineOfSight(actor)) signal(p,"time",20,1);
            }
            if (state.selection.favorite()==null && remaining%16==0 && near(focus,16)
                    && focus.hasLineOfSight(actor) && !focus.isShiftKeyDown())
                focus.sendSystemMessage(Component.literal("Присядь и подойди тихо. Он боится резких движений."),true);
            if (--remaining<=0 && !near(focus,6)) { vanish(); return; }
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
            if (state.selection.favorite()==null && state.selection.score(player.getUUID())>=12 && random.nextBoolean())
                player.sendSystemMessage(Component.literal("Я снова нашёл тебя."),true);
            watch = new Watch(random.nextBoolean() || state.bond.trust>=45);
            remaining = 20 + random.nextInt(38) + Math.min(25,state.selection.score(player.getUUID()));
            actor.playSound(SoundEvents.ENDERMAN_AMBIENT, 0.35F, 0.65F);
            break;
        }
    }

    private void acceptGifts() {
            Gifts.scan(actor,state,(p,points) -> signal(p,"gift",60,points),(p,bread) -> {
                if (state.story.unlocked && (bread && state.story.task==0 || !bread && state.story.task==3))
                    state.story.complete(p,state.bond);
            });
    }
    private void vanish() {
        if(state.selection.favorite()==null) {state.identity=null; memory.actor=null; memory.setDirty();}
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
        var candidate = create(world);
        if (candidate == null) return false;
        boolean chosen=player.getUUID().equals(state.selection.favorite());
        if (wake || !chosen && random.nextInt(4)==0) {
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
            int radius = chosen || state.identity!=null ? 2 + random.nextInt(3) : 6 + random.nextInt(19);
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
