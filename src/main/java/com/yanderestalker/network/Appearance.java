package com.yanderestalker.network;

import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.network.RegistryFriendlyByteBuf;

public record Appearance(int skin) implements CustomPacketPayload {
    public static final Type<Appearance> TYPE = new Type<>(Identifier.fromNamespaceAndPath("yandere_stalker","appearance"));
    public static final StreamCodec<RegistryFriendlyByteBuf,Appearance> CODEC =
        StreamCodec.composite(ByteBufCodecs.VAR_INT,Appearance::skin,Appearance::new);
    @Override public Type<Appearance> type() { return TYPE; }
}
