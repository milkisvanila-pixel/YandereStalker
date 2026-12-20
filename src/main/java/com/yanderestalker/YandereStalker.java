package com.yanderestalker;

import com.yanderestalker.entity.StalkerEntity;
import com.yanderestalker.network.Appearance;
import com.yanderestalker.network.Look;
import com.yanderestalker.network.Request;
import com.yanderestalker.network.Reply;
import com.yanderestalker.network.CompanionView;
import net.fabricmc.fabric.api.networking.v1.*;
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

    public static void configure(net.minecraft.server.MinecraftServer server,com.yanderestalker.chat.ChatSettings settings,
                                 String key,int action,java.util.function.Consumer<String> reply) {
        server.execute(()->{
            var director=directors.get(server);
            if(director!=null) director.configure(settings,key,action,reply);
            else reply.accept("Мир закрыт");
        });
    }

    @Override public void onInitialize() {
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> Controls.register(dispatcher,directors::get));
        PayloadTypeRegistry.clientboundPlay().register(Look.TYPE,Look.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Look.TYPE,Look.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Look.TYPE,(look,ctx) -> directors.get(ctx.server()).look(ctx.player(),look));
        PayloadTypeRegistry.clientboundPlay().register(Appearance.TYPE,Appearance.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Request.TYPE,Request.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Reply.TYPE,Reply.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CompanionView.TYPE,CompanionView.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.TYPE,(request,ctx) ->
            directors.get(ctx.server()).phone(ctx.player(),request));
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) ->
            directors.get(server).sync(listener.player));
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
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && player instanceof net.minecraft.server.level.ServerPlayer sp)
                directors.get(sp.level().getServer()).building(sp);
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim,source,amount) ->
            !(source.getEntity() instanceof StalkerEntity && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile)
                || victim instanceof net.minecraft.world.entity.monster.Enemy);
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((victim,source) -> {
            if(victim instanceof net.minecraft.server.level.ServerPlayer player) directors.get(player.level().getServer()).death(player);
        });
        ServerLifecycleEvents.BEFORE_SAVE.register((server,flush,force) -> {
            var director=directors.get(server);
            if(director!=null) director.snapshot();
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level) -> {
            var director=directors.get(level.getServer());
            if(director!=null && entity instanceof StalkerEntity actor) director.unloaded(actor);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> directors.get(server).tick(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(directors::remove);
    }

    private static final java.util.Map<net.minecraft.server.MinecraftServer, Director> directors =
        new java.util.concurrent.ConcurrentHashMap<>();
}
