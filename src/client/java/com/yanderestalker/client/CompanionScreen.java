package com.yanderestalker.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.yanderestalker.network.Request;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class CompanionScreen extends Screen {
    private static final String[] NAMES={"Урон в ближнем бою","Макс. здоровье","Скорость добычи"};
    private final Button[] buttons=new Button[4];
    private String[] rows;
    private int ticks;
    private static void send(int action) { ClientPlayNetworking.send(new Request(action,"")); }
    static void register() {
        var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.yandere_stalker.skills",InputConstants.KEY_U,KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            while(key.consumeClick()) if(client.player!=null && client.gui.screen()==null) send(60);
        });
    }
    static void update(net.minecraft.client.Minecraft client,String text) {
        var lines=text.split("\n");
        if(lines.length!=10) return;
        if(client.gui.screen() instanceof CompanionScreen screen) {
            screen.rows=lines;
            screen.refresh();
        } else if(client.gui.screen()==null) client.gui.setScreen(new CompanionScreen(lines));
    }
    private CompanionScreen(String[] lines) {
        super(Component.literal("Спутник"));
        rows=lines;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() { if(++ticks%20==0) send(65); }
    @Override protected void init() {
        for(int i=0;i<4;i++) {
            int id=61+i;
            buttons[i]=addRenderableWidget(Button.builder(Component.empty(),b->send(id))
                .bounds(width/2+(i==3?-136:72),height/2+1+i*25,i==3?194:64,20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Закрыть"),b->onClose())
            .bounds(width/2+63,height/2+76,73,20).build());
        refresh();
    }
    private void refresh() {
        for(int i=0;i<3;i++) {
            int level=Integer.parseInt(rows[6+i]);
            buttons[i].active=level<5 && Integer.parseInt(rows[5])>0;
            buttons[i].setMessage(Component.literal(level==5?"Макс.":i==0?"+1 урон":i==1?"+4 HP":"+25%"));
        }
        buttons[3].setMessage(Component.literal("Расчистка пути • "+(Boolean.parseBoolean(rows[9])?"вкл.":"выкл.")));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        int x=width/2,y=height/2;
        g.fill(x-147,y-110,x+147,y+106,0xffbb829e);
        g.fill(x-146,y-109,x+146,y+105,0xff191622);
        g.text(font,"СПУТНИК",x-135,y-100,0xffffa7be);
        g.text(font,"Опыт "+rows[4]+"    Очки "+rows[5],x-24,y-100,0xffaaf2d5);
        for(int i=0;i<4;i++) g.text(font,font.plainSubstrByWidth(rows[i],270),x-135,y-83+i*14,i==1?0xffffc5d2:0xfff3eaf3);
        g.fill(x-135,y-23,x+135,y-22,0xff523548);
        g.text(font,"НАВЫКИ    •    1 очко за 10 опыта",x-135,y-16,0xffffa7be);
        for(int i=0;i<3;i++) {
            int level=Integer.parseInt(rows[6+i]),dy=y+7+i*25;
            g.text(font,NAMES[i],x-135,dy,0xfff3eaf3);
            for(int j=0;j<5;j++) g.fill(x-9+j*14,dy,x+2+j*14,dy+7,j<level?0xffaaf2d5:0xff574357);
        }
        super.extractRenderState(g,mx,my,delta);
    }
}
