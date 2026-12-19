package com.yanderestalker.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.yanderestalker.YandereStalker;
import com.yanderestalker.entity.StalkerEntity;
import com.yanderestalker.network.Appearance;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

public final class StalkerClient implements ClientModInitializer {
    static int skin = -1;
    @Override public void onInitializeClient() {
        PhoneScreen.register();
        ChatScreen.register();
        Wardrobe.register();
        ClientPlayNetworking.registerGlobalReceiver(Appearance.TYPE, (packet, context) -> skin = packet.skin());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> skin = -1);
        EntityRenderers.register(YandereStalker.STALKER, Renderer::new);
    }

    static final class State extends HumanoidRenderState {
        int appearance;
        int gesture;
    }

    static final class Human extends HumanoidModel<State> {
        Human(ModelPart root) { super(root); }
        @Override public void setupAnim(State state) {
            super.setupAnim(state);
            if(state.gesture==2) { head.zRot=.28f; body.xRot=.18f; leftArm.xRot=-1.1f; }
            if(state.gesture==3) { rightArm.xRot=-.85f; rightArm.yRot=-.28f; }
            if(state.gesture==4) rightArm.xRot=-1.95f+.12f*(float)Math.sin(state.ageInTicks*.45);
            if(state.gesture==5) {
                leftLeg.xRot=rightLeg.xRot=-1.48f;
                for(var part:new ModelPart[]{head,body,leftArm,rightArm,leftLeg,rightLeg}) part.y+=10;
            }
            if (state.gesture==1) {
                leftArm.xRot = rightArm.xRot = -1.44F;
                leftArm.yRot = .31F;
                rightArm.yRot = -.31F;
                head.zRot = .15F;
            }
        }
    }

    static final class Shadow extends HumanoidModel<State> {
        Shadow(ModelPart root) { super(root); }
        @Override public void setupAnim(State state) {
            super.setupAnim(state);
            head.zRot = 0.32F;
            head.yScale = 1.23F;
            leftArm.yScale = rightArm.yScale = 1.62F;
            rightArm.zRot -= .19F;
            leftArm.zRot += .19F;
            body.xScale = .78F;
        }
    }

    static final class Renderer extends HumanoidMobRenderer<StalkerEntity, State, HumanoidModel<State>> {
        private final HumanoidModel<State> human,slim;
        private final Shadow shadow;
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Human(context.bakeLayer(ModelLayers.PLAYER)), 0.45F);
            human = model;
            slim = new Human(context.bakeLayer(ModelLayers.PLAYER_SLIM));
            shadow = new Shadow(context.bakeLayer(ModelLayers.PLAYER));
        }
        @Override public State createRenderState() { return new State(); }
        @Override public void extractRenderState(StalkerEntity entity, State state, float delta) {
            super.extractRenderState(entity,state,delta);
            state.appearance = Wardrobe.active!=null?3:skin;
            state.gesture = entity.gesture();
        }
        @Override public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
            model = state.appearance < 0 ? shadow : state.appearance==3 && Wardrobe.active!=null && Wardrobe.active.slim()?slim:human;
            super.submit(state, pose, nodes, camera);
        }
        @Override public Identifier getTextureLocation(State state) {
            if(state.appearance==3) return Wardrobe.ACTIVE;
            String name = state.appearance < 0 ? "shadow" : "human"+state.appearance;
            return Identifier.fromNamespaceAndPath(YandereStalker.MOD_ID, "textures/entity/"+name+".png");
        }
    }
}
