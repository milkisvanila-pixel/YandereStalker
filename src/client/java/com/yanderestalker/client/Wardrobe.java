package com.yanderestalker.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.yanderestalker.network.Look;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.*;
import java.nio.*;
import java.nio.file.*;
import java.io.*;
import java.util.List;

final class Wardrobe extends Screen {
    static final Identifier ACTIVE=Identifier.fromNamespaceAndPath("yandere_stalker","custom");
    private static final Identifier PREVIEW=Identifier.fromNamespaceAndPath("yandere_stalker","preview");
    static Look active;
    private final Screen parent;
    private byte[] pixels;
    private boolean slim;
    private int slot=1;
    private EditBox name;
    private String hint="Перетащи PNG в окно";
    Wardrobe(Screen parent) {
        super(Component.literal("Примерочная"));
        this.parent=parent;
        if(active!=null) { pixels=active.pixels(); slim=active.slim(); upload(PREVIEW,pixels); }
    }

    static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->active=null);
        ClientPlayNetworking.registerGlobalReceiver(Look.TYPE,(look,ctx)->{
            active=look.pixels().length==16384?look:null;
            if(active!=null) upload(ACTIVE,active.pixels());
        });
    }
    private static void upload(Identifier id,byte[] pixels) {
        var image=new NativeImage(64,64,false);
        var bytes=ByteBuffer.wrap(pixels);
        for(int y=0;y<64;y++) for(int x=0;x<64;x++) image.setPixel(x,y,bytes.getInt());
        Minecraft.getInstance().getTextureManager().register(id,new DynamicTexture(()->"Companion",image));
    }
    static byte[] read(Path file) throws IOException {
        if(!file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png") || !Files.isRegularFile(file)) throw new IOException();
        byte[] raw;
        try(var in=Files.newInputStream(file)) { raw=in.readNBytes(131073); }
        if(raw.length<33 || raw.length>131072) throw new IOException();
        var header=ByteBuffer.wrap(raw);
        if(header.getLong()!=0x89504e470d0a1a0aL || header.getInt()!=13 || header.getInt()!=0x49484452 ||
            header.getInt()!=64 || (header.getInt(20)!=32 && header.getInt(20)!=64)) throw new IOException();
        try(var source=NativeImage.read(raw); var target=new NativeImage(64,64,true)) {
            if(source.getWidth()!=64 || source.getHeight()!=header.getInt(20)) throw new IOException();
            for(int y=0;y<source.getHeight();y++) for(int x=0;x<64;x++) target.setPixel(x,y,source.getPixel(x,y));
            if(source.getHeight()==32) {
                for(int[] part:new int[][]{{0,16},{40,32}}) {
                    int from=part[0],to=part[1];
                    for(int i=0;i<6;i++) {
                        int u=i<2?4+i*4:(i-2)*4;
                        int dest=i==2?8:i==4?0:u;
                        for(int y=0;y<(i<2?4:12);y++) for(int x=0;x<4;x++)
                            target.setPixel(to+dest+x,(i<2?48:52)+y,source.getPixel(from+u+3-x,(i<2?16:20)+y));
                    }
                }
            }
            var buf=ByteBuffer.allocate(16384);
            for(int y=0;y<64;y++) for(int x=0;x<64;x++) buf.putInt(target.getPixel(x,y));
            return buf.array();
        }
    }
    @Override public void onFilesDrop(List<Path> files) {
        try {
            if(files.size()!=1) throw new IOException();
            pixels=read(files.getFirst());
            upload(PREVIEW,pixels);
            hint="Потяни модель мышью";
        } catch(Exception e) { hint="Нужен PNG 64×64 или 64×32 до 128 КБ"; }
    }
    private Path preset() {
        return FabricLoader.getInstance().getConfigDir().resolve("yandere-look-"+slot+".dat");
    }
    private void save() {
        if(pixels==null || !name.getValue().matches("[\\p{L}0-9 _-]{1,24}") || name.getValue().isBlank()) {
            hint="Выбери PNG и введи имя"; return;
        }
        try(var out=new DataOutputStream(Files.newOutputStream(preset()))) {
            out.writeUTF(name.getValue()); out.writeBoolean(slim); out.write(pixels);
        } catch(IOException e) { hint="Не удалось записать пресет"; return; }
        ClientPlayNetworking.send(new Look(name.getValue(),slim,pixels));
        onClose();
    }
    private void load() {
        try(var in=new DataInputStream(Files.newInputStream(preset()))) {
            var n=in.readUTF(); boolean model=in.readBoolean(); var data=in.readNBytes(16385);
            if(data.length!=16384) throw new IOException();
            name.setValue(n); slim=model; pixels=data; upload(PREVIEW,pixels);
            hint="Загружен пресет "+slot;
        } catch(IOException e) { hint="Пустой слот "+slot; }
    }
    private Button button(int row,String label,Button.OnPress action) {
        return addRenderableWidget(Button.builder(Component.literal(label),action)
            .bounds(width/2+6,height/2-47+row*23,108,20).build());
    }
    @Override protected void init() {
        String draft=name!=null?name.getValue():active==null?"Яндере":active.name();
        name=addRenderableWidget(new EditBox(font,width/2+6,height/2-71,108,20,Component.literal("Имя")));
        name.setMaxLength(24); name.setValue(draft);
        var model=button(0,slim?"Alex":"Steve",b->{ slim=!slim; b.setMessage(Component.literal(slim?"Alex":"Steve")); });
        button(1,"Слот "+slot,b->{ slot=slot%3+1; b.setMessage(Component.literal("Слот "+slot)); });
        button(2,"Загрузить",b->{ load(); model.setMessage(Component.literal(slim?"Alex":"Steve")); });
        button(3,"Сохранить всем",b->save());
        button(4,"Назад",b->onClose());
        var widget=new PlayerSkinWidget(110,145,minecraft.getEntityModels(),()->{
            var id=pixels==null?Identifier.fromNamespaceAndPath("yandere_stalker","textures/entity/human0.png"):PREVIEW;
            return PlayerSkin.insecure(new ClientAsset.ResourceTexture(id,id),null,null,slim?PlayerModelType.SLIM:PlayerModelType.WIDE);
        });
        widget.setPosition(width/2-118,height/2-77);
        addRenderableWidget(widget);
    }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        int x=width/2,y=height/2;
        g.fill(x-128,y-106,x+128,y+106,0xff191622);
        g.centeredText(font,title,x,y-94,0xffff9bb4);
        g.centeredText(font,hint,x,y+76,0xffff9bb4);
        g.centeredText(font,"Свой облик видят все на сервере",x,y+90,0xffb9aaca);
        super.extractRenderState(g,mx,my,delta);
    }
}
