package dev.astral;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class AstralClient implements ClientModInitializer {
    static final BaseFinderCore CORE = new BaseFinderCore();
    private static final int RADIUS = 8;

    private ClientLevel lastLevel;
    private int cursor;

    /** Single-player only: our own integrated server, not opened to LAN. */
    static boolean isLocalWorld(Minecraft mc) {
        return mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null
                && !mc.getSingleplayerServer().isPublished();
    }

    @Override
    public void onInitializeClient() {
        KeyMapping menu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.astral.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("astral", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.consumeClick()) mc.setScreen(new BaseFinderScreen());
            if (mc.level != lastLevel) {
                lastLevel = mc.level;
                CORE.clear();
                cursor = 0;
            }
            if (mc.level == null || mc.player == null || !isLocalWorld(mc)) return;
            scanNext(mc);
            draw(mc);
        });
    }

    /** One chunk per tick, cycling around the player, to avoid stutter. */
    private void scanNext(Minecraft mc) {
        int side = RADIUS * 2 + 1;
        int i = cursor++ % (side * side);
        int cx = mc.player.chunkPosition().x + i % side - RADIUS;
        int cz = mc.player.chunkPosition().z + i / side - RADIUS;
        ClientLevel level = mc.level;
        if (!level.hasChunk(cx, cz)) return;
        LevelChunk chunk = level.getChunk(cx, cz);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        CORE.scan(new BaseFinderCore.ChunkView() {
            public int chunkX() { return cx; }
            public int chunkZ() { return cz; }
            public int minY() { return level.getMinY(); }
            public int maxY() { return level.getMaxY() + 1; }
            public String blockId(int x, int y, int z) {
                pos.set(cx * 16 + x, y, cz * 16 + z);
                return BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(pos).getBlock()).toString();
            }
        }, true);
    }

    private void draw(Minecraft mc) {
        var hits = CORE.hits(mc.player.getX(), mc.player.getZ(), true);
        double y = Math.floor(mc.player.getY());
        float width = CORE.settings.thickness;
        try (var ignored = mc.collectPerTickGizmos()) {
            for (var hit : hits.subList(0, Math.min(32, hits.size()))) {
                int color = CORE.settings.argb(hit.level());
                double x0 = hit.pos().x() * 16, z0 = hit.pos().z() * 16;
                double x1 = x0 + 16, z1 = z0 + 16;
                double[][] corners = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
                for (int i = 0; i < 4; i++) {
                    double[] a = corners[i], b = corners[(i + 1) % 4];
                    Gizmos.line(new Vec3(a[0], y, a[1]), new Vec3(b[0], y, b[1]), color, width)
                            .setAlwaysOnTop();
                    Gizmos.line(new Vec3(a[0], y - 8, a[1]), new Vec3(a[0], y + 8, a[1]), color, width)
                            .setAlwaysOnTop();
                }
                Gizmos.billboardText(hit.label(), new Vec3(x0 + 8, y + 3, z0 + 8),
                        TextGizmo.Style.forColorAndCentered(0xFF000000 | hit.level().rgb))
                        .setAlwaysOnTop();
            }
        }
    }
}
