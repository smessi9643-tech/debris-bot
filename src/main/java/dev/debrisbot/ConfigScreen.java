package dev.debrisbot;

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

    @Override
    protected void init() {
        int w = 220;
        int h = 20;
        int x = this.width / 2 - w / 2;
        int y = this.height / 6 + 20;
        int gap = 24;

        // Miner (needs to be in a world)
        Button miner = Button.builder(label("Auto-Mine Ancient Debris", DebrisBot.MINER.enabled), b -> {
            DebrisBot.MINER.setEnabled(this.minecraft, !DebrisBot.MINER.enabled);
            b.setMessage(label("Auto-Mine Ancient Debris", DebrisBot.MINER.enabled));
        }).bounds(x, y, w, h).build();
        miner.active = this.minecraft != null && this.minecraft.level != null;
        this.addRenderableWidget(miner);
        y += gap;

        this.addRenderableWidget(Button.builder(label("Auto-Totem", Config.autoTotem), b -> {
            Config.autoTotem = !Config.autoTotem;
            b.setMessage(label("Auto-Totem", Config.autoTotem));
        }).bounds(x, y, w, h).build());
        y += gap;

        this.addRenderableWidget(Button.builder(label("Log Off If Player Near", Config.autoLogout), b -> {
            Config.autoLogout = !Config.autoLogout;
            b.setMessage(label("Log Off If Player Near", Config.autoLogout));
        }).bounds(x, y, w, h).build());
        y += gap;

        this.addRenderableWidget(Button.builder(Component.literal("Log-Off Radius: " + Config.logoutRadius + " blocks"), b -> {
            int r = Config.logoutRadius + 5;
            if (r > 60) r = 10;
            Config.logoutRadius = r;
            b.setMessage(Component.literal("Log-Off Radius: " + r + " blocks"));
        }).bounds(x, y, w, h).build());
        y += gap;

        this.addRenderableWidget(Button.builder(label("Debris Outlines (ESP)", Config.esp), b -> {
            Config.esp = !Config.esp;
            b.setMessage(label("Debris Outlines (ESP)", Config.esp));
        }).bounds(x, y, w, h).build());
        y += gap;

        this.addRenderableWidget(Button.builder(label("Tracers", Config.tracers), b -> {
            Config.tracers = !Config.tracers;
            b.setMessage(label("Tracers", Config.tracers));
        }).bounds(x, y, w, h).build());
        y += gap + 10;

        this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose())
                .bounds(x, y, w, h).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 6 - 4, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        Config.save();
        this.minecraft.setScreen(this.parent);
    }
}
