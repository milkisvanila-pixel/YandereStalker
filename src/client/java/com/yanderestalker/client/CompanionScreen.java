package com.yanderestalker.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.yanderestalker.entity.StalkerEntity;
import com.yanderestalker.YandereStalker;
import com.yanderestalker.network.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;

final class CompanionScreen extends Screen {
    private static final Identifier FOREST=Identifier.fromNamespaceAndPath("yandere_stalker","textures/gui/forest.png");
    private static final int PINK=0xffff9bb4, WHITE=0xfffff0ef, TEXT=0xffd5bdd7, MINT=0xff98e8d0,
        FRAME=0xff66435c, TILE=0xff251d32, INK=0xff130f1d;
    private static final String[] LABELS={"Шлем","Нагрудник","Поножи","Ботинки","Кирка","Топор","Лопата","Мотыга","Меч","Лук","Стрелы","Щит"};
    private static final String[] SHAPES={
        "3c7ec38181c30000","66db81814242427e","7e42425a5a5a5a66","66666666c381e700",
        "3c42a50911214080","1c3e3e1c10204080","071f1f1e14204080","1e21410911214080",
        "0103070e5c386c80","1c2221414121221c","070305081020e0c0","7eff818181422418"
    };
    private static final String[] METERS={"Здоровье","Сытость","Силы"};
    private static final int[] COLORS={0xfffc537e,0xffffae56,0xff69c9fc};
    private static final String[] GLYPHS={"6cfefefe7c381000","3864743810080606","0c18307e0c183000"};
    private CompanionView data;
    private StalkerEntity preview;
    private int ticks,left,top,w,side,mouseX,mouseY;
    private boolean skills,directory;
    private static final String[] PAGES={"Чат","Внешность","Близость","Поручения","Отношения","История","Задания","Подарки","Задать дом","Состояние","Связь с ИИ","Свой PNG"};
    private static final int[] ACTIONS={1,2,21,22,3,6,4,5,25,24,-1,-2};
    private final Button[] pages=new Button[PAGES.length];
    private Button style,start;
    private static CompanionScreen bagParent;
    private static int bagWait;
    void resume() { minecraft.gui.setScreen(this); send(65); }
    private int until;
    private String notice="";
    void warning(String text) { notice=text; until=ticks+70; }
    private void navigate(int action) {
        if(action==-2) minecraft.gui.setScreen(new Wardrobe(this));
        else if(action==-1) ChatScreen.open(this);
        else send(action);
    }
    private final Button[] upgrades=new Button[3];
    private Button pack,tasks,tab,clear;
    private static void send(int action) { ClientPlayNetworking.send(new Request(action,"")); }

    static void register() {
        var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.yandere_stalker.skills",InputConstants.KEY_U,KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            if(bagParent!=null) {
                var current=client.gui.screen();
                if(client.player==null || !client.player.isAlive()) bagParent=null;
                else if(current instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen && current.getTitle().getString().startsWith("♥ ")) bagWait=-1;
                else if(bagWait==-1) {
                    var hub=bagParent;
                    bagParent=null;
                    if(current==null) hub.resume();
                } else if(current!=bagParent || --bagWait==0) bagParent=null;
            }
            while(key.consumeClick()) if(client.player!=null && client.gui.screen()==null) send(60);
        });
        ClientPlayNetworking.registerGlobalReceiver(CompanionView.TYPE,(v,ctx)->{
            var gui=ctx.client().gui;
            if(gui.screen() instanceof CompanionScreen screen) {
                screen.data=v;
                screen.refresh();
            } else if(v.open() && gui.screen()==null) gui.setScreen(new CompanionScreen(v));
        });
    }
    private CompanionScreen(CompanionView v) {
        super(Component.literal("Спутник"));
        data=v;
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() { if(++ticks%20==0) send(65); }

    private Button button(String text,int x,int y,int width,Runnable action) {
        return addRenderableWidget(new Button(left+x,top+y,width,19,Component.literal(text),b->action.run(),label->label.get()) {
            @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float delta) {
                boolean hot=active && isHoveredOrFocused();
                int color=!active?0xff93849e:hot?WHITE:this==tasks?PINK:TEXT;
                box(g,getX(),getY(),getWidth(),19,hot?PINK:this==tasks?0xffad607e:FRAME,hot?0xff6a3855:this==tasks?0xff43263d:TILE);
                g.centeredText(font,getMessage(),getX()+getWidth()/2,getY()+5,color);
            }
        });
    }
    @Override protected void init() {
        w=Math.min(384,width-6);
        left=(width-w)/2; top=(height-220)/2;
        side=(w-24)/2;
        int x=16+side;
        tasks=button("Разделы",9,192,(side-3)/2,()->{directory=!directory;skills=false;refresh();});
        pack=button("Рюкзак",9+(side+3)/2,192,side-(side+3)/2,()->{bagParent=this;bagWait=60;send(23);});
        tab=button("",x,192,w-x-70,()->{skills=!skills;directory=false;refresh();});
        int col=(w-x-12)/2;
        for(int i=0;i<pages.length;i++) {
            int id=ACTIONS[i];
            pages[i]=button(PAGES[i],x+(col+3)*(i%2),36+25*(i/2),col,()->navigate(id));
        }
        style=button("Внешность",x+7,80,w-x-23,()->send(2));
        start=button("Связь с ИИ",x+7,105,w-x-23,()->ChatScreen.open(this));
        button("Закрыть",w-67,192,58,this::onClose);
        for(int i=0;i<3;i++) {
            int id=61+i;
            upgrades[i]=button("",w-61,65+27*i,46,()->send(id));
        }
        clear=button("",x+6,161,w-x-21,()->send(64));
        refresh();
    }
    private int level(int i) { return switch(i) {case 0->data.power();case 1->data.vitality();default->data.mining();}; }
    private void refresh() {
        boolean intro=data.entity()==-2;
        if(intro) skills=directory=false;
        style.visible=start.visible=intro;
        tasks.visible=pack.visible=tab.visible=!intro;
        tasks.setMessage(Component.literal(directory?"Обзор":"Разделы"));
        pack.active=data.nearby();
        for(int i=0;i<pages.length;i++) {
            int action=ACTIONS[i];
            var page=pages[i];
            page.visible=directory;
            page.active=switch(action) {
                case -2,2 -> true;
                case -1 -> minecraft.getSingleplayerServer()!=null;
                default -> action>=21?data.nearby():data.phone();
            };
        }
        tab.setMessage(Component.literal(skills?"Обзор":"Навыки • "+data.points()));
        clear.visible=skills;
        clear.setMessage(Component.literal("Расчистка • "+(data.clearing()?"вкл.":"выкл.")));
        for(int i=0;i<3;i++) {
            upgrades[i].visible=skills;
            upgrades[i].active=data.points()>0 && level(i)<5;
            upgrades[i].setMessage(Component.literal(level(i)==5?"Макс.":i==0?"+1":i==1?"+4 HP":"+25%"));
        }
    }

    private static void box(GuiGraphicsExtractor g,int x,int y,int w,int h,int edge,int bg) {
        g.fill(x+1,y,x+w-1,y+h,edge);
        g.fill(x,y+1,x+w,y+h-1,edge);
        g.fill(x+1,y+1,x+w-1,y+h-1,bg);
    }
    private static void pixels(GuiGraphicsExtractor g,String shape,int x,int y,int color) {
        for(int i=0;i<16;i++) {
            int bits=Character.digit(shape.charAt(i),16);
            for(int j=0;j<4;j++) if((bits&(8>>j))!=0) {
                int px=x+(i%2)*4+j,py=y+i/2;
                g.fill(px,py,px+1,py+1,color);
            }
        }
    }
    private boolean hover(int x,int y,int w,int h) {
        return mouseX>=x && mouseX<x+w && mouseY>=y && mouseY<y+h;
    }
    private void tip(GuiGraphicsExtractor g,String message) {
        g.setTooltipForNextFrame(Component.literal(message),mouseX,mouseY);
    }
    private void line(GuiGraphicsExtractor g,String text,int x,int y,int width,int color) {
        String shown=font.width(text)>width?font.plainSubstrByWidth(text,width-7)+"…":text;
        g.text(font,shown,x,y,color);
        if(hover(x,y,width,10) && !shown.equals(text)) tip(g,text);
    }
    private void slot(GuiGraphicsExtractor g,int x,int y,int width,int h,int i) {
        var stack=data.gear().get(i);
        boolean selected=data.selected()>=0 && i==4+data.selected(), hot=hover(x,y,width,h);
        box(g,x,y,width,h,hot?WHITE:selected?PINK:FRAME,selected?0xff573049:TILE);
        int sx=x+(width-16)/2,sy=y+(h-16)/2;
        if(stack.isEmpty()) pixels(g,SHAPES[i],sx+4,sy+4,0xff99839f);
        else {
            g.item(stack,sx,sy);
            g.itemDecorations(font,stack,sx,sy);
        }
        if(hot) {
            String name=stack.isEmpty()?(data.entity()<0?"Нет связи":"Пусто"):stack.getHoverName().getString();
            if(stack.isDamageableItem()) name+=" • "+(stack.getMaxDamage()-stack.getDamageValue())+"/"+stack.getMaxDamage();
            tip(g,LABELS[i]+" • "+name+(selected?" • в руке":""));
        }
    }
    private void portrait(GuiGraphicsExtractor g,int x,int y) {
        for(int i=0;i<4;i++) slot(g,x,y+32*i,27,29,i);
        for(int i=0;i<8;i++) {
            int a=side*i/8,b=side*(i+1)/8;
            slot(g,x+a,y+129,b-a-(i==7?0:1),23,i+4);
        }
        int px=x+30,pw=side-30;
        box(g,px,y,pw,125,FRAME,INK);
        g.blit(RenderPipelines.GUI_TEXTURED,FOREST,px+1,y+1,0,0,pw-2,123,512,512,512,512);
        for(int i=0;i<14;i++) {
            int fx=px+4+(i*47)%(pw-8),fy=y+116-(ticks/3+i*37)%109;
            g.fill(fx,fy,fx+1,fy+1,i%3==0?PINK:0xffe37976);
        }
        g.fill(px+pw/2-24,y+113,px+pw/2+24,y+116,0xff3f283d);
        if(minecraft.level==null) return;
        StalkerEntity model=minecraft.level.getEntity(data.entity()) instanceof StalkerEntity actor?actor:null;
        if(model==null) {
            if(preview==null || preview.level()!=minecraft.level) {
                preview=new StalkerEntity(YandereStalker.STALKER,minecraft.level);
                // The renderer needs an ID even for a portrait never inserted into the level.
                preview.setId(Integer.MAX_VALUE);
            }
            preview.setItemSlot(EquipmentSlot.MAINHAND,data.gear().get(12));
            model=preview;
        }
        InventoryScreen.extractEntityInInventoryFollowsMouse(g,px+1,y+1,px+pw-1,y+124,52,0,
            px+pw/2f+18+(mouseX-px-pw/2)*.16f,y+54+(mouseY-y-60)*.15f,model);
        if(data.entity()==-1) g.centeredText(font,"Вне связи",px+pw/2,y+112,PINK);
        if(hover(px,y,pw,125)) {
            var held=data.gear().get(12);
            tip(g,held.isEmpty()?data.name():"В руке • "+held.getHoverName().getString());
        }
    }
    private void info(GuiGraphicsExtractor g,int x,int y,int width,int icon,String title,String value) {
        box(g,x,y,width,33,FRAME,TILE);
        g.item(data.gear().get(icon),x+6,y+9);
        g.text(font,title,x+28,y+5,PINK);
        line(g,value,x+28,y+18,width-32,WHITE);
    }
    private void meter(GuiGraphicsExtractor g,int x,int y,int width,int i,int value,int max) {
        pixels(g,GLYPHS[i],x,y,COLORS[i]);
        int size=(width-12-37)/10;
        for(int j=0;j<10;j++) {
            int dx=x+13+j*size;
            g.fill(dx,y+1,dx+size-1,y+8,0xff4a394d);
            int n=max==0?0:Math.clamp((value*10-j*max)*(size-1)/max,0,size-1);
            if(n>0) {
                g.fill(dx,y+1,dx+n,y+8,COLORS[i]);
                g.fill(dx,y+1,dx+n,y+2,0x78ffffff);
                g.fill(dx,y+6,dx+n,y+8,0x35000000);
            }
        }
        String text=max==0?"—":i==2?value+"%":value+"/"+max;
        g.text(font,text,x+width-font.width(text),y,WHITE);
        if(hover(x,y-2,width,12)) tip(g,METERS[i]+" • "+text);
    }
    private void overview(GuiGraphicsExtractor g,int x,int y,int width) {
        box(g,x,y,width,29,FRAME,TILE);
        line(g,data.location(),x+6,y+5,width-12,MINT);
        line(g,data.coordinates(),x+6,y+16,width-12,WHITE);
        info(g,x,y+32,width,13,"Что делает",data.work());
        box(g,x,y+68,width,48,FRAME,TILE);
        meter(g,x+6,y+74,width-12,0,data.health(),data.maxHealth());
        meter(g,x+6,y+89,width-12,1,data.hunger(),data.entity()<0?0:20);
        meter(g,x+6,y+103,width-12,2,data.energy(),data.entity()<0?0:100);
        info(g,x,y+119,width,14,"Ему нужно",data.need());
    }
    private void training(GuiGraphicsExtractor g,int x,int y,int width) {
        box(g,x,y,width,152,FRAME,TILE);
        g.text(font,"Опыт "+data.xp()+"  •  Очки "+data.points(),x+6,y+7,MINT);
        g.text(font,"1 очко за 10 опыта",x+6,y+19,TEXT);
        for(int i=0;i<3;i++) {
            int dy=y+31+27*i;
            g.text(font,i==0?"Ближний бой":i==1?"Здоровье":"Добыча",x+6,dy,WHITE);
            for(int j=0;j<5;j++) g.fill(x+6+13*j,dy+11,x+17+13*j,dy+15,j<level(i)?PINK:FRAME);
        }
        g.text(font,"Путь к цели",x+6,y+114,TEXT);
        if(clear.isHovered()) tip(g,"Ломать мешающие блоки при работе");
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        mouseX=mx; mouseY=my;
        int x=left,y=top;
        box(g,x,y+9,w,211,0xffab607f,INK);
        box(g,x+3,y+12,w-6,205,FRAME,0xff1a1524);
        for(int dx:new int[]{x+2,x+w-8}) for(int dy:new int[]{y+11,y+212}) {
            g.fill(dx,dy,dx+6,dy+6,0xffb35877);
            g.fill(dx+1,dy+1,dx+5,dy+5,PINK);
        }
        int mid=x+w/2;
        String name=font.plainSubstrByWidth(data.name(),Math.min(112,w-216));
        int half=font.width(name)/2+22;
        box(g,mid-half,y+1,half*2,24,PINK,0xff45273c);
        g.centeredText(font,name,mid,y+9,WHITE);
        pixels(g,GLYPHS[0],mid-half+6,y+10,PINK);
        pixels(g,GLYPHS[0],mid+half-14,y+10,PINK);
        g.text(font,"Доверие "+data.trust(),x+12,y+19,PINK);
        String xp="Опыт "+data.xp();
        g.text(font,xp,x+w-12-font.width(xp),y+19,MINT);
        portrait(g,x+9,y+34);
        int rx=x+16+side,rw=w-side-25;
        if(data.entity()==-2) {
            box(g,rx,y+34,rw,152,FRAME,TILE);
            int center=rx+rw/2;
            g.centeredText(font,"До первой встречи",center,y+45,PINK);
            g.centeredText(font,"Выбери его облик",center,y+60,WHITE);
            g.centeredText(font,"Для знакомства нажми",center,y+139,TEXT);
            g.centeredText(font,"«Начать чат»",center,y+152,MINT);
            g.centeredText(font,"в настройках связи",center,y+165,TEXT);
        } else if(directory) {
            for(int i=0;i<pages.length;i++) {
                var page=pages[i];
                if(!page.active && hover(page.getX(),page.getY(),page.getWidth(),19))
                    tip(g,ACTIONS[i]==-1?"Только в одиночной игре":ACTIONS[i]>=21?"Подойди к спутнику":"Сначала встреться с ним");
            }
        } else if(skills) training(g,rx,y+34,rw); else overview(g,rx,y+34,rw);
        if(pack.visible && !pack.active && hover(pack.getX(),pack.getY(),pack.getWidth(),19)) tip(g,"Подойди на 5 блоков без преград");
        super.extractRenderState(g,mx,my,delta);
        if(ticks<until) {
            box(g,x+8,y+7,w-16,20,PINK,INK);
            g.centeredText(font,font.plainSubstrByWidth(notice,w-24),mid,y+13,WHITE);
        }
    }
}
