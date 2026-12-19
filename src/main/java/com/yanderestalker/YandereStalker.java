package com.yanderestalker;

import com.yanderestalker.entity.StalkerEntity;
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
        FabricDefaultAttributeRegistry.register(STALKER, Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.29)
            .add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.FOLLOW_RANGE, 48));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Director director = new Director();
            directors.put(server, director);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> directors.get(server).tick(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(directors::remove);
    }

    private static final java.util.Map<net.minecraft.server.MinecraftServer, Director> directors =
        new java.util.concurrent.ConcurrentHashMap<>();
}
