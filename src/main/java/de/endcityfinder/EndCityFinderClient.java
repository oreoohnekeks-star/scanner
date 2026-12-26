package de.endcityfinder;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class EndCityFinderClient implements ClientModInitializer {
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    private final EndCityScanner scanner = new EndCityScanner();
    private KeyMapping toggleKey;
    private boolean visible = true;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.endcityfinder.toggle", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_J, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                visible = !visible;
            }
            scanner.tick(client);
        });

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("endcityfinder", "overlay"),
                (graphics, deltaTracker) -> render(graphics));
    }

    private void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (!visible || player == null || client.options.hideGui
                || client.getDebugOverlay().showDebugScreen()
                || player.level().dimension() != Level.END) {
            return;
        }

        List<String> lines = new ArrayList<>();
        BlockPos own = player.blockPosition();
        lines.add("Du: X " + own.getX() + "  Y " + own.getY() + "  Z " + own.getZ());

        if (client.getSingleplayerServer() == null) {
            lines.add("End-Cities: nur im Einzelspieler verfügbar");
        } else {
            lines.add(scanner.isScanning()
                    ? "End-Cities (5000 Blöcke) - Suche " + scanner.progress() + "%"
                    : "End-Cities (5000 Blöcke):");

            List<BlockPos> cities = scanner.nearest(player.getX(), player.getZ(), 10);
            if (cities.isEmpty() && !scanner.isScanning()) {
                lines.add("Keine End-City gefunden");
            }
            for (int i = 0; i < cities.size(); i++) {
                BlockPos city = cities.get(i);
                double dx = city.getX() + 0.5 - player.getX();
                double dz = city.getZ() + 0.5 - player.getZ();
                // Winkel zur Stadt relativ zur Blickrichtung
                float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float relative = Mth.wrapDegrees(target - player.getYRot());
                String arrow = ARROWS[Math.floorMod(Math.round(relative / 45.0f), 8)];
                lines.add((i + 1) + ". X " + city.getX() + "  Z " + city.getZ()
                        + "  (" + Math.round(Math.sqrt(dx * dx + dz * dz)) + " Blöcke) " + arrow);
            }
        }

        int width = 0;
        for (String line : lines) {
            width = Math.max(width, client.font.width(line));
        }
        graphics.fill(2, 2, width + 10, 8 + lines.size() * 10, 0x90000000);
        for (int i = 0; i < lines.size(); i++) {
            int color = i == 0 ? 0xFFFFFF55 : 0xFFFFFFFF;
            graphics.drawString(client.font, lines.get(i), 6, 6 + i * 10, color, true);
        }
    }
}
