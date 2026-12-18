package ua.patsan;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Единый экран мода: банк, магазины, ломбард (список карточек) и телефон (сетка приложений). */
final class UiScreen extends Screen {
    private static final int[] TILE = {0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFFEF4444, 0xFF8B5CF6, 0xFF06B6D4,
        0xFFEC4899, 0xFF84CC16, 0xFFF97316, 0xFF14B8A6, 0xFF6366F1, 0xFFA855F7};

    private final UiPacket d;
    private final List<ItemStack> icons = new ArrayList<>();
    private final List<Integer> shown = new ArrayList<>();
    private int backIndex = -1, page, px, py, pw, ph, cardsX, cardW, perPage;
    private static final int CARD_H = 36, LEFT_W = 118;

    UiScreen(UiPacket d) {
        super(Component.literal(d.title()));
        this.d = d;
        for (int i = 0; i < d.cards().size(); i++) {
            var c = d.cards().get(i);
            icons.add(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(c.icon()))));
            if (c.name().equals("Назад")) backIndex = i; else shown.add(i);
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    private void click(int index) {
        try { ClientPlayNetworking.send(new UiClick(d.token(), index)); } catch (RuntimeException ignored) {}
    }

    @Override
    public void removed() { click(-1); }

    @Override
    protected void init() {
        if (d.style() == 1) initPhone(); else initList();
    }

    private void initPhone() {
        pw = 156; ph = Math.min(height - 10, 280);
        px = (width - pw) / 2; py = (height - ph) / 2;
        int cellW = (pw - 16) / 3, cellH = 54;
        for (int n = 0; n < shown.size(); n++) {
            int idx = shown.get(n);
            int x = px + 8 + (n % 3) * cellW, y = py + 34 + (n / 3) * cellH;
            Button b = Button.builder(Component.empty(), btn -> click(idx)).bounds(x, y, cellW, cellH - 2).build();
            b.setAlpha(0f);
            addRenderableWidget(b);
        }
    }

    private void initList() {
        pw = Math.min(width - 16, 400); ph = Math.min(height - 16, 230);
        px = (width - pw) / 2; py = (height - ph) / 2;
        cardsX = px + LEFT_W + 8; cardW = pw - LEFT_W - 16;
        perPage = Math.max(1, (ph - 60) / (CARD_H + 4));
        int pages = Math.max(1, (shown.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        addRenderableWidget(Button.builder(Component.literal("Закрыть"), b -> onClose()).bounds(px + pw - 64, py + 5, 58, 16).build());
        for (int n = 0; n < perPage; n++) {
            int pos = page * perPage + n;
            if (pos >= shown.size()) break;
            int idx = shown.get(pos);
            int y = py + 26 + n * (CARD_H + 4);
            addRenderableWidget(Button.builder(Component.literal(d.cards().get(idx).label()), b -> click(idx))
                .bounds(cardsX + cardW - 64, y + (CARD_H - 20) / 2, 58, 20).build());
        }
        if (backIndex >= 0)
            addRenderableWidget(Button.builder(Component.literal("Назад"), b -> click(backIndex)).bounds(px + 8, py + ph - 26, 100, 18).build());
        if (pages > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> { page--; rebuildWidgets(); }).bounds(cardsX, py + ph - 26, 24, 18).build()).active = page > 0;
            addRenderableWidget(Button.builder(Component.literal(">"), b -> { page++; rebuildWidgets(); }).bounds(cardsX + 54, py + ph - 26, 24, 18).build()).active = page < pages - 1;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g, mx, my, delta);
        if (d.style() == 1) drawPhone(g); else drawList(g);
    }

    private void drawPhone(GuiGraphics g) {
        g.fill(px - 3, py - 3, px + pw + 3, py + ph + 3, 0xFF05070A);
        g.fill(px, py, px + pw, py + ph, 0xFF111827);
        g.renderOutline(px - 3, py - 3, pw + 6, ph + 6, 0xFF4B5563);
        g.fill(px + pw / 2 - 18, py + 3, px + pw / 2 + 18, py + 8, 0xFF05070A);
        var mc = net.minecraft.client.Minecraft.getInstance();
        long t = mc.level == null ? 0 : mc.level.getGameTime();
        String clock = PatsanClient.clock(t);
        g.drawString(font, clock, px + 10, py + 12, 0xFFE5E7EB);
        g.drawString(font, "Сеть  100%", px + pw - 10 - font.width("Сеть  100%"), py + 12, 0xFF9CA3AF);
        g.fill(px + 8, py + 26, px + pw - 8, py + 27, 0xFF1F2937);
        int cellW = (pw - 16) / 3, cellH = 54;
        for (int n = 0; n < shown.size(); n++) {
            int idx = shown.get(n);
            int x = px + 8 + (n % 3) * cellW, y = py + 34 + (n / 3) * cellH;
            int cx = x + cellW / 2;
            g.fill(cx - 15, y + 2, cx + 15, y + 32, TILE[n % TILE.length]);
            g.renderOutline(cx - 15, y + 2, 30, 30, 0x66FFFFFF);
            g.renderItem(icons.get(idx), cx - 8, y + 9);
            String label = font.plainSubstrByWidth(d.cards().get(idx).name(), cellW - 2);
            g.drawCenteredString(font, label, cx, y + 36, 0xFFE5E7EB);
        }
        g.fill(px + pw / 2 - 24, py + ph - 8, px + pw / 2 + 24, py + ph - 6, 0xFF6B7280);
    }

    private void drawList(GuiGraphics g) {
        g.fill(px, py, px + pw, py + ph, 0xF0141B26);
        g.renderOutline(px, py, pw, ph, 0xFF3B4A63);
        g.drawString(font, d.title(), px + 8, py + 9, 0xFFFFD54F);
        // левая колонка
        g.fill(px + 8, py + 26, px + LEFT_W, py + ph - 32, 0xFF1C2635);
        int y = py + 32;
        for (String line : d.lines()) {
            int color = line.startsWith("Баланс") ? 0xFF6EE7B7 : line.startsWith("Долг") ? 0xFFF87171 : line.startsWith("Менеджер") ? 0xFFFFD54F : 0xFFCBD5E1;
            for (var part : font.split(Component.literal(line), LEFT_W - 22)) {
                g.drawString(font, part, px + 14, y, color);
                y += 11;
            }
            y += 3;
        }
        // карточки
        for (int n = 0; n < perPage; n++) {
            int pos = page * perPage + n;
            if (pos >= shown.size()) break;
            int idx = shown.get(pos);
            var c = d.cards().get(idx);
            int cy = py + 26 + n * (CARD_H + 4);
            g.fill(cardsX, cy, cardsX + cardW, cy + CARD_H, 0xFF1C2635);
            g.renderOutline(cardsX, cy, cardW, CARD_H, 0xFF3B4A63);
            g.renderItem(icons.get(idx), cardsX + 6, cy + 10);
            g.drawString(font, font.plainSubstrByWidth(c.name(), cardW - 100), cardsX + 28, cy + 5, 0xFFFFD54F);
            int ly = cy + 16;
            for (var part : font.split(Component.literal(c.info()), cardW - 100)) {
                if (ly > cy + CARD_H - 9) break;
                g.drawString(font, part, cardsX + 28, ly, 0xFFCBD5E1);
                ly += 10;
            }
        }
        int pages = Math.max(1, (shown.size() + perPage - 1) / perPage);
        if (pages > 1) g.drawString(font, (page + 1) + "/" + pages, cardsX + 32, py + ph - 21, 0xFF9CA3AF);
    }
}
