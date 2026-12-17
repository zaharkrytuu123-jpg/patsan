package ua.patsan;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

final class Menus {
    record Btn(int slot, Item icon, String name, String info, Consumer<ServerPlayer> action) {}

    static void open(ServerPlayer player, String title, List<Btn> buttons) {
        SimpleContainer box = new SimpleContainer(36);
        for (Btn b : buttons) {
            ItemStack s = new ItemStack(b.icon());
            var price = java.util.regex.Pattern.compile("(?:Ціна|годину): (\\d+)").matcher(b.info());
            s.set(DataComponents.CUSTOM_NAME, Component.literal(price.find() ? b.name() + " — " + price.group(1) + "$" : b.name()));
            s.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(b.info()),
                Component.literal("Баланс: " + player.getAttachedOrCreate(PatsanMod.MONEY)
                    + " | Борг: " + player.getAttachedOrCreate(PatsanMod.DEBT)))));
            box.setItem(b.slot(), s);
        }
        for (int i = 0; i < 36; i++) if (box.getItem(i).isEmpty()) {
            ItemStack pane = new ItemStack(title.equals("Телефон") ? Items.BLACK_STAINED_GLASS_PANE : Items.GRAY_STAINED_GLASS_PANE);
            pane.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
            box.setItem(i, pane);
        }
        player.openMenu(new SimpleMenuProvider((id, inv, who) -> new ChestMenu(MenuType.GENERIC_9x4, id, inv, box, 4) {
            @Override
            public void clicked(int slot, int button, ClickType type, Player clicker) {
                if (type != ClickType.PICKUP || !(clicker instanceof ServerPlayer p)) return;
                for (Btn b : buttons) if (b.slot() == slot) { b.action().accept(p); return; }
            }
            @Override
            public ItemStack quickMoveStack(Player p, int i) { return ItemStack.EMPTY; }
        }, Component.literal(title)));
    }

    static void phone(ServerPlayer p) {
        open(p, "Телефон", List.of(
            new Btn(10, Items.GOLD_INGOT, "Банк", "Кредит і борг", Menus::bank),
            new Btn(12, Items.CHEST, "Маркет", "30 товарів", Menus::market),
            new Btn(14, Items.EMERALD, "Казино", "Ставка 50, виграш 100, шанс 45%", Menus::casino),
            new Btn(16, Items.COMPASS, "Таксі на площу", "Ціна: 20", q -> { if (pay(q, 20)) City.toPlaza(q); })));
    }

    static boolean pay(ServerPlayer p, int price) {
        if (p.getAttachedOrCreate(PatsanMod.MONEY) < price) { PatsanMod.say(p, "Не вистачає грошей."); return false; }
        PatsanMod.money(p, -price);
        return true;
    }

    static void bank(ServerPlayer p) { Extra.bank(p); }

    static void casino(ServerPlayer p) {
        open(p, "Казино (ігрові гроші)", List.of(new Btn(13, Items.EMERALD, "Крутити", "Ставка 50", q -> {
            if (!pay(q, 50)) return;
            boolean win = q.getRandom().nextInt(100) < 45;
            if (win) PatsanMod.money(q, 100);
            PatsanMod.say(q, win ? "Виграш: 100!" : "Мимо.");
            casino(q);
        })));
    }

    static void market(ServerPlayer p) {
        Item[] goods = {Items.BREAD, Items.APPLE, Items.COOKED_BEEF, Items.COOKIE, Items.BAKED_POTATO, Items.MILK_BUCKET,
            Items.TORCH, Items.LANTERN, Items.CLOCK, Items.COMPASS, Items.MAP, Items.BOOK,
            Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, Items.SHIELD, Items.FISHING_ROD,
            Items.SHEARS, Items.BUCKET, Items.LADDER, Items.PAINTING, Items.FLOWER_POT, Items.ITEM_FRAME,
            Items.WHITE_BED, Items.RED_CARPET, Items.JUKEBOX, Items.NOTE_BLOCK, Items.NAME_TAG, Items.SADDLE};
        int[] price = {10,8,30,5,12,25, 3,20,40,35,15,20, 50,90,80,45,120,35, 40,30,5,25,10,15, 60,8,200,50,100,150};
        List<Btn> list = new java.util.ArrayList<>();
        for (int i = 0; i < goods.length; i++) {
            Item item = goods[i]; int cost = price[i];
            list.add(new Btn(i, item, item.getName(new ItemStack(item)).getString(), "Ціна: " + cost, q -> {
                if (pay(q, cost)) PatsanMod.give(q, new ItemStack(item));
                market(q);
            }));
        }
        open(p, "Маркет", list);
    }

    static final Item[] LOOT = {Items.DIAMOND, Items.GOLD_INGOT, Items.EMERALD, Items.AMETHYST_SHARD, Items.GOLD_NUGGET,
        Items.IRON_INGOT, Items.QUARTZ, Items.REDSTONE, Items.GLASS_BOTTLE, Items.STRING, Items.BRICK,
        PatsanMod.IPHONE, PatsanMod.KEYS, PatsanMod.WALLET, PatsanMod.CHAIN, PatsanMod.PLAYER_K7, Items.BREAD, Items.COOKED_BEEF, Items.COAL, Items.IRON_NUGGET, Items.STRING, Items.LEATHER, Items.PAPER, Items.GUNPOWDER, Items.ARROW, Items.GOLDEN_APPLE};
    static final int[] PRICES = {300, 200, 120, 60, 40, 35, 25, 15, 8, 5, 4, 250, 15, 80, 220, 100, 5, 18, 12, 8, 5, 10, 4, 15, 3, 100};

    static void pawn(ServerPlayer p) {
        List<Btn> list = new java.util.ArrayList<>();
        for (int i = 0; i < LOOT.length; i++) {
            Item item = LOOT[i]; int price = PRICES[i];
            list.add(new Btn(i, item, item.getName(new ItemStack(item)).getString(), "Продати 1 шт. Ціна: " + price,
                q -> { PatsanMod.sell(q, item, price); pawn(q); }));
        }
        list.add(new Btn(18, PatsanMod.WIRE, "Мідний дріт", "Продати 1 шт. Ціна: 25", q -> { PatsanMod.sell(q, PatsanMod.WIRE, 25); pawn(q); }));
        list.add(new Btn(19, PatsanMod.MASK, "Протигаз", "Продати 1 шт. Ціна: 150", q -> { PatsanMod.sell(q, PatsanMod.MASK, 150); pawn(q); }));
        Item[] masks = {PatsanMod.MASK_GP, PatsanMod.MASK_PMK, PatsanMod.MASK_RARE};
        String[] names = {"Протигаз ГП-5", "Протигаз ПМК", "Рідкісний протигаз"};
        int[] cost = {200, 350, 900};
        for (int i = 0; i < 3; i++) {
            int n = i;
            list.add(new Btn(20 + i, masks[i], names[i], "Продати 1 шт. Ціна: " + cost[i],
                q -> { PatsanMod.sell(q, masks[n], cost[n]); pawn(q); }));
        }
        open(p, "Ломбард", list);
    }

    static void shop(ServerPlayer p) {
        open(p, "Магазин спорядження", List.of(
            new Btn(11, PatsanMod.CROWBAR, "Лом", "Відчиняє залізні двері. Ціна: 300", q -> { if (pay(q, 300)) PatsanMod.give(q, new ItemStack(PatsanMod.CROWBAR)); shop(q); }),
            new Btn(13, PatsanMod.BAT, "Бита", "Для бійки. Ціна: 150", q -> { if (pay(q, 150)) PatsanMod.give(q, new ItemStack(PatsanMod.BAT)); shop(q); }),
            new Btn(14, PatsanMod.LOCKPICK, "Відмичка", "Одноразова. Ціна: 50", q -> { if (pay(q, 50)) PatsanMod.give(q, new ItemStack(PatsanMod.LOCKPICK)); shop(q); }),
            new Btn(15, Items.LEATHER_CHESTPLATE, "Куртка", "Захист. Ціна: 200", q -> { if (pay(q, 200)) PatsanMod.give(q, new ItemStack(Items.LEATHER_CHESTPLATE)); shop(q); })));
    }

    static void race(ServerPlayer p) {
        int best = p.getAttachedOrCreate(City.BEST);
        open(p, "Перегони", List.of(
            new Btn(11, Items.LEATHER_BOOTS, "Старт", "Внесок 100. Встигни за 11 с і отримай 200", q -> { if (pay(q, 100)) { q.closeContainer(); City.startRace(q); } }),
            new Btn(15, Items.CLOCK, "Твій рекорд", best == 0 ? "Ще немає" : String.format("%.1f с", best / 20.0), q -> {})));
    }
}
