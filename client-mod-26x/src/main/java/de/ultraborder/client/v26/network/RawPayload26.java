package de.ultraborder.client.v26.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record RawPayload26(Type<RawPayload26> type, byte[] data) implements CustomPacketPayload {
    public static final Type<RawPayload26> HELLO_ID = new Type<>(Identifier.fromNamespaceAndPath("ultraborder", "hello"));
    public static final Type<RawPayload26> SYNC_ID = new Type<>(Identifier.fromNamespaceAndPath("ultraborder", "sync"));

    public static StreamCodec<FriendlyByteBuf, RawPayload26> helloCodec() {
        return codec(HELLO_ID);
    }

    public static StreamCodec<FriendlyByteBuf, RawPayload26> syncCodec() {
        return codec(SYNC_ID);
    }

    private static StreamCodec<FriendlyByteBuf, RawPayload26> codec(Type<RawPayload26> type) {
        return CustomPacketPayload.codec((value, buffer) -> buffer.writeBytes(value.data), buffer -> {
            byte[] data = new byte[buffer.readableBytes()];
            buffer.readBytes(data);
            return new RawPayload26(type, data);
        });
    }
}
