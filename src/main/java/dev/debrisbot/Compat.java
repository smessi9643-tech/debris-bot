package dev.debrisbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;

/**
 * Calls most likely to differ between Minecraft versions. If a compile error
 * points at a name here, this is the only place you should need to change.
 */
final class Compat {
    private Compat() {}

    static long window(Minecraft mc) {
        return mc.getWindow().handle();
    }

    /** Swap player-inventory slot (0-8 hotbar, 9-35 main) with the offhand (SWAP click, button 40). */
    static void swapWithOffhand(Minecraft mc, LocalPlayer p, int invIndex) {
        int menuSlot = invIndex < 9 ? invIndex + 36 : invIndex;
        mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, menuSlot, 40, ClickType.SWAP, p);
    }

    static int selectedSlot(LocalPlayer p) {
        return p.getInventory().getSelectedSlot();
    }

    static void selectSlot(LocalPlayer p, int slot) {
        p.getInventory().setSelectedSlot(slot);
    }

    static void chat(LocalPlayer p, String msg) {
        p.displayClientMessage(Component.literal("[DebrisBot] " + msg), false);
    }

    /** Leave the current server and show the reason on the disconnect screen. */
    static void disconnect(Minecraft mc, String reason) {
        if (mc.getConnection() != null) {
            mc.getConnection().getConnection().disconnect(Component.literal(reason));
        }
    }
}
