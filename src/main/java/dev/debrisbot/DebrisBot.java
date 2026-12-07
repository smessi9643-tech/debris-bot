package dev.debrisbot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Everything is also controllable from Mod Menu (Mods -> Debris Bot -> Configure).
 * Quick key: K toggles the miner (only while no screen is open).
 * Auto-totem and the nearby-player log-off run by themselves.
 */
public class DebrisBot implements ClientModInitializer {
    static final DebrisMiner MINER = new DebrisMiner();
    private final AutoTotem totem = new AutoTotem();
    private final AutoLogout logout = new AutoLogout();

    private static final int KEY_MINER = GLFW.GLFW_KEY_K;
    private boolean minerKeyWasDown = false;

    @Override
    public void onInitializeClient() {
        Config.load();
        EspRenderer.init();
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            MINER.reset(mc);
            DebrisTracker.clear();
            logout.tick(mc, MINER); // resets its flag
            return;
        }

        // 1. safety first
        logout.tick(mc, MINER);
        totem.tick(mc);

        // 2. quick toggle key
        if (mc.screen == null) {
            boolean k = GLFW.glfwGetKey(Compat.window(mc), KEY_MINER) == GLFW.GLFW_PRESS;
            if (k && !minerKeyWasDown) MINER.setEnabled(mc, !MINER.enabled);
            minerKeyWasDown = k;
        }

        // 3. find debris (needed by the ESP and by the miner), then act on it
        if (Config.esp || Config.tracers || MINER.enabled) DebrisTracker.tick(mc);
        MINER.tick(mc);
    }
}
