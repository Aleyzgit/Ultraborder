package de.ultraborder.client;

import de.ultraborder.client.model.BorderState;
import de.ultraborder.client.network.RawPayload;
import de.ultraborder.client.network.SyncDecoder;
import de.ultraborder.client.render.CustomBorderRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicReference;

public final class UltraBorderClient implements ClientModInitializer {
    public static final AtomicReference<BorderState> STATE = new AtomicReference<>(BorderState.EMPTY);

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(RawPayload.HELLO_ID, RawPayload.helloCodec());
        PayloadTypeRegistry.playS2C().register(RawPayload.SYNC_ID, RawPayload.syncCodec());
        ClientPlayNetworking.registerGlobalReceiver(RawPayload.SYNC_ID, (payload, context) -> {
            try { STATE.set(SyncDecoder.decode(payload.data())); }
            catch (Exception ex) { System.err.println("UltraBorder-Sync verworfen: " + ex.getMessage()); }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            STATE.set(BorderState.EMPTY);
            ClientPlayNetworking.send(new RawPayload(RawPayload.HELLO_ID, ByteBuffer.allocate(4).putInt(SyncDecoder.PROTOCOL).array()));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> STATE.set(BorderState.EMPTY));
        CustomBorderRenderer.register();
    }
}
