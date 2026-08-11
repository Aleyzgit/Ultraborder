package de.ultraborder.client.v26.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.ultraborder.client.model.BorderData;
import de.ultraborder.client.model.BorderState;
import de.ultraborder.client.model.WallData;
import de.ultraborder.client.v26.UltraBorderClient26;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

public final class VanillaBorderGpuRenderer26 {
    private static final int RED = 0x20;
    private static final int GREEN = 0xA0;
    private static final int BLUE = 0xFF;
    private static final int FULL_LIGHT = 0x00F000F0;
    private static final RenderType BORDER_TYPE = RenderTypes.entityTranslucent(WorldBorderRenderer.FORCEFIELD_LOCATION);

    private VanillaBorderGpuRenderer26() {}

    public static void register() {
        LevelRenderEvents.END_MAIN.register(context -> render(context.poseStack(), context.submitNodeCollector()));
    }

    private static void render(PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        BorderState state = UltraBorderClient26.STATE.get();
        if (state == BorderState.EMPTY || (state.border() == null && state.walls().isEmpty())) return;

        Vec3 camera = client.gameRenderer.mainCamera().position();
        double view = client.options.getEffectiveRenderDistance() * 16.0;
        double vertical = Math.max(view, 384.0);
        float alpha = (float)Math.pow(clamp(1.0 - nearestDistance(state, camera) / view, 0, 1), 4);
        if (alpha <= 0.001F) return;
        float scroll = (float)(Util.getMillis() % 3000L) / 3000.0F;

        collector.submitCustomGeometry(poseStack, BORDER_TYPE,
            (pose, out) -> appendGeometry(out, pose, state, camera, view, vertical, alpha, scroll));
    }

    private static void appendGeometry(VertexConsumer out, PoseStack.Pose pose, BorderState state, Vec3 camera,
                                       double view, double vertical, float alpha, float scroll) {
        BorderData border = state.border();
        if (border != null && border.shape() == BorderData.Shape.CIRCLE) {
            appendCircle(out, pose, border, camera, view, vertical, alpha, scroll);
        }
        for (WallData wall : state.walls()) {
            appendWall(out, pose, wall, camera, view, vertical, alpha, scroll);
        }
    }

    private static void appendCircle(VertexConsumer out, PoseStack.Pose pose, BorderData border, Vec3 camera,
                                     double view, double vertical, float alpha, float scroll) {
        double d = Math.hypot(camera.x - border.centerX(), camera.z - border.centerZ());
        if (Math.abs(d - border.radius()) > view && d + border.radius() > view) return;
        double center = Math.atan2(camera.z - border.centerZ(), camera.x - border.centerX());
        double half;
        if (d < 1.0e-6 || d + border.radius() <= view) half = Math.PI;
        else half = Math.acos(clamp((d * d + border.radius() * border.radius() - view * view)
            / (2 * d * border.radius()), -1, 1));
        double arc = half * 2;
        int segments = Math.max(16, (int)Math.ceil(arc * border.radius() / 2.0));
        double y0 = camera.y - vertical;
        double y1 = camera.y + vertical;
        for (int i = 0; i < segments; i++) {
            double a = center - half + arc * i / segments;
            double b = center - half + arc * (i + 1) / segments;
            double x1 = border.centerX() + Math.cos(a) * border.radius();
            double z1 = border.centerZ() + Math.sin(a) * border.radius();
            double x2 = border.centerX() + Math.cos(b) * border.radius();
            double z2 = border.centerZ() + Math.sin(b) * border.radius();
            quad(out, pose, camera, x1, z1, x2, z2, y0, y1,
                border.radius() * a / 2.0 + scroll, border.radius() * b / 2.0 + scroll,
                y0 * 0.5 + scroll, y1 * 0.5 + scroll, alpha);
        }
    }

    private static void appendWall(VertexConsumer out, PoseStack.Pose pose, WallData wall, Vec3 camera,
                                   double view, double vertical, float alpha, float scroll) {
        double dx = wall.x2() - wall.x1();
        double dz = wall.z2() - wall.z1();
        double length = Math.hypot(dx, dz);
        if (length < 0.01) return;
        double centerT = ((camera.x - wall.x1()) * dx + (camera.z - wall.z1()) * dz) / (length * length);
        double range = view / length;
        double from = wall.infiniteWidth() ? centerT - range : Math.max(0, centerT - range);
        double to = wall.infiniteWidth() ? centerT + range : Math.min(1, centerT + range);
        if (from >= to) return;
        double closest = wall.infiniteWidth() ? centerT : clamp(centerT, 0, 1);
        double cx = wall.x1() + dx * closest;
        double cz = wall.z1() + dz * closest;
        if (Math.hypot(camera.x - cx, camera.z - cz) > view) return;
        double x1 = wall.x1() + dx * from;
        double z1 = wall.z1() + dz * from;
        double x2 = wall.x1() + dx * to;
        double z2 = wall.z1() + dz * to;
        double y0 = wall.infiniteHeight() ? camera.y - vertical : Math.min(wall.y1(), wall.y2());
        double y1 = wall.infiniteHeight() ? camera.y + vertical : Math.max(wall.y1(), wall.y2()) + 1;
        quad(out, pose, camera, x1, z1, x2, z2, y0, y1,
            from * length / 2.0 + scroll, to * length / 2.0 + scroll,
            y0 * 0.5 + scroll, y1 * 0.5 + scroll, alpha);
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, Vec3 camera,
                             double x1, double z1, double x2, double z2, double y0, double y1,
                             double u0, double u1, double v0, double v1, float alpha) {
        int a = Math.max(1, Math.min(255, Math.round(alpha * 255.0F)));
        float nx = (float)(z2 - z1);
        float nz = (float)(x1 - x2);
        float normalLength = (float)Math.hypot(nx, nz);
        if (normalLength > 0) {
            nx /= normalLength;
            nz /= normalLength;
        }
        vertex(out, pose, camera, x1, y0, z1, u0, v0, nx, nz, a);
        vertex(out, pose, camera, x2, y0, z2, u1, v0, nx, nz, a);
        vertex(out, pose, camera, x2, y1, z2, u1, v1, nx, nz, a);
        vertex(out, pose, camera, x1, y1, z1, u0, v1, nx, nz, a);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, Vec3 camera,
                               double x, double y, double z, double u, double v,
                               float nx, float nz, int alpha) {
        out.addVertex(pose, (float)(x - camera.x), (float)(y - camera.y), (float)(z - camera.z))
            .setColor(RED, GREEN, BLUE, alpha)
            .setUv((float)u, (float)v)
            .setOverlay(0)
            .setLight(FULL_LIGHT)
            .setNormal(pose, nx, 0.0F, nz);
    }

    private static double nearestDistance(BorderState state, Vec3 camera) {
        double nearest = Double.POSITIVE_INFINITY;
        BorderData border = state.border();
        if (border != null && border.shape() == BorderData.Shape.CIRCLE) {
            nearest = Math.abs(Math.hypot(camera.x - border.centerX(), camera.z - border.centerZ()) - border.radius());
        }
        for (WallData wall : state.walls()) {
            double dx = wall.x2() - wall.x1();
            double dz = wall.z2() - wall.z1();
            double denominator = dx * dx + dz * dz;
            if (denominator < 1.0e-6) continue;
            double t = ((camera.x - wall.x1()) * dx + (camera.z - wall.z1()) * dz) / denominator;
            if (!wall.infiniteWidth()) t = clamp(t, 0, 1);
            nearest = Math.min(nearest,
                Math.hypot(camera.x - (wall.x1() + dx * t), camera.z - (wall.z1() + dz * t)));
        }
        return nearest;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
