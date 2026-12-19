package com.yanderestalker.client;

import com.yanderestalker.YandereStalker;
import com.yanderestalker.entity.StalkerEntity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

public final class StalkerClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        EntityRendererRegistry.register(YandereStalker.STALKER, Renderer::new);
    }

    static final class Renderer extends HumanoidMobRenderer<StalkerEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.45F);
        }
        @Override public HumanoidRenderState createRenderState() { return new HumanoidRenderState(); }
        @Override public Identifier getTextureLocation(HumanoidRenderState state) {
            return Identifier.fromNamespaceAndPath(YandereStalker.MOD_ID, "textures/entity/shadow.png");
        }
    }
}
