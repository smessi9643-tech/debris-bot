package dev.debrisbot;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.util.Mth;

/**
 * Detached camera. Your real character stays where it is (the miner, auto-totem and log-off
 * keep working); the view flies around with W/A/S/D, Space (up) and Shift (down).
 * Turned on and off from the Mod Menu screen.
 *
 * How it works without touching Minecraft's input code: a throw-away RemotePlayer becomes the
 * camera entity. Each tick we move it from the keys, add your mouse movement to it, and put your
 * real player's rotation back so your character does not turn.
 */
final class Freecam {
    private Freecam() {}

    private static final double SPEED = 0.9; // blocks per tick

    static boolean active = false;

    private static RemotePlayer camera;
    private static float camYaw;
    private static float camPitch;
    private static float lastYaw;
    private static float lastPitch;

    static void toggle(Minecraft mc) {
        if (active) disable(mc);
        else enable(mc);
    }

    static void enable(Minecraft mc) {
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || active) return;

        camera = new RemotePlayer(level, p.getGameProfile());
        camera.copyPosition(p);
        camera.setOldPosAndRot();
        camYaw = p.getYRot();
        camPitch = p.getXRot();
        lastYaw = camYaw;
        lastPitch = camPitch;

        mc.setCameraEntity(camera);
        active = true;
        Compat.chat(p, "Freecam ON (W/A/S/D, Space = up, Shift = down)");
    }

    static void disable(Minecraft mc) {
        if (!active) return;
        active = false;
        camera = null;
        if (mc.player != null) {
            mc.setCameraEntity(mc.player);
            Compat.chat(mc.player, "Freecam OFF");
        }
    }

    /** Runs before the game ticks the player, so key changes here are what the player sees. */
    static void startTick(Minecraft mc) {
        if (!active) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || camera == null) {
            active = false;
            camera = null;
            return;
        }

        // 1. mouse look: whatever turned your player since last tick goes to the camera instead
        camYaw += p.getYRot() - lastYaw;
        camPitch = Mth.clamp(camPitch + (p.getXRot() - lastPitch), -90.0f, 90.0f);
        p.setYRot(lastYaw);
        p.setXRot(lastPitch);
        p.yRotO = lastYaw;
        p.xRotO = lastPitch;

        // 2. fly
        camera.setOldPosAndRot();
        camera.setYRot(camYaw);
        camera.setXRot(camPitch);

        if (mc.screen == null) {
            long w = Compat.window(mc);
            double fwd = key(w, GLFW.GLFW_KEY_W) - key(w, GLFW.GLFW_KEY_S);
            double strafe = key(w, GLFW.GLFW_KEY_D) - key(w, GLFW.GLFW_KEY_A);
