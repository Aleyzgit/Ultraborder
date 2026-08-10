package de.ultraborder.client.render;

public final class CustomBorderRenderer {
    private CustomBorderRenderer() {}
    public static void register() {
        VanillaBorderGpuRenderer.register();
    }
}
