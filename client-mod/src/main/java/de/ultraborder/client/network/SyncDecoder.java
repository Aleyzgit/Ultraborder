package de.ultraborder.client.network;

import de.ultraborder.client.model.BorderData;
import de.ultraborder.client.model.BorderState;
import de.ultraborder.client.model.WallData;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class SyncDecoder {
    private static final int MAGIC = 0x55425231;
    public static final int PROTOCOL = 1;
    private SyncDecoder() {}

    public static BorderState decode(byte[] bytes) throws IOException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC) throw new IOException("Ungültiger UltraBorder-Header");
            if (in.readInt() != PROTOCOL) throw new IOException("Nicht unterstütztes UltraBorder-Protokoll");
            String world = readString(in);
            BorderData border = null;
            if (in.readBoolean()) {
                int shape = in.readUnsignedByte();
                if (shape >= BorderData.Shape.values().length) throw new IOException("Ungültige Border-Form");
                border = new BorderData(BorderData.Shape.values()[shape], in.readDouble(), in.readDouble(), in.readDouble());
            }
            int count = in.readInt();
            if (count < 0 || count > 512) throw new IOException("Ungültige Wall-Anzahl");
            var walls = new ArrayList<WallData>(count);
            for (int i = 0; i < count; i++) {
                walls.add(new WallData(readString(in), in.readDouble(), in.readDouble(), in.readDouble(),
                    in.readDouble(), in.readDouble(), in.readDouble(), in.readBoolean(), in.readBoolean()));
            }
            return new BorderState(world, border, List.copyOf(walls));
        }
    }

    private static String readString(DataInputStream in) throws IOException {
        int length = in.readUnsignedShort();
        if (length > 4096) throw new IOException("String zu lang");
        return new String(in.readNBytes(length), StandardCharsets.UTF_8);
    }
}
