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
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.List;

final class PhoneScreen extends Screen {
    private static final String[] TITLES={"Телефон","Сообщения","Внешность","Отношения","Задания","Подарки","История","Вместе","Близость","Поручения","Состояние"};
    private static final int PINK=0xffff9bb4, WHITE=0xfffdf4f9, MUTED=0xffb9aaca;
    private static final int[] TINT={0xffa3ccff,0xffffcea8,PINK,0xffb8e4d8,0xfff6b6df,0xffc7b3ff};
    private final int page;
    private final String content;
    private EditBox message;
    private int scroll, maxScroll;
    private String warning="";
    private record Row(net.minecraft.util.FormattedCharSequence text,int color) {}
    private final List<Row> lines = new ArrayList<>();

    static void register() {
        var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.yandere_stalker.phone",InputConstants.KEY_J,KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) if (client.player!=null && (client.getSingleplayerServer()!=null || StalkerClient.skin>=0) && client.gui.screen()==null)
                send(0,"");
        });
        ClientPlayNetworking.registerGlobalReceiver(Reply.TYPE,(packet,ctx) -> {
            var gui=ctx.client().gui;
            if(packet.action()==60 || packet.action()==65) {
                if(packet.action()==60 || gui.screen() instanceof CompanionScreen) CompanionScreen.update(ctx.client(),packet.text());
                return;
            }
            if(packet.action()==-3) {
                if(gui.screen() instanceof PhoneScreen phone && phone.page==8) gui.setScreen(null);
                return;
            }
            if (packet.action()==-2) {
                if (gui.screen() instanceof PhoneScreen phone && phone.page==1) {
                    var refreshed=new PhoneScreen(new Reply(1,packet.text()));
                    String draft=phone.message.getValue();
                    gui.setScreen(refreshed);
                    refreshed.message.setValue(draft);
                }
                return;
            }
            if (packet.action()==-1) {
                if (gui.screen() instanceof PhoneScreen phone) phone.warning=packet.text();
                return;
            }
            if (packet.action()<0 || packet.action()>=TITLES.length) return;
            if (gui.screen() instanceof PhoneScreen || (gui.screen()==null && (packet.action()==0 || packet.action()==2 || packet.action()==7)))
                gui.setScreen(new PhoneScreen(packet));
        });
    }

    private static void send(int action,String text) {
        ClientPlayNetworking.send(new Request(action,text));
    }

    PhoneScreen(Reply packet) {
        super(Component.literal(TITLES[packet.action()]));
        page=packet.action();
        content=packet.text();
    }

    private void act(int id) {
        if(id==99) minecraft.gui.setScreen(new Wardrobe(this));
        else if(id==-1) onClose();
        else if(id!=7) send(id,"");
        else if(!message.getValue().isBlank()) send(7,message.getValue());
    }

    private final class Tile extends Button {
        private final int action;
        Tile(String label,int dx,int dy,int w,int h,int id) {
            super(PhoneScreen.this.width/2+dx,PhoneScreen.this.height/2+dy,w,h,
                Component.literal(label),button -> act(id),DEFAULT_NARRATION);
            action=id;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float delta) {
            int x=getX(),y=getY(),w=getWidth(),h=getHeight(),mid=x+w/2;
            boolean selected=page==2 && action>=10 && action<=12 && StalkerClient.skin==action-10;
            boolean hot=isHoveredOrFocused();
            panel(g,x,y,w,h,hot ? WHITE : selected ? PINK : 0xff514460);
            panel(g,x+1,y+1,w-2,h-2,hot ? 0xff4b3959 : selected ? 0xff593347 : 0xff30293f);
            int baseline=y+(h-8)/2;
            if(page==0 && action>0) {
                PhoneIcons.draw(g,action-1,mid-9,y+8,TINT[action-1]);
                baseline=y+31;
            } else if(page==2 && action>=10 && action<=12) {
                doll(g,action-10,mid,y+9);
                baseline=y+h-16;
            }
            g.centeredText(font,getMessage(),mid,baseline,selected || action==7 ? PINK : WHITE);
        }
    }

    private static void panel(GuiGraphicsExtractor g,int x,int y,int w,int h,int color) {
        g.fill(x+3,y,x+w-3,y+h,color);
        g.fill(x+1,y+1,x+3,y+h-1,color);
        g.fill(x+w-3,y+1,x+w-1,y+h-1,color);
        g.fill(x,y+3,x+1,y+h-3,color);
        g.fill(x+w-1,y+3,x+w,y+h-3,color);
    }

    // Standard player UVs, base and outer layers. The hidden form is never a menu option.
    private static void doll(GuiGraphicsExtractor g,int index,int x,int y) {
        var tex=Identifier.fromNamespaceAndPath("yandere_stalker","textures/entity/human"+index+".png");
        for (int layer=0;layer<=1;layer++) {
            part(g,tex,x-12,y,8+32*layer,8,8,8);
            part(g,tex,x-12,y+24,20,20+16*layer,8,12);
            part(g,tex,x-24,y+24,44,20+16*layer,4,12);
            part(g,tex,x+12,y+24,36+16*layer,52,4,12);
            part(g,tex,x-12,y+60,4,20+16*layer,4,12);
            part(g,tex,x,y+60,20-16*layer,52,4,12);
        }
    }

    private static void part(GuiGraphicsExtractor g,Identifier id,int x,int y,int u,int v,int w,int h) {
        g.blit(RenderPipelines.GUI_TEXTURED,id,x,y,u,v,w*3,h*3,w,h,64,64);
    }

    private void tile(String label,int dx,int dy,int w,int h,int action) {
        addRenderableWidget(new Tile(label,dx,dy,w,h,action));
    }
    private int capacity() {
        return page>=7 && page<=9 ? 2 : page==1 ? 9 : page==5 ? 8 : 12;
    }
    @Override protected void init() {
        lines.clear();
        for(String paragraph:content.split("\n",-1)) {
            int color=paragraph.startsWith("Ты ›") ? 0xffaccdff : paragraph.startsWith("Он ›") ? PINK : WHITE;
            if(paragraph.isEmpty()) lines.add(new Row(Component.empty().getVisualOrderText(),color));
            else for(var line:font.split(Component.literal(paragraph),184)) lines.add(new Row(line,color));
        }
        maxScroll=Math.max(0,lines.size()-capacity());
        scroll=Math.min(scroll,maxScroll);
        if(page>=7 && page<=9) {
            String[] options=switch(page) {
                case 7 -> new String[]{"Поговорить","Близость","Поручения","Инвентарь","Состояние","Наш дом","Внешность","История"};
                case 8 -> new String[]{"Обнять","Поцеловать","За руку","Погладить","Комплимент","Подарить","Извиниться","Посидеть","Спать рядом","Закончить"};
                default -> new String[]{"За мной","Жди здесь","Домой","Защищай","Сруби дерево","Урожай","Домик","Факелы","Подтвердить","Отменить"};
            };
            for(int i=0;i<options.length;i++) tile(options[i],-97+99*(i%2),-43+24*(i/2),95,22,20+(page-7)*10+i);
        } else if(page==0) {
            for(int i=0;i<6;i++) tile(TITLES[i+1],-98+100*(i%2),-66+49*(i/2),96,45,i+1);
        } else if(page==2) {
            for(int i=0;i<3;i++) tile(StalkerClient.skin==i?"Выбран":"Облик "+(i+1),-98+i*66,-64,62,118,10+i);
            tile("Свой PNG • примерочная",-97,58,194,20,99);
        } else if(page==1) {
            String draft=message==null?"":message.getValue();
            message=addRenderableWidget(new EditBox(font,width/2-98,height/2+53,128,20,Component.literal("Ответ")));
            message.setMaxLength(100);
            message.setValue(draft);
            message.setHint(Component.literal("Напиши ему…"));
            message.setResponder(text -> warning="");
            tile("Послать",33,53,64,20,7);
            setInitialFocus(message);
        } else if(page==5) tile("Забрать",-97,47,194,22,8);
        tile(page==0 || page==7 || page==2 && content.equals("early") ? "Закрыть" : "Назад",-97,82,194,20,page==0 || page==7 || page==2 && content.equals("early") ? -1 : page>7 ? 19 : 0);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(maxScroll==0) return super.mouseScrolled(x,y,dx,dy);
        scroll=Math.clamp(scroll+2*(int)Math.signum(dy),0,maxScroll);
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if(page==1 && message.isFocused() && (event.key()==InputConstants.KEY_RETURN || event.key()==InputConstants.KEY_NUMPADENTER)) {
            act(7);
            return true;
        }
        if(event.key()==InputConstants.KEY_ESCAPE && page!=0 && page!=7) {
            act(page>7?19:0);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        int x=width/2,y=height/2;
        panel(g,x-109,y-114,218,228,0xffbb829e);
        panel(g,x-107,y-112,214,224,0xff191622);
        panel(g,x-16,y-108,32,4,0xff453749);
        for(int i=0;i<4;i++) g.fill(x-95+3*i,y-99-2*i,x-93+3*i,y-97,PINK);
        g.fill(x+81,y-105,x+94,y-98,WHITE);
        g.fill(x+94,y-103,x+96,y-100,WHITE);
        g.fill(x+82,y-104,x+93,y-99,0xff191622);
        g.fill(x+83,y-103,x+90,y-100,PINK);
        g.centeredText(font,title,x,y-94,WHITE);
        if(page==0) g.centeredText(font,content,x,y-80,PINK);
        else if(page==2) g.centeredText(font,"Встроенные • только для тебя",x,y-77,PINK);
        else {
            int end=lines.size()-scroll, start=Math.max(0,end-capacity());
            for(int i=start;i<end;i++) {
                var row=lines.get(i);
                g.text(font,row.text(),x-94,y-72+(i-start)*12,row.color());
            }
            if(maxScroll>0) {
                int h=capacity()*12-4, thumb=Math.max(9,h*capacity()/lines.size());
                int top=y-72+(h-thumb)*(maxScroll-scroll)/maxScroll;
                g.fill(x+98,y-72,x+100,y-72+h,0xff453749);
                g.fill(x+98,top,x+100,top+thumb,PINK);
            }
            if(!warning.isEmpty()) g.centeredText(font,warning,x,y+39,PINK);
        }
        super.extractRenderState(g,mx,my,delta);
    }
}
