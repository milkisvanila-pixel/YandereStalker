package com.yanderestalker.client;

import com.yanderestalker.entity.StalkerEntity;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import static com.yanderestalker.entity.GestureMotion.*;

final class KissHud {
    private static final String[] PIXELS={"0110110","1111111","1111111","0111110","0011100","0001000"};
    static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("yandere_stalker","kiss"),(g,delta)->{
            var client=Minecraft.getInstance();
            var player=client.player;
            if(player==null || StalkerClient.skin<0 || client.gui.screen()!=null || !client.options.getCameraType().isFirstPerson()
                    || client.getCameraEntity()!=player) return;
            for(var actor:player.level().getEntitiesOfClass(StalkerEntity.class,player.getBoundingBox().inflate(3),
                    a->a.gesture()==2 && a.isAlive())) {
                float t=actor.gestureTicks(delta.getGameTimeDeltaPartialTick(false));
                if(t<18 || t>76 || player.getLookAngle().dot(actor.getEyePosition().subtract(player.getEyePosition()).normalize())<.78) continue;
                int w=g.guiWidth(),h=g.guiHeight();
                float beat=contact(t);
                for(int i=0;i<10;i++) {
                    int edge=(int)(h*.009f*i);
                    int next=(int)(h*.009f*(i+1));
                    int color=((int)(beat*(10-i)*12)<<24)|0x53122e;
                    g.fill(0,edge,w,next,color);
                    g.fill(0,h-next,w,h-edge,color);
                }
                for(int i=0;i<6;i++) {
                    float progress=(t-18-i*5)/32;
                    if(progress<=0 || progress>=1) continue;
                    int alpha=(int)(245*Math.sin(Math.PI*progress));
                    int unit=i%3==0?2:1;
                    int x=(int)(w*((i%2==0?.14:.86)+.045*Math.sin(progress*5+i)));
                    int y=(int)(h*(.78-progress*.58));
                    for(int row=0;row<6;row++) for(int col=0;col<7;col++) {
                        if(PIXELS[row].charAt(col)=='0') continue;
                        int color=(alpha<<24)|(row==1 && col==1?0xffeff2:row>=3?0xe8436c:0xff92ae);
                        g.fill(x+unit*col,y+unit*row,x+unit*(col+1),y+unit*(row+1),color);
                    }
                }
            }
        });
    }
}
