package de.ultraborder.client.v26;

import de.ultraborder.client.model.BorderState;
import de.ultraborder.client.network.SyncDecoder;
import de.ultraborder.client.v26.network.RawPayload26;
import de.ultraborder.client.v26.render.VanillaBorderGpuRenderer26;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicReference;

public final class UltraBorderClient26 implements ClientModInitializer {
    public static final AtomicReference<BorderState> STATE = new AtomicReference<>(BorderState.EMPTY);

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.serverboundPlay().register(RawPayload26.HELLO_ID, RawPayload26.helloCodec());
        PayloadTypeRegistry.clientboundPlay().register(RawPayload26.SYNC_ID, RawPayload26.syncCodec());
        ClientPlayNetworking.registerGlobalReceiver(RawPayload26.SYNC_ID, (payload, context) -> {
            try {
                STATE.set(SyncDecoder.decode(payload.data()));
            } catch (Exception ex) {
                System.err.println("UltraBorder sync rejected: " + ex.getMessage());
            }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            STATE.set(BorderState.EMPTY);
            ClientPlayNetworking.send(new RawPayload26(RawPayload26.HELLO_ID,
                ByteBuffer.allocate(4).putInt(SyncDecoder.PROTOCOL).array()));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> STATE.set(BorderState.EMPTY));
        VanillaBorderGpuRenderer26.register();
    }
}
