package com.yanderestalker.network;

import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.network.RegistryFriendlyByteBuf;

// Fixed-size pixel data only. Servers never decode user-controlled compressed files.
public record Look(String name,boolean slim,byte[] pixels) implements CustomPacketPayload {
    public static final Type<Look> TYPE=new Type<>(Identifier.fromNamespaceAndPath("yandere_stalker","look"));
    public static final StreamCodec<RegistryFriendlyByteBuf,Look> CODEC=StreamCodec.composite(
        ByteBufCodecs.stringUtf8(24),Look::name,ByteBufCodecs.BOOL,Look::slim,
        ByteBufCodecs.byteArray(16384),Look::pixels,Look::new);
    @Override public Type<Look> type() { return TYPE; }
}
