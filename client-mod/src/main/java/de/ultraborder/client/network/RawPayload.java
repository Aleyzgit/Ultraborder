package de.ultraborder.client.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record RawPayload(Id<RawPayload> id, byte[] data) implements CustomPayload {
    public static final Id<RawPayload> HELLO_ID = new Id<>(Identifier.of("ultraborder", "hello"));
    public static final Id<RawPayload> SYNC_ID = new Id<>(Identifier.of("ultraborder", "sync"));

    public static final PacketCodec<PacketByteBuf, RawPayload> helloCodec() { return codec(HELLO_ID); }
    public static final PacketCodec<PacketByteBuf, RawPayload> syncCodec() { return codec(SYNC_ID); }

    private static PacketCodec<PacketByteBuf, RawPayload> codec(Id<RawPayload> id) {
        return CustomPayload.codecOf((value, buf) -> buf.writeBytes(value.data), buf -> {
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return new RawPayload(id, data);
        });
    }

    @Override public Id<? extends CustomPayload> getId() { return id; }
}
