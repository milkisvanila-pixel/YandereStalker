package com.yanderestalker.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.yanderestalker.YandereStalker;
import com.yanderestalker.entity.StalkerEntity;
import static com.yanderestalker.entity.GestureMotion.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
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
        CompanionScreen.register();
        KissHud.register();
        ChatScreen.register();
        Wardrobe.register();
        ClientPlayNetworking.registerGlobalReceiver(Appearance.TYPE, (packet, context) -> skin = packet.skin());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> skin = -1);
        EntityRenderers.register(YandereStalker.STALKER, Renderer::new);
    }

    static final class State extends HumanoidRenderState {
        int appearance;
        int gesture;
        float elapsed,reach;
    }

    static final class Human extends HumanoidModel<State> {
        Human(ModelPart root) { super(root); }
        @Override public void setupAnim(State state) {
            super.setupAnim(state);
            float amount=state.reach;
            float kiss=contact(state.elapsed)*amount;
            if(state.gesture==2) {
                head.zRot+=.29f*kiss;
                head.xRot-=.09f*kiss;
                head.z-=1.1f*kiss;
                body.xRot+=.09f*kiss;
                leftArm.xRot-=1.69f*amount;
                rightArm.xRot-=1.42f*amount;
                leftArm.yRot+=.18f*amount;
                rightArm.yRot-=.18f*amount;
            }
            if(state.gesture==3) {
                rightArm.xRot-=1.06f*amount;
                rightArm.yRot-=.31f*amount;
                head.zRot-=.10f*amount;
            }
            if(state.gesture==4) rightArm.xRot-=amount*(1.95f+.16f*(float)Math.sin(state.elapsed*.32f));
            if(state.gesture==5) {
                leftLeg.xRot=rightLeg.xRot=-1.48f;
                for(var part:new ModelPart[]{head,body,leftArm,rightArm,leftLeg,rightLeg}) part.y+=10;
            }
            if (state.gesture==1) {
                leftArm.xRot = rightArm.xRot = -1.44F*amount;
                leftArm.yRot = .31F*amount;
                rightArm.yRot = -.31F*amount;
                head.zRot = .15F*amount;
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
            state.elapsed=entity.gestureTicks(delta);
            state.reach=envelope(state.elapsed);
            if(state.gesture>=1 && state.gesture<=4) {
                state.nameTag=null;
                state.rightHandItemState.clear();
                state.leftHandItemState.clear();
                state.rightArmPose=state.leftArmPose=HumanoidModel.ArmPose.EMPTY;
            }
        }
        @Override public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
            model = state.appearance < 0 ? shadow : state.appearance==3 && Wardrobe.active!=null && Wardrobe.active.slim()?slim:human;
            pose.pushPose();
            // Move only the rendered model. Keep the real camera, collision box and server position unchanged.
            if(camera.isFirstPerson && skin>=0 && state.gesture>=1 && state.gesture<=4 && state.reach>0) {
                var eyes=new Vec3(state.x,state.y+1.73,state.z);
                var axis=Vec3.directionFromRotation(camera.xRot,camera.yRot);
                var ray=eyes.subtract(camera.pos);
                float blend=state.reach*smooth((float)(ray.normalize().dot(axis)-.55)/.35f);
                if(ray.length()<3.5 && blend>0) {
                    var shift=camera.pos.add(axis.scale(distance(state.gesture,state.elapsed))).subtract(eyes).scale(blend);
                    pose.translate(shift.x,shift.y,shift.z);
                    state.bodyRot=Mth.rotLerp(blend,state.bodyRot,camera.yRot+180);
                    state.yRot*=1-blend;
                    state.xRot=Mth.lerp(blend,state.xRot,-camera.xRot);
                }
            }
            super.submit(state, pose, nodes, camera);
            pose.popPose();
        }
        @Override public Identifier getTextureLocation(State state) {
            if(state.appearance==3) return Wardrobe.ACTIVE;
            String name = state.appearance < 0 ? "shadow" : "human"+state.appearance;
            return Identifier.fromNamespaceAndPath(YandereStalker.MOD_ID, "textures/entity/"+name+".png");
        }
    }
}
