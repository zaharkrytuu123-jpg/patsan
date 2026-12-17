package ua.patsan;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;

public class PatsanClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            for (int i = 0; i < Menus.LOOT.length; i++)
                if (stack.is(Menus.LOOT[i])) lines.add(net.minecraft.network.chat.Component.literal("Ломбард: " + Menus.PRICES[i] + "$"));
            var extra = new net.minecraft.world.item.Item[]{PatsanMod.WIRE, PatsanMod.MASK, PatsanMod.MASK_GP, PatsanMod.MASK_PMK, PatsanMod.MASK_RARE};
            int[] cost = {25, 150, 200, 350, 900};
            for (int i = 0; i < extra.length; i++)
                if (stack.is(extra[i])) lines.add(net.minecraft.network.chat.Component.literal("Ломбард: " + cost[i] + "$"));
        });
        HudElementRegistry.addLast(PatsanMod.id("money"), (g, delta) -> {
            var mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;
            String text = "Гроші: " + mc.player.getAttachedOrElse(PatsanMod.MONEY, 200);
            int x = g.guiWidth() - mc.font.width(text) - 6, y = g.guiHeight() - 14;
            g.drawString(mc.font, text, x, y, 0xFFFFD54F);
        });
    }
}
