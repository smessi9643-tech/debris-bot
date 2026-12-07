package dev.debrisbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Fully automatic: keeps a totem of undying in your offhand. The tick after one pops
 * (offhand empty), the next totem from your inventory is swapped in. No key needed.
 */
final class AutoTotem {
    private int cooldown = 0;
    private boolean warnedEmpty = false;

    void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (!Config.autoTotem || p == null || mc.gameMode == null || p.isDeadOrDying()) return;
        if (p.containerMenu != p.inventoryMenu) return;

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
            warnedEmpty = false;
            return;
        }

        int slot = findTotem(p);
        if (slot < 0) {
            if (!warnedEmpty) {
                Compat.chat(p, "Out of totems!");
                warnedEmpty = true;
            }
            return;
        }

        Compat.swapWithOffhand(mc, p, slot);
        cooldown = 2;
    }

    private static int findTotem(LocalPlayer p) {
        for (int i = 9; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.TOTEM_OF_UNDYING)) return i;
        }
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.TOTEM_OF_UNDYING)) return i;
        }
        return -1;
    }
}
