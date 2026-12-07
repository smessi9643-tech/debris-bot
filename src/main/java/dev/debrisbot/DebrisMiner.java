package dev.debrisbot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Walks to the nearest ancient debris (from DebrisTracker) by digging a 1x2 tunnel
 * (flat, or a one-block staircase when the heights differ), mines it, then picks the next.
 * With nothing in range it strip-mines forward.
 *
 * Safety: never breaks a block that touches lava, never steps onto a floor with lava/void
 * below, and pauses under 4 hearts.
 */
final class DebrisMiner {
    static final double REACH = 4.5;
    static final float PAUSE_BELOW_HEALTH = 8.0f;
    static final boolean STRIP_MINE_WHEN_NOTHING_FOUND = true;

    boolean enabled = false;

    private BlockPos target = null;
    private final Set<BlockPos> ignored = new HashSet<>();
    private int scanCooldown = 0;
    private Direction stripDir = null;
    private boolean holdingKeys = false;
    private int mined = 0;

    private Vec3 lastPos = Vec3.ZERO;
    private int stuckTicks = 0;

    /** For the ESP: the block currently being hunted. */
    BlockPos target() {
        return enabled ? target : null;
    }

    void setEnabled(Minecraft mc, boolean on) {
        enabled = on;
        releaseKeys(mc);
        target = null;
        stripDir = null;
        stuckTicks = 0;
        scanCooldown = 0;
        if (on) ignored.clear();
        if (mc.player != null) {
            Compat.chat(mc.player, on ? "Miner ON" : "Miner OFF (" + mined + " debris mined)");
        }
    }

    void reset(Minecraft mc) {
        enabled = false;
        target = null;
        stripDir = null;
        ignored.clear();
        releaseKeys(mc);
    }

    void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (!enabled) return;
        if (p == null || level == null || mc.gameMode == null || p.isDeadOrDying() || mc.screen != null) {
            releaseKeys(mc);
            return;
        }
        if (p.getHealth() < PAUSE_BELOW_HEALTH) {
            releaseKeys(mc);
            return;
        }

        if (target != null && !level.getBlockState(target).is(Blocks.ANCIENT_DEBRIS)) {
            mined++;
            target = null;
            stuckTicks = 0;
        }

        if (target == null && --scanCooldown <= 0) {
            scanCooldown = 20;
            target = DebrisTracker.nearest(p, ignored);
            if (target != null) {
                Compat.chat(p, "Tracking debris at " + target.getX() + " " + target.getY() + " " + target.getZ());
                stripDir = null;
            }
        }

        if (target != null) {
            workTowardTarget(mc, p, level);
        } else if (STRIP_MINE_WHEN_NOTHING_FOUND) {
            stripMine(mc, p, level);
        } else {
            releaseKeys(mc);
        }
    }

    // -------------------------------------------------------------- navigation

    private void workTowardTarget(Minecraft mc, LocalPlayer p, ClientLevel level) {
        Vec3 eye = p.getEyePosition();
        Vec3 center = Vec3.atCenterOf(target);

        if (eye.distanceTo(center) <= REACH) {
            BlockPos blocker = firstSolidOnLine(level, eye, center);
            BlockPos toMine = blocker != null ? blocker : target;
            if (hazard(level, toMine)) {
                giveUpTarget(p, "lava next to the path");
                return;
            }
            releaseMovement(mc);
            mine(mc, p, toMine);
            return;
        }

        BlockPos feet = p.blockPosition();
        int dx = target.getX() - feet.getX();
        int dz = target.getZ() - feet.getZ();
        int dy = target.getY() - feet.getY();

        Direction dir;
        if (Math.abs(dx) >= Math.abs(dz) && dx != 0) dir = dx > 0 ? Direction.EAST : Direction.WEST;
        else if (dz != 0) dir = dz > 0 ? Direction.SOUTH : Direction.NORTH;
        else dir = p.getDirection();

        int dyStep = dy >= 2 ? 1 : (dy <= -2 ? -1 : 0);

        if (!step(mc, p, level, dir, dyStep)) {
            giveUpTarget(p, "unsafe path");
            return;
        }
        checkStuck(p);
        if (stuckTicks > 80) giveUpTarget(p, "got stuck");
    }

    private void stripMine(Minecraft mc, LocalPlayer p, ClientLevel level) {
        if (stripDir == null) stripDir = p.getDirection();
        if (!step(mc, p, level, stripDir, 0)) {
            stripDir = stripDir.getClockWise();
            releaseKeys(mc);
        }
        checkStuck(p);
        if (stuckTicks > 80) {
            stripDir = stripDir.getClockWise();
            stuckTicks = 0;
        }
    }

    /** @return false if the step is unsafe and should be abandoned. */
    private boolean step(Minecraft mc, LocalPlayer p, ClientLevel level, Direction d, int dyStep) {
        BlockPos feet = p.blockPosition();
        BlockPos n = feet.relative(d);

        List<BlockPos> cells = new ArrayList<>(3);
        BlockPos feetNext;
        if (dyStep > 0) {
            cells.add(feet.above(2));
            cells.add(n.above(1));
            cells.add(n.above(2));
            feetNext = n.above(1);
        } else if (dyStep < 0) {
            cells.add(n);
            cells.add(n.above(1));
            cells.add(n.below(1));
            feetNext = n.below(1);
        } else {
            cells.add(n);
            cells.add(n.above(1));
            feetNext = n;
        }

        for (BlockPos c : cells) {
            BlockState st = level.getBlockState(c);
            if (!level.getFluidState(c).isEmpty()) {
                releaseKeys(mc);
                return false;
            }
            if (st.isAir()) continue;
            if (st.getDestroySpeed(level, c) < 0 || hazard(level, c)) {
                releaseKeys(mc);
                return false;
            }
            releaseMovement(mc);
            mine(mc, p, c);
            return true;
        }

        if (!safeFloor(level, feetNext)) {
            releaseKeys(mc);
            return false;
        }

        Vec3 aimAt = Vec3.atCenterOf(feetNext).add(0, 0.5, 0);
        aim(p, aimAt, true);
        mc.options.keyUp.setDown(true);
        mc.options.keyJump.setDown(dyStep > 0);
        holdingKeys = true;
        return true;
    }

    private void checkStuck(LocalPlayer p) {
        Vec3 now = p.position();
        if (now.distanceToSqr(lastPos) < 0.0004) stuckTicks++;
        else stuckTicks = 0;
        lastPos = now;
    }

    private void giveUpTarget(LocalPlayer p, String why) {
        if (target != null) {
            Compat.chat(p, "Skipping debris at " + target.getX() + " " + target.getY() + " " + target.getZ() + " (" + why + ")");
            ignored.add(target);
        }
        target = null;
        stuckTicks = 0;
        scanCooldown = 0;
    }

    // ------------------------------------------------------------------ safety

    private boolean hazard(ClientLevel level, BlockPos pos) {
        if (level.getFluidState(pos).is(FluidTags.LAVA)) return true;
        for (Direction dir : Direction.values()) {
            if (level.getFluidState(pos.relative(dir)).is(FluidTags.LAVA)) return true;
        }
        return false;
    }

    private boolean safeFloor(ClientLevel level, BlockPos feetPos) {
        for (int k = 1; k <= 3; k++) {
            BlockPos b = feetPos.below(k);
            if (level.getFluidState(b).is(FluidTags.LAVA)) return false;
            if (!level.getBlockState(b).isAir()) return true;
        }
        return false;
    }

    private BlockPos firstSolidOnLine(ClientLevel level, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double len = delta.length();
        int steps = Math.max(1, (int) Math.ceil(len / 0.25));
        BlockPos last = null;
        for (int i = 0; i <= steps; i++) {
            Vec3 pt = from.add(delta.scale(i / (double) steps));
            BlockPos bp = BlockPos.containing(pt);
            if (bp.equals(last)) continue;
            last = bp;
            if (bp.equals(target)) return null;
            BlockState st = level.getBlockState(bp);
            if (!st.isAir() && level.getFluidState(bp).isEmpty()) return bp;
        }
        return null;
    }

    // ----------------------------------------------------------------- actions

    private void mine(Minecraft mc, LocalPlayer p, BlockPos pos) {
        Vec3 c = Vec3.atCenterOf(pos);
        aim(p, c, false);
        equipBestTool(p, mc.level.getBlockState(pos));
        Vec3 eye = p.getEyePosition();
        Direction face = Direction.getApproximateNearest(eye.x - c.x, eye.y - c.y, eye.z - c.z);
        mc.gameMode.continueDestroyBlock(pos, face);
        p.swing(InteractionHand.MAIN_HAND);
    }

    private void equipBestTool(LocalPlayer p, BlockState state) {
        int best = -1;
        float bestSpeed = 1.0f;
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            float sp = s.getDestroySpeed(state);
            if (sp > bestSpeed) {
                bestSpeed = sp;
                best = i;
            }
        }
        if (best >= 0 && Compat.selectedSlot(p) != best) Compat.selectSlot(p, best);
    }

    private void aim(LocalPlayer p, Vec3 at, boolean horizontalOnly) {
        Vec3 eye = p.getEyePosition();
        double dx = at.x - eye.x;
        double dy = at.y - eye.y;
        double dz = at.z - eye.z;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = horizontalOnly ? 0f : (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.setYRot(yaw);
        p.setXRot(pitch);
    }

    private void releaseMovement(Minecraft mc) {
        if (holdingKeys) {
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
            holdingKeys = false;
        }
    }

    void releaseKeys(Minecraft mc) {
        releaseMovement(mc);
    }
}
