package com.yanderestalker;

import com.yanderestalker.entity.StalkerEntity;
import com.yanderestalker.network.Appearance;
import net.fabricmc.fabric.api.networking.v1.*;
import static net.minecraft.commands.Commands.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;

public class YandereStalker implements ModInitializer {
    public static final String MOD_ID = "yandere_stalker";
    private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(
        Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "stalker"));
    public static final EntityType<StalkerEntity> STALKER = Registry.register(
        BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.of(StalkerEntity::new, MobCategory.CREATURE)
            .sized(0.6F, 1.95F).clientTrackingRange(10).noSave().noSummon().build(KEY));

    @Override public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(Appearance.TYPE,Appearance.CODEC);
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) ->
            directors.get(server).sync(listener.player));
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
            dispatcher.register(literal("ys").then(literal("skin").then(argument("number",
                com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,3)).executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    return directors.get(player.level().getServer()).skin(player, ctx.getArgument("number", Integer.class)-1);
                })))));
        FabricDefaultAttributeRegistry.register(STALKER, Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.29)
            .add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.FOLLOW_RANGE, 48));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Director director = new Director(server);
            directors.put(server, director);
        });
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.CHAT_MESSAGE.register((message, player, params) ->
            directors.get(player.level().getServer()).chat(player, message.signedContent()));
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && entity instanceof StalkerEntity) {
                if (player instanceof net.minecraft.server.level.ServerPlayer sp)
                    directors.get(sp.level().getServer()).touch(sp);
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, base, damage, blocked) -> {
            if (!blocked && damage > 0 && source.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp)
                directors.get(sp.level().getServer()).damage(sp,victim);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> directors.get(server).tick(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(directors::remove);
    }

    private static final java.util.Map<net.minecraft.server.MinecraftServer, Director> directors =
        new java.util.concurrent.ConcurrentHashMap<>();
}
