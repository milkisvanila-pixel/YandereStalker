package com.yanderestalker;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import static net.minecraft.commands.Commands.*;

final class Controls {
    static void register(CommandDispatcher<CommandSourceStack> dispatcher,Function<MinecraftServer,Director> find) {
        var root=literal("yandere").requires(hasPermission(LEVEL_ADMINS));
        for(String path : new String[]{
            "spawn","summon","despawn","locate","heal","revive","inventory","reset","reset confirm",
            "stage next","stage previous","stage set #6","skip intro","skip cooldowns","relationship max",
            "horror enable","horror disable","event list","event stop","progression list","progression set #17","progression next",
            "home","task follow","task wait","task home","task defend","task cancel"
        }) add(root,path,find);
        for(String key:"love attachment trust jealousy resentment fear joy loneliness suspicion obsession fatigue aggression".split(" "))
            add(root,"emotion set "+key+" #100",find);
        for(String key:"hug kiss hold_hand pat compliment gift sorry sit sleep end".split(" ")) add(root,"interaction "+key,find);
        for(String key:"heartbeat whisper knock".split(" ")) add(root,"event trigger "+key,find);
        for(String name:"stone oak_log coal_ore iron_ore gold_ore diamond_ore".split(" ")) add(root,"task mine "+name+" #6",find);
        for(String name:"oak_planks stick torch bread".split(" ")) add(root,"task craft "+name+" #6",find);
        for(String name:"house bridge light riverside".split(" ")) add(root,"task build "+name,find);
        for(String name:"zombie skeleton spider creeper enderman ender_dragon".split(" ")) add(root,"task attack "+name,find);
        for(String name:"confirm farm plant cook smelt".split(" ")) add(root,"task "+name,find);
        for(String name:"enable disable test status usage debug".split(" ")) add(root,"ai "+name,find);
        root.then(literal("ai").then(literal("ask").then(argument("message",StringArgumentType.greedyString()).executes(ctx -> {
            var src=ctx.getSource();
            var text=find.apply(src.getServer()).debug(src.getPlayerOrException(),"ai ask "+StringArgumentType.getString(ctx,"message"));
            src.sendSuccess(()->Component.literal(text),false);
            return 1;
        }))));
        dispatcher.register(root);
    }

    private static void add(LiteralArgumentBuilder<CommandSourceStack> root,String path,Function<MinecraftServer,Director> find) {
        String[] parts=path.split(" ");
        com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack,?> node=null;
        for(int i=parts.length-1;i>=0;i--) {
            String token=parts[i];
            com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack,?> parent=
                token.startsWith("#") ? argument("value",IntegerArgumentType.integer(0,Integer.parseInt(token.substring(1)))) : literal(token);
            if(node!=null) parent.then(node);
            else parent.executes(ctx -> {
                var source=ctx.getSource();
                var p=source.getPlayerOrException();
                String action=path.contains("#") ? path.substring(0,path.indexOf('#'))+IntegerArgumentType.getInteger(ctx,"value") : path;
                var text=find.apply(source.getServer()).debug(p,action);
                source.sendSuccess(()->Component.literal(text),false);
                return 1;
            });
            node=parent;
        }
        root.then(node);
    }
}
