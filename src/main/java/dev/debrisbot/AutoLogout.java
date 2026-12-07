package dev.debrisbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

/** Disconnects as soon as another player is within the configured radius. */
final class AutoLogout {
    private boolean triggered = false;

    void tick(Minecraft mc, DebrisMiner miner) {
        if (mc.player == null || mc.level == null) {
            triggered = false;
            return;
        }
        if (!Config.autoLogout || triggered) return;

        double r = Config.logoutRadius;
        double r2 = r * r;
        for (AbstractClientPlayer other : mc.level.players()) {
            if (other == mc.player || other.isSpectator()) continue;
            if (mc.player.distanceToSqr(other) <= r2) {
                triggered = true;
                miner.reset(mc);
                String name = other.getName().getString();
                Compat.disconnect(mc, "DebrisBot: " + name + " came within " + Config.logoutRadius + " blocks");
                return;
            }
        }
    }
}
