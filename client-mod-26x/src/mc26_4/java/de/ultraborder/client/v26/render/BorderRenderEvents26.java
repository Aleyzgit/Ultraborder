package de.ultraborder.client.v26.render;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

final class BorderRenderEvents26 {
    private BorderRenderEvents26() {}

    static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(context ->
                VanillaBorderGpuRenderer26.render(context.poseStack(), context.submitNodeCollector()));
    }
}
