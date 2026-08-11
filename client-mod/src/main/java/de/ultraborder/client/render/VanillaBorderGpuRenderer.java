package de.ultraborder.client.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.ultraborder.client.UltraBorderClient;
import de.ultraborder.client.model.BorderData;
import de.ultraborder.client.model.BorderState;
import de.ultraborder.client.model.WallData;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.WorldBorderRendering;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Util;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalDouble;
import java.util.OptionalInt;

final class VanillaBorderGpuRenderer {
    private static final int BUFFER_USAGE = 40;
    private static final int TINT = 0x55DFFF;
    private static final RenderSystem.ShapeIndexBuffer INDICES =
        RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);

    private VanillaBorderGpuRenderer() {}

    static void register() {
        WorldRenderEvents.END_MAIN.register(context -> render());
    }

    private static void render() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;
        BorderState state = UltraBorderClient.STATE.get();
        if (state == BorderState.EMPTY || (state.border() == null && state.walls().isEmpty())) return;

        Vec3d camera = client.gameRenderer.getCamera().getCameraPos();
        double view = client.gameRenderer.getViewDistanceBlocks();
        double far = client.gameRenderer.getFarPlaneDistance();
        int estimatedQuads = estimateQuads(state, view);
        if (estimatedQuads == 0) return;

        int bytes = Math.max(4 * VertexFormats.POSITION_TEXTURE.getVertexSize(),
            estimatedQuads * 4 * VertexFormats.POSITION_TEXTURE.getVertexSize());
        try (BufferAllocator allocator = BufferAllocator.fixedSized(bytes)) {
            BufferBuilder builder = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_TEXTURE);
            int quads = appendGeometry(builder, state, camera, view, far);
            if (quads == 0) return;
            try (BuiltBuffer built = builder.end()) {
                draw(client, built, camera, view, state);
            }
        }
    }

    private static int appendGeometry(BufferBuilder out, BorderState state, Vec3d camera, double view, double far) {
        int quads = 0;
        BorderData border = state.border();
        if (border != null && border.shape() == BorderData.Shape.CIRCLE) {
            quads += appendCircle(out, border, camera, view, far);
        }
        for (WallData wall : state.walls()) quads += appendWall(out, wall, camera, view, far);
        return quads;
    }

    private static int appendCircle(BufferBuilder out, BorderData border, Vec3d camera, double view, double far) {
        double d = Math.hypot(camera.x - border.centerX(), camera.z - border.centerZ());
        if (Math.abs(d - border.radius()) > view && d + border.radius() > view) return 0;
        double center = Math.atan2(camera.z - border.centerZ(), camera.x - border.centerX());
        double half;
        if (d < 1.0e-6 || d + border.radius() <= view) half = Math.PI;
        else half = Math.acos(clamp((d * d + border.radius() * border.radius() - view * view)
            / (2 * d * border.radius()), -1, 1));
        double arc = half * 2;
        int segments = Math.max(16, (int)Math.ceil(arc * border.radius() / 2.0));
        double y0 = camera.y - far;
        double y1 = camera.y + far;
        double v0 = -fraction(camera.y * 0.5) + far;
        double v1 = -fraction(camera.y * 0.5);
        for (int i = 0; i < segments; i++) {
            double a = center - half + arc * i / segments;
            double b = center - half + arc * (i + 1) / segments;
            double x1 = border.centerX() + Math.cos(a) * border.radius();
            double z1 = border.centerZ() + Math.sin(a) * border.radius();
            double x2 = border.centerX() + Math.cos(b) * border.radius();
            double z2 = border.centerZ() + Math.sin(b) * border.radius();
            quad(out, camera, x1, z1, x2, z2, y0, y1,
                border.radius() * a / 2.0, border.radius() * b / 2.0, v0, v1);
        }
        return segments;
    }

    private static int appendWall(BufferBuilder out, WallData wall, Vec3d camera, double view, double far) {
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double length = Math.hypot(dx, dz);
        if (length < 0.01) return 0;
        double centerT = ((camera.x - wall.x1()) * dx + (camera.z - wall.z1()) * dz) / (length * length);
        double range = view / length;
        double from = wall.infiniteWidth() ? centerT - range : Math.max(0, centerT - range);
        double to = wall.infiniteWidth() ? centerT + range : Math.min(1, centerT + range);
        if (from >= to) return 0;
        double closest = wall.infiniteWidth() ? centerT : clamp(centerT, 0, 1);
        double cx = wall.x1() + dx * closest;
        double cz = wall.z1() + dz * closest;
        if (Math.hypot(camera.x - cx, camera.z - cz) > view) return 0;
        double x1 = wall.x1() + dx * from;
        double z1 = wall.z1() + dz * from;
        double x2 = wall.x1() + dx * to;
        double z2 = wall.z1() + dz * to;
        double y0 = wall.infiniteHeight() ? camera.y - far : Math.min(wall.y1(), wall.y2());
        double y1 = wall.infiniteHeight() ? camera.y + far : Math.max(wall.y1(), wall.y2()) + 1;
        quad(out, camera, x1, z1, x2, z2, y0, y1,
            from * length / 2.0, to * length / 2.0, y0 * 0.5, y1 * 0.5);
        return 1;
    }

    private static void quad(BufferBuilder out, Vec3d camera, double x1, double z1, double x2, double z2,
                             double y0, double y1, double u0, double u1, double v0, double v1) {
        out.vertex((float)(x1 - camera.x), (float)(y0 - camera.y), (float)(z1 - camera.z)).texture((float)u0, (float)v0);
        out.vertex((float)(x2 - camera.x), (float)(y0 - camera.y), (float)(z2 - camera.z)).texture((float)u1, (float)v0);
        out.vertex((float)(x2 - camera.x), (float)(y1 - camera.y), (float)(z2 - camera.z)).texture((float)u1, (float)v1);
        out.vertex((float)(x1 - camera.x), (float)(y1 - camera.y), (float)(z1 - camera.z)).texture((float)u0, (float)v1);
    }

    private static void draw(MinecraftClient client, BuiltBuffer built, Vec3d camera, double view, BorderState state) {
        int vertexCount = built.getDrawParameters().vertexCount();
        GpuBuffer vertices = RenderSystem.getDevice().createBuffer(() -> "UltraBorder custom geometry", BUFFER_USAGE,
            (long)vertexCount * VertexFormats.POSITION_TEXTURE.getVertexSize());
        try {
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(vertices.slice(), built.getBuffer());
            GpuBuffer indices = INDICES.getIndexBuffer(vertexCount);
            AbstractTexture texture = client.getTextureManager().getTexture(WorldBorderRendering.FORCEFIELD);
            Framebuffer main = client.getFramebuffer();
            Framebuffer weather = client.worldRenderer.getWeatherFramebuffer();
            GpuTextureView color = weather != null ? weather.getColorAttachmentView() : main.getColorAttachmentView();
            GpuTextureView depth = weather != null ? weather.getDepthAttachmentView() : main.getDepthAttachmentView();
            float alpha = (float)Math.pow(clamp(1.0 - nearestDistance(state, camera) / view, 0, 1), 4);
            float scroll = (float)(Util.getMeasuringTimeMs() % 3000L) / 3000.0F;
            GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().write(RenderSystem.getModelViewMatrix(),
                new Vector4f(((TINT >> 16) & 255) / 255f, ((TINT >> 8) & 255) / 255f,
                    (TINT & 255) / 255f, alpha), new Vector3f(), new Matrix4f().translation(scroll, scroll, 0));
            RenderPipeline pipeline = RenderPipelines.RENDERTYPE_WORLD_BORDER;
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "UltraBorder custom world border", color, OptionalInt.empty(), depth, OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("DynamicTransforms", uniforms);
                pass.setIndexBuffer(indices, INDICES.getIndexType());
                pass.bindTexture("Sampler0", texture.getGlTextureView(), texture.getSampler());
                pass.setVertexBuffer(0, vertices);
                pass.drawIndexed(0, 0, vertexCount / 4 * 6, 1);
            }
        } finally {
            vertices.close();
        }
    }

    private static int estimateQuads(BorderState state, double view) {
        int count = state.walls().size();
        BorderData border = state.border();
        if (border != null && border.shape() == BorderData.Shape.CIRCLE) {
            count += Math.max(16, (int)Math.ceil(Math.min(2 * Math.PI * border.radius(), 2 * Math.PI * view) / 2));
        }
        return count;
    }

    private static double nearestDistance(BorderState state, Vec3d camera) {
        double nearest = Double.POSITIVE_INFINITY;
        BorderData b = state.border();
        if (b != null && b.shape() == BorderData.Shape.CIRCLE) {
            nearest = Math.abs(Math.hypot(camera.x - b.centerX(), camera.z - b.centerZ()) - b.radius());
        }
        for (WallData w : state.walls()) {
            double dx = w.x2() - w.x1(), dz = w.z2() - w.z1();
            double denominator = dx * dx + dz * dz;
            if (denominator < 1.0e-6) continue;
            double t = ((camera.x - w.x1()) * dx + (camera.z - w.z1()) * dz) / denominator;
            if (!w.infiniteWidth()) t = clamp(t, 0, 1);
            nearest = Math.min(nearest,
                Math.hypot(camera.x - (w.x1() + dx * t), camera.z - (w.z1() + dz * t)));
        }
        return nearest;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double fraction(double value) {
        return value - Math.floor(value);
    }
}
