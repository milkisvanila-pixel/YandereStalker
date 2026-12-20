package com.yanderestalker.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import java.util.List;

public record CompanionView(boolean open, int entity, String name, String location, String coordinates,
        String work, String need, int health, int maxHealth, int hunger, int energy, int trust,
        int xp, int points, int power, int vitality, int mining, boolean clearing,
        boolean nearby, boolean phone, int selected, List<ItemStack> gear) implements CustomPacketPayload {
    public static final Type<CompanionView> TYPE=new Type<>(Identifier.fromNamespaceAndPath("yandere_stalker","companion_view"));
    private static final StreamCodec<RegistryFriendlyByteBuf,List<ItemStack>> GEAR=
        ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(15));
    public CompanionView {
        if(gear.size()!=15) throw new IllegalArgumentException("Expected 4 armor, 8 tools, hand, activity and need");
    }
    public static final StreamCodec<RegistryFriendlyByteBuf,CompanionView> CODEC=StreamCodec.of((b,s)->{
        b.writeBoolean(s.open); b.writeInt(s.entity);
        b.writeUtf(s.name); b.writeUtf(s.location); b.writeUtf(s.coordinates); b.writeUtf(s.work); b.writeUtf(s.need);
        b.writeInt(s.health); b.writeInt(s.maxHealth); b.writeInt(s.hunger); b.writeInt(s.energy); b.writeInt(s.trust);
        b.writeInt(s.xp); b.writeInt(s.points); b.writeInt(s.power); b.writeInt(s.vitality); b.writeInt(s.mining);
        b.writeBoolean(s.clearing); b.writeBoolean(s.nearby); b.writeBoolean(s.phone); b.writeInt(s.selected);
        GEAR.encode(b,s.gear);
    },b->new CompanionView(b.readBoolean(),b.readInt(),b.readUtf(),b.readUtf(),b.readUtf(),b.readUtf(),b.readUtf(),
        b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt(),
        b.readBoolean(),b.readBoolean(),b.readBoolean(),b.readInt(),GEAR.decode(b)));
    @Override public Type<CompanionView> type() { return TYPE; }
}
