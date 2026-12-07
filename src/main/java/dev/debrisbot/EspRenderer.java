package dev.debrisbot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Draws a glowing box around every loaded ancient debris block plus tracer lines from your
 * crosshair to the closest ones, visible through walls (depth test disabled).
 * The block the miner is currently hunting is drawn green, the rest orange.
 *
 * Everything is built from flat quads (lines are thin camera-facing ribbons), so only one
 * simple QUADS pipeline is needed. This follows the Fabric docs "custom render pipeline"
 * example for 1.21.11. If a render API name fails to compile, this is the only file to fix.
 */
final class EspRenderer {
    private EspRenderer() {}

    private static final int MAX_TRACERS = 16;
    private static final int MAX_BOXES = 128;

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("debrisbot", "pipeline/esp_through_walls"))
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .build());

    private static final ByteBufferBuilder ALLOCATOR = new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE);
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private static MappableRingBuffer ring;
    private static int ringSize;
    private static int quadCount;

    static void init() {
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(EspRenderer::render);
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> close());
    }

    private static void close() {
        ALLOCATOR.close();
        if (ring != null) {
            ring.close();
            ring = null;
        }
    }

    // --------------------------------------------------------------- building

    private static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (!Config.esp && !Config.tracers) return;

        List<BlockPos> all = DebrisTracker.positions();
        if (all.isEmpty()) return;

        Vec3 cam = context.worldState().cameraRenderState.pos;
        BlockPos hunted = DebrisBot.MINER.target();

        List<BlockPos> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparingDouble(b -> Vec3.atCenterOf(b).distanceToSqr(cam)));

        PoseStack matrices = context.matrices();
        matrices.pushPose();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        Matrix4fc pose = matrices.last().pose();

        BufferBuilder buf = new BufferBuilder(ALLOCATOR, PIPELINE.getVertexFormatMode(), PIPELINE.getVertexFormat());
        quadCount = 0;

        Vec3 tracerStart = cam.add(mc.player.getViewVector(1.0F).scale(0.8));

        int boxes = 0;
        int tracers = 0;
        for (BlockPos b : sorted) {
            boolean isTarget = b.equals(hunted);
            float r = isTarget ? 0.2f : 1.0f;
            float g = isTarget ? 1.0f : 0.55f;
            float bl = isTarget ? 0.3f : 0.1f;

            if (Config.esp && boxes < MAX_BOXES) {
                box(buf, pose, b, cam, r, g, bl);
                boxes++;
            }
            if (Config.tracers && (tracers < MAX_TRACERS || isTarget)) {
                Vec3 end = Vec3.atCenterOf(b);
                ribbon(buf, pose, tracerStart, end, cam, 1.4f, r, g, bl, 0.85f);
                tracers++;
            }
        }

        matrices.popPose();

        if (quadCount == 0) return;
        MeshData mesh = buf.buildOrThrow();
        draw(mc, mesh);
    }

    private static void box(BufferBuilder buf, Matrix4fc m, BlockPos p, Vec3 cam, float r, float g, float b) {
        double e = 0.003;
        double x0 = p.getX() - e, y0 = p.getY() - e, z0 = p.getZ() - e;
        double x1 = p.getX() + 1 + e, y1 = p.getY() + 1 + e, z1 = p.getZ() + 1 + e;

        Vec3 a = new Vec3(x0, y0, z0), bb = new Vec3(x1, y0, z0), c = new Vec3(x1, y0, z1), d = new Vec3(x0, y0, z1);
        Vec3 e2 = new Vec3(x0, y1, z0), f = new Vec3(x1, y1, z0), g2 = new Vec3(x1, y1, z1), h = new Vec3(x0, y1, z1);

        // faint fill
        float fa = 0.16f;
        quad(buf, m, a, bb, c, d, r, g, b, fa);      // bottom
        quad(buf, m, e2, f, g2, h, r, g, b, fa);     // top
        quad(buf, m, a, bb, f, e2, r, g, b, fa);     // north
        quad(buf, m, d, c, g2, h, r, g, b, fa);      // south
        quad(buf, m, a, d, h, e2, r, g, b, fa);      // west
        quad(buf, m, bb, c, g2, f, r, g, b, fa);     // east

        // outline (12 edges)
        float ea = 0.95f;
        float w = 0.8f;
        ribbon(buf, m, a, bb, cam, w, r, g, b, ea);
        ribbon(buf, m, bb, c, cam, w, r, g, b, ea);
        ribbon(buf, m, c, d, cam, w, r, g, b, ea);
        ribbon(buf, m, d, a, cam, w, r, g, b, ea);
        ribbon(buf, m, e2, f, cam, w, r, g, b, ea);
        ribbon(buf, m, f, g2, cam, w, r, g, b, ea);
        ribbon(buf, m, g2, h, cam, w, r, g, b, ea);
        ribbon(buf, m, h, e2, cam, w, r, g, b, ea);
        ribbon(buf, m, a, e2, cam, w, r, g, b, ea);
        ribbon(buf, m, bb, f, cam, w, r, g, b, ea);
        ribbon(buf, m, c, g2, cam, w, r, g, b, ea);
        ribbon(buf, m, d, h, cam, w, r, g, b, ea);
    }

    /** A line drawn as a thin quad that always faces the camera. widthScale 1.0 is about 2px. */
    private static void ribbon(BufferBuilder buf, Matrix4fc m, Vec3 from, Vec3 to, Vec3 cam,
                               float widthScale, float r, float g, float b, float a) {
        Vec3 dir = to.subtract(from);
        Vec3 mid = from.add(to).scale(0.5);
        Vec3 toMid = mid.subtract(cam);
        Vec3 side = dir.cross(toMid);
        if (side.lengthSqr() < 1.0e-10) return;
        double dist = toMid.length();
        double w = (0.006 + 0.0022 * dist) * widthScale;
        side = side.normalize().scale(w);
        quad(buf, m, from.add(side), from.subtract(side), to.subtract(side), to.add(side), r, g, b, a);
    }

    /** Both windings, so it shows regardless of face culling. */
    private static void quad(BufferBuilder buf, Matrix4fc m, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             float r, float g, float bl, float al) {
        vertex(buf, m, a, r, g, bl, al);
        vertex(buf, m, b, r, g, bl, al);
        vertex(buf, m, c, r, g, bl, al);
        vertex(buf, m, d, r, g, bl, al);
        vertex(buf, m, d, r, g, bl, al);
        vertex(buf, m, c, r, g, bl, al);
        vertex(buf, m, b, r, g, bl, al);
        vertex(buf, m, a, r, g, bl, al);
        quadCount += 2;
    }

    private static void vertex(BufferBuilder buf, Matrix4fc m, Vec3 p, float r, float g, float b, float a) {
        buf.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }

    // ---------------------------------------------------------------- drawing

    private static void draw(Minecraft mc, MeshData mesh) {
        MeshData.DrawState drawState = mesh.drawState();
        VertexFormat format = drawState.format();

        int vertexBytes = drawState.vertexCount() * format.getVertexSize();
        if (ring == null || ringSize < vertexBytes) {
            if (ring != null) ring.close();
            ringSize = Math.max(vertexBytes, 64 * 1024);
            ring = new MappableRingBuffer(() -> "debrisbot esp vertices",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, ringSize);
        }

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (GpuBuffer.MappedView view = encoder.mapBuffer(
                ring.currentBuffer().slice(0, mesh.vertexBuffer().remaining()), false, true)) {
            MemoryUtil.memCopy(mesh.vertexBuffer(), view.data());
        }
        GpuBuffer vertices = ring.currentBuffer();

        GpuBuffer indices;
        VertexFormat.IndexType indexType;
        if (PIPELINE.getVertexFormatMode() == VertexFormat.Mode.QUADS) {
            mesh.sortQuads(ALLOCATOR, RenderSystem.getProjectionType().vertexSorting());
            indices = PIPELINE.getVertexFormat().uploadImmediateIndexBuffer(mesh.indexBuffer());
            indexType = mesh.drawState().indexType();
        } else {
            RenderSystem.AutoStorageIndexBuffer seq = RenderSystem.getSequentialBuffer(PIPELINE.getVertexFormatMode());
            indices = seq.getBuffer(drawState.indexCount());
            indexType = seq.type();
        }

        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                .writeTransform(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        RenderTarget target = mc.getMainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "debrisbot esp",
                target.getColorTextureView(), OptionalInt.empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);
            pass.setVertexBuffer(0, vertices);
            pass.setIndexBuffer(indices, indexType);
            pass.drawIndexed(0, 0, drawState.indexCount(), 1);
        }

        ring.rotate();
        mesh.close();
    }
}
