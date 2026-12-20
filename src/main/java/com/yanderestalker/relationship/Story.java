package com.yanderestalker.relationship;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import com.yanderestalker.chat.Keywords;

public final class Story {
    public int visits, seconds, task, stayed;
    public boolean unlocked;
    public final List<String> history = new ArrayList<>();
    public final List<String> messages = new ArrayList<>();

    private static void append(List<String> log,String text) {
        if (log.size()>=14) log.removeFirst();
        log.add(text);
    }
    public void note(String event) { append(history,event); }
    public void bell(ServerPlayer p) {
        p.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_BELL,SoundSource.PLAYERS,
            p.getX(),p.getY(),p.getZ(),.5F,.75F,p.getRandom().nextLong()));
    }
    public void rememberAnswer(String text) { append(messages,"Он › "+text); }
    public void say(ServerPlayer p,String text) {
        rememberAnswer(text);
        p.sendSystemMessage(Component.literal("♥ "+text));
        bell(p);
    }

    public void second(ServerPlayer p, Bond bond, boolean close) {
        seconds++;
        if (seconds==10) say(p,"Посмотри в окно. Я здесь.");
        if (!unlocked && visits>=2 && seconds>=45) {
            unlocked=true;
            note("Получен телефон.");
            say(p,"Это наш телефон. Напиши мне. [U]");
        }
        if (unlocked && seconds%127==0) {
            bell(p);
            p.sendSystemMessage(Component.literal("Телефон завибрировал…"),true);
        }
        if (bond.ignored==90) say(p,"Ты ещё здесь?");
        if (bond.ignored==180) say(p,"Я подойду поближе.");
        if (task==1) {
            stayed = close ? stayed+1 : 0;
            if (stayed>=12) complete(p,bond);
        } else if (task==2 && close && p.level().isDarkOutside()) complete(p,bond);
    }

    public String quest() {
        return switch(task) {
            case 0 -> "Подари мне хлеб. Брось его рядом со мной.";
            case 1 -> "Останься в шести блоках от меня на 12 секунд.";
            case 2 -> "Встреть меня ночью. Не зажигай свет.";
            case 3 -> "Принеси железный слиток. Не спрашивай зачем.";
            default -> "Пока всё. Я буду рядом.";
        };
    }
    public void complete(ServerPlayer p,Bond bond) {
        note("Выполнено • "+quest());
        task++;
        bond.reassure(4);
        say(p,"Спасибо. Я это запомню.");
    }

    public String reply(Bond bond,String text) {
        append(messages,"Ты › "+text);
        if (Keywords.rejects(text)) {
            bond.resentment=Math.min(100,bond.resentment+10);
            bond.refusals=Math.min(3,bond.refusals+1);
            bond.adjust(3,-8,10,12);
            note("Отказ • "+bond.refusals);
            return switch(bond.refusals) {
                case 1 -> "Хорошо. Давай поговорим чуть позже.";
                case 2 -> "Зачем ты закрываешь дверь? Я всё равно жду.";
                default -> "Теперь не оборачивайся.";
            };
        } else if (Keywords.kind(text,true)) {
            bond.refusals=Math.max(0,bond.refusals-1);
            bond.reassure(3);
            return Keywords.asksWhere(text)?"Совсем близко.":"Мне нравится, когда ты так говоришь.";
        } else {
            bond.ignored=0;
            return "Я слушаю.";
        }
    }

    public String status(Bond b) {
        return switch(b.mood()) {
            case CALM -> "Он спокоен.";
            case CARING -> "Он заботится о тебе.";
            case JEALOUS -> "Он ревнует.";
            case OFFENDED -> "Он обижен.";
            case OBSESSED -> "Он одержим.";
            case AGGRESSIVE -> "Он в ярости.";
        } + "\nЛюбовь "+b.love+" • доверие "+b.trust+"\nПривязанность "+b.attachment+" • ревность "+b.jealousy+
            "\nОбида "+b.resentment+" • страх "+b.fear+"\nРадость "+b.joy+" • одиночество "+b.loneliness+
            "\nПодозрительность "+b.suspicion+"\nОдержимость "+b.obsession+" • усталость "+b.fatigue + (b.canHug() ? "\n\nМожно обнять его. Подойди и нажми Shift + ПКМ пустой рукой." : "\n\nПока он держит дистанцию.");
    }
}
