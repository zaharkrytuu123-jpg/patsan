package ua.patsan;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;

public class PatsanClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HudElementRegistry.addLast(PatsanMod.id("money"), (g, delta) -> {
            var mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;
            String text = "Гроші: " + mc.player.getAttachedOrElse(PatsanMod.MONEY, 200);
            int x = g.guiWidth() - mc.font.width(text) - 6, y = g.guiHeight() - 14;
            g.drawString(mc.font, text, x, y, 0xFFFFD54F);
        });
    }
}
