package com.yanderestalker.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.yanderestalker.network.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class PhoneScreen extends Screen {
    private final int page;
    private final String content;
    private EditBox message;

    static void register() {
        var key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.yandere_stalker.phone", InputConstants.KEY_J, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) if (client.player!=null && StalkerClient.skin>=0) send(0,"");
        });
        ClientPlayNetworking.registerGlobalReceiver(Reply.TYPE,(packet,ctx) -> {
            if (ctx.client().gui.screen()==null || ctx.client().gui.screen() instanceof PhoneScreen)
                ctx.client().gui.setScreen(new PhoneScreen(packet));
        });
    }

    private static void send(int action, String text) {
        ClientPlayNetworking.send(new Request(action,text));
    }

    PhoneScreen(Reply packet) {
        super(Component.literal("Телефон"));
        page = packet.action();
        content = packet.text();
    }

    private void button(String label,int dx,int dy,int w,int action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            if (action==-1) onClose();
            else send(action,action==7 ? message.getValue() : "");
        }).bounds(width/2+dx,height/2+dy,w,20).build());
    }

    @Override protected void init() {
        if (page==0) {
            String[] menu={"Сообщения","Внешность","Отношения","Задания","Подарки","История"};
            for(int i=0;i<6;i++) button(menu[i],-109+(i%2)*112,-40+(i/2)*25,106,i+1);
            button("Закрыть",-109,62,218,-1);
        } else {
            if (page==2) {
                for(int i=0;i<3;i++) button(StalkerClient.skin==i?"♥ Облик "+(i+1):"Облик "+(i+1),-110+75*i,19,70,10+i);
            }
            if (page==1) {
                message=addRenderableWidget(new EditBox(font,width/2-108,height/2+26,151,20,Component.literal("Ответ")));
                message.setMaxLength(100);
                button("Послать",48,26,62,7);
                setInitialFocus(message);
            }
            if (page==5) button("Забрать",-109,28,218,8);
            button("Назад",-109,62,218,0);
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        int x=width/2,y=height/2;
        g.fill(x-121,y-97,x+121,y+95,0xffb65978);
        g.fill(x-120,y-96,x+120,y+94,0xff191622);
        g.centeredText(font,new String[]{"♥   Телефон","Сообщения","Внешность","Отношения","Задания","Подарки","История"}[page],x,y-84,0xffffadc3);
        if(page==2) {
            for(int i=0;i<3;i++) {
                var id=Identifier.fromNamespaceAndPath("yandere_stalker","textures/entity/human"+i+".png");
                int left=x-98+75*i;
                g.fill(left-2,y-52,left+50,y,StalkerClient.skin==i?0xffffadc3:0xff403548);
                for(int u:new int[]{8,40})
                    g.blit(RenderPipelines.GUI_TEXTURED,id,left,y-50,u,8,48,48,8,8,64,64);
            }
        } else {
            var lines=font.split(Component.literal(content),214);
            int count=switch(page){case 0->2; case 1,5->8; default->11;};
            int row=y-64;
            for(int i=Math.max(0,lines.size()-count);i<lines.size();i++,row+=11)
                g.text(font,lines.get(i),x-107,row,0xfff8ecf2);
        }
        super.extractRenderState(g,mx,my,delta);
    }
}
