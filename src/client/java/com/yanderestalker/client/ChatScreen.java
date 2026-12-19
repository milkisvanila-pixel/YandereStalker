package com.yanderestalker.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.yanderestalker.YandereStalker;
import com.yanderestalker.chat.ChatSettings;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.function.*;

final class ChatScreen extends Screen {
    private final ChatSettings options;
    private EditBox address,model;
    private String secret="",status="Начать чат • привязать спутника без читов";
    private boolean busy;

    static void register() {
        var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.yandere_stalker.ai",InputConstants.KEY_K,KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            while(key.consumeClick()) {
                if(client.player==null || client.gui.screen()!=null) continue;
                if(client.getSingleplayerServer()==null) {
                    client.player.sendSystemMessage(Component.literal("На сервере ИИ настраивает администратор."));
                    continue;
                }
                try {
                    client.gui.setScreen(new ChatScreen(ChatSettings.load(FabricLoader.getInstance().getConfigDir())));
                } catch(Exception ex) {
                    client.player.sendSystemMessage(Component.literal("Не удалось прочитать yandere-ai.properties"));
                }
            }
        });
    }
    ChatScreen(ChatSettings options) {
        super(Component.literal("Связь со спутником"));
        this.options=options;
    }
    private EditBox input(int dy,String label,String initial,int max) {
        var box=new EditBox(font,width/2-78,height/2+dy,219,18,Component.literal(label));
        box.setMaxLength(max); box.setValue(initial);
        return addRenderableWidget(box);
    }
    private void button(String text,int x,int y,int w,Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text),b->{if(!busy) action.run();})
            .bounds(width/2+x,height/2+y,w,19).build());
    }
    private void toggle(String text,int x,int y,BooleanSupplier value,Runnable flip,String help) {
        Supplier<Component> label=()->Component.literal(text+" • "+(value.getAsBoolean()?"вкл":"выкл"))
            .withColor(value.getAsBoolean()?0xaaf2d5:0xeee2f1);
        addRenderableWidget(Button.builder(label.get(),b->{
            if(!busy) { flip.run(); b.setMessage(label.get()); status=help; }
        }).bounds(width/2+x,height/2+y,139,19).build());
    }
    @Override protected void init() {
        address=input(-84,"Адрес",address==null?options.url:address.getValue(),240);
        model=input(-62,"Модель",model==null?options.model:model.getValue(),100);
        button("Вставить ключ",-78,-39,128,()->{
            String clip=minecraft.keyboardHandler.getClipboard().strip();
            if(!clip.matches("[!-~]{8,512}")) { status="Скопируй только ключ без пробелов"; return; }
            secret=clip;
            status="Ключ вставлен. Проверь адрес провайдера";
        });
        toggle("ИИ",-141,-14,()->options.enabled,()->options.enabled=!options.enabled,"ИИ передаёт сообщения провайдеру");
        toggle("Чат по имени",2,-14,()->options.chat,()->options.chat=!options.chat,"В чате T напиши «Сталкер, привет!»");
        toggle("Данные мира",-141,9,()->options.context,()->options.context=!options.context,"Координаты, инвентарь, события и планы");
        toggle("Инициатива",2,9,()->options.initiative,()->options.initiative=!options.initiative,"Сам пишет через ИИ • расходует токены");
        button("Сохранить",-141,78,87,()->apply(0));
        button("Проверить",-51,78,88,()->apply(2));
        button("Начать чат",40,78,101,()->apply(1));
    }
    void apply(int action) {
        var server=minecraft.getSingleplayerServer();
        if(server==null || busy) return;
        options.url=address.getValue();
        options.model=model.getValue();
        if(action==1 && !options.chat) { options.chat=true; rebuildWidgets(); }
        status=action==2?"Проверяю связь…":"Сохраняю…";
        busy=true;
        address.setEditable(false); model.setEditable(false);
        var client=minecraft;
        YandereStalker.configure(server,options,secret,action,result->client.execute(()->{
            if(client.gui.screen()!=this) return;
            busy=false; status=result;
            address.setEditable(true); model.setEditable(true);
            if(result.equals("Начали")) onClose();
            else if(options.hasKey && (result.equals("Сохранено") || result.startsWith("Связь есть"))) secret="";
        }));
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        int x=width/2,y=height/2;
        g.fill(x-152,y-114,x+152,y+111,0xffbb829e);
        g.fill(x-151,y-113,x+151,y+110,0xff191622);
        g.centeredText(font,title,x,y-103,0xffff9bb4);
        g.text(font,"API URL",x-140,y-79,0xffeee2f1);
        g.text(font,"Модель",x-140,y-57,0xffeee2f1);
        g.text(font,"Ключ",x-140,y-34,0xffeee2f1);
        g.text(font,!secret.isEmpty()?"Вставлен":options.hasKey?"Сохранён":"Нет ключа",x+58,y-34,0xffaaf2d5);
        g.centeredText(font,status,x,y+36,0xffffbfd0);
        g.centeredText(font,"Все кнопки ниже сохраняют настройки",x,y+51,0xffc7b9d1);
        g.centeredText(font,"Проверка расходует токены • Esc для выхода",x,y+63,0xffc7b9d1);
        super.extractRenderState(g,mx,my,delta);
    }
}
