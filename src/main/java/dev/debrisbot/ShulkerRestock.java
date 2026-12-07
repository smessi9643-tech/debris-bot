package dev.debrisbot;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * When you have fewer than N totems (default 5) this:
 *   1. takes a shulker box that contains totems out of your inventory and places it next to you,
 *   2. opens it, dumps your netherrack into it (and throws away any leftover netherrack if your
 *      inventory is still too full) to make room, then takes totems out,
 *   3. breaks the shulker and picks it back up.
 * The miner is paused while this runs. Auto-totem then puts a fresh totem in your offhand.
 */
final class ShulkerRestock {
    private ShulkerRestock() {}

    private enum S { IDLE, PLACE, OPEN, DEPOSIT, THROW, TAKE, CLOSE, BREAK, PICKUP }

    private record Click(int slot, int button, ClickType type) {}

    private static final int TAKE_TOTEMS = 12;
    private static final int CLICKS_PER_TICK = 3;

    private static S state = S.IDLE;
    private static BlockPos pos;
    private static int hotbar;
    private static int timer;
    private static int cooldown;
    private static int settle;
    private static int taken;
    private static boolean phaseBuilt;
    private static boolean warned;
    private static boolean walking;
    private static final Deque<Click> queue = new ArrayDeque<>();

    static boolean busy() {
        return state != S.IDLE;
    }

    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || mc.gameMode == null || p.isDeadOrDying()) {
            state = S.IDLE;
            queue.clear();
            return;
        }
        switch (state) {
            case IDLE -> idle(mc, p, level);
            case PLACE -> place(mc, p, level);
            case OPEN -> open(mc, p, level);
            case DEPOSIT -> deposit(mc, p);
            case THROW -> throwJunk(mc, p);
            case TAKE -> take(mc, p);
            case CLOSE -> {
                p.closeContainer();
                state = S.BREAK;
                timer = 0;
            }
            case BREAK -> breakBox(mc, p, level);
            case PICKUP -> pickup(mc, p, level);
        }
    }

    // ------------------------------------------------------------------ states

    private static void idle(Minecraft mc, LocalPlayer p, ClientLevel level) {
        if (!Config.autoRestock) return;
        if (cooldown > 0) {
            cooldown--;
