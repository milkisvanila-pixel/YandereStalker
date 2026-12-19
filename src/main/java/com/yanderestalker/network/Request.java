package com.yanderestalker.network;

import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.network.RegistryFriendlyByteBuf;

public record Request(int action, String text) implements CustomPacketPayload {
    public static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath("yandere_stalker","phone_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT,Request::action,ByteBufCodecs.stringUtf8(180),Request::text,Request::new);
    @Override public Type<Request> type() { return TYPE; }
}
