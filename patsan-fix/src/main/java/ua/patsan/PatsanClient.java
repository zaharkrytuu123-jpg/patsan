package ua.patsan;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public class PatsanClient implements ClientModInitializer {
    /** Игровое время для панели: 0 тиков = 06:00. */
    static String clock(long gameTime) {
        long t = Math.floorMod(gameTime, 24000L);
        int h = (int) ((t / 1000 + 6) % 24), m = (int) (t % 1000 * 60 / 1000);
        return String.format("%02d:%02d", h, m);
    }

    @Override
    public void onInitializeClient() {
        var phoneKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(
            new net.minecraft.client.KeyMapping("key.patsan.phone", org.lwjgl.glfw.GLFW.GLFW_KEY_M, net.minecraft.client.KeyMapping.Category.MISC));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (phoneKey.consumeClick())
                if (mc.player != null && mc.screen == null) net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new PhonePacket());
        });

        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(UiPacket.TYPE, (payload, ctx) -> {
            var mc = Minecraft.getInstance();
            mc.setScreen(payload.style() < 0 ? null : new UiScreen(payload));
        });

        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            for (int i = 0; i < Menus.LOOT.length; i++)
                if (stack.is(Menus.LOOT[i])) lines.add(Component.literal("Ломбард: " + Menus.PRICES[i] + " ₽"));
            var extra = new net.minecraft.world.item.Item[]{PatsanMod.WIRE, PatsanMod.MASK, PatsanMod.MASK_GP, PatsanMod.MASK_PMK, PatsanMod.MASK_RARE};
            int[] cost = {25, 150, 200, 350, 900};
            for (int i = 0; i < extra.length; i++)
                if (stack.is(extra[i])) lines.add(Component.literal("Ломбард: " + cost[i] + " ₽"));
        });

        // Панель денег в левом верхнем углу.
        HudElementRegistry.addLast(PatsanMod.id("money"), (g, delta) -> {
            var mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.options.hideGui) return;
            long now = mc.level.getGameTime();
            int money = mc.player.getAttachedOrElse(PatsanMod.MONEY, 200);
            int debt = mc.player.getAttachedOrElse(PatsanMod.DEBT, 0);
            long due = mc.player.getAttachedOrElse(PatsanMod.DUE, 0L);
            int home = mc.player.getAttachedOrElse(Extra.HOME, 0);
            int rows = 3 + (debt > 0 ? 1 : 0) + (home > 0 ? 1 : 0);
            int x = 6, y = 6, w = 150, h = 8 + rows * 11 + 4;
            g.fill(x, y, x + w, y + h, 0xCC10151C);
            g.renderOutline(x, y, w, h, 0xFF3B4A63);
            int ty = y + 6;
            g.drawString(mc.font, "Район", x + 6, ty, 0xFFFFD54F);
            String day = "День " + (now / 24000 + 1) + " · " + clock(now);
            g.drawString(mc.font, day, x + w - 6 - mc.font.width(day), ty, 0xFF9CA3AF);
            ty += 12;
            g.drawString(mc.font, "Баланс:", x + 6, ty, 0xFF9CA3AF);
            String m = PatsanMod.fmt(money) + " ₽";
            g.drawString(mc.font, m, x + w - 6 - mc.font.width(m), ty, 0xFF6EE7B7);
            ty += 11;
            String dl = PatsanMod.fmt(debt) + " ₽";
            g.drawString(mc.font, "Долг:", x + 6, ty, 0xFF9CA3AF);
            g.drawString(mc.font, dl, x + w - 6 - mc.font.width(dl), ty, debt > 0 ? 0xFFF87171 : 0xFF6B7280);
            if (debt > 0) {
                ty += 11;
                long left = Math.max(0, due - now) / 20;
                String t = left == 0 ? "Просрочено!" : String.format("%d:%02d", left / 60, left % 60);
                g.drawString(mc.font, "Вернуть через:", x + 6, ty, 0xFF9CA3AF);
                g.drawString(mc.font, t, x + w - 6 - mc.font.width(t), ty, left == 0 ? 0xFFF87171 : 0xFFFACC15);
            }
            if (home > 0) {
                ty += 11;
                g.drawString(mc.font, "Квартира: " + (1 + 2 * (home - 1)) + " этаж", x + 6, ty, 0xFF93C5FD);
            }
        });
    }
}
