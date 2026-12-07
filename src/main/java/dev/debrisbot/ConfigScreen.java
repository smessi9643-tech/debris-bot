
package dev.debrisbot;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The screen opened from Mod Menu. Every button is an instant ON/OFF toggle. */
final class ConfigScreen extends Screen {
    private final Screen parent;

    ConfigScreen(Screen parent) {
        super(Component.literal("Debris Bot"));
        this.parent = parent;
    }

    private static Component label(String name, boolean on) {
        return Component.literal(name + ": " + (on ? "ON" : "OFF"));
    }

    private Button toggle(int x, int y, int w, String name,
            BooleanSupplier get, Consumer<Boolean> set, boolean needsWorld) {
        Button btn = Button.builder(label(name, get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            b.setMessage(label(name, get.getAsBoolean()));
        }).bounds(x, y, w, 20).build();

        if (needsWorld) {
            btn.active = this.minecraft != null && this.minecraft.level != null;
        }
        return this.addRenderableWidget(btn);
    }

    @Override
    protected void init() {
        int w = 150;
        int gap = 24;
        int left = this.width / 2 - w - 5;
        int right = this.width / 2 + 5;
        int y0 = this.height / 6 + 14;

        // ---- left column
        int y = y0;
        toggle(left, y, w, "Auto-Mine Debris",
                () -> DebrisBot.MINER.enabled,
                v -> DebrisBot.MINER.setEnabled(this.minecraft, v), true);
        y += gap;

        toggle(left, y, w, "Freecam",
                () -> Freecam.active,
                v -> Freecam.toggle(this.minecraft), true);
        y += gap;

        toggle(left, y, w, "Auto-Totem",
                () -> Config.autoTotem, v -> Config.autoTotem = v, false);
        y += gap;

        toggle(left, y, w, "Shulker Restock",
                () -> Config.autoRestock, v -> Config.autoRestock = v, false);
        y += gap;

        this.addRenderableWidget(Button.builder(
                Component.literal("Restock Below: " + Config.restockBelow + " totems"), b -> {
            Config.restockBelow = Config.restockBelow >= 10 ? 2 : Config.restockBelow + 1;
            b.setMessage(Component.literal("Restock Below: " + Config.restockBelow + " totems"));
        }).bounds(left, y, w, 20).build());

        // ---- right column
        y = y0;
        toggle(right, y, w, "Allow Lava",
                () -> Config.allowLava, v -> Config.allowLava = v, false);
        y += gap;

        toggle(right, y, w, "Log Off If Player Near",
                () -> Config.autoLogout, v -> Config.autoLogout = v, false);
        y += gap;

        this.addRenderableWidget(Button.builder(
                Component.literal("Log-Off Radius: " + Config.logoutRadius), b -> {
            int r = Config.logoutRadius + 5;
            if (r > 60) r = 10;
            Config.logoutRadius = r;
            b.setMessage(Component.literal("Log-Off Radius: " + r));
        }).bounds(right, y, w, 20).build());
        y += gap;

        toggle(right, y, w, "Debris Outlines",
                () -> Config.esp, v -> Config.esp = v, false);
        y += gap;

        this.addRenderableWidget(Button.builder(
                Component.literal("Done"), b -> this.onClose())
                .bounds(this.width / 2 - 75, y0 + gap * 5, 150, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        this.renderBackground(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(this.font, this.title,
                this.width / 2, 20, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }
}
