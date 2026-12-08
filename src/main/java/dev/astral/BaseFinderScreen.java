package dev.astral;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class BaseFinderScreen extends Screen {
    public BaseFinderScreen() {
        super(Component.literal("Astral - Base Finder"));
    }

    @Override
    protected void init() {
        var s = AstralClient.CORE.settings;
        String state = AstralClient.isLocalWorld(minecraft) ? "" : " (single-player only)";
        row(0, "Base Finder: " + (s.enabled ? "ON" : "OFF") + state, () -> s.enabled = !s.enabled);
        row(1, "Sensitivity: " + s.sensitivity,
                () -> s.sensitivity = s.sensitivity >= 3 ? 0.25 : s.sensitivity + 0.25);
        row(2, "Opacity: " + Math.round(s.opacity * 100) + "%",
                () -> s.opacity = s.opacity >= 1f ? 0.2f : Math.min(1f, s.opacity + 0.2f));
        row(3, "Border thickness: " + s.thickness,
                () -> s.thickness = s.thickness >= 6f ? 1f : s.thickness + 1f);
        row(4, "Mark / unmark this chunk", () -> AstralClient.CORE.toggleMark(here()));
        row(5, "Dismiss this chunk", () -> AstralClient.CORE.dismiss(here()));
        row(6, "Restore dismissed chunks", AstralClient.CORE::restoreDismissed);
        row(7, "Done", this::onClose);
    }

    private BaseFinderCore.Pos here() {
        var p = minecraft.player.chunkPosition();
        return new BaseFinderCore.Pos(p.x, p.z);
    }

    private void row(int index, String text, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> {
            action.run();
            if (minecraft.screen == this) rebuildWidgets();
        }).bounds(width / 2 - 110, height / 2 - 96 + index * 24, 220, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
