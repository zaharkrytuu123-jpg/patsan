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

    record Session(int token, List<Btn> buttons) {}
    static final java.util.Map<java.util.UUID, Session> OPEN = new java.util.HashMap<>();
    static int tokens;

    static String label(Btn b) {
        String i = b.info();
        if (java.util.List.of("Назад", "Старт", "Крутить", "Погасить долг").contains(b.name())) return b.name().equals("Погасить долг") ? "Погасить" : b.name();
        if (i.contains("Вернуть")) return "Взять";
        if (i.contains("Продать")) return "Продать";
        if (i.contains("Аренда")) return "Снять";
        if (i.contains("Цена")) return "Купить";
        return "Открыть";
    }

    static void open(ServerPlayer player, String title, List<Btn> buttons) {
        List<Btn> sorted = new java.util.ArrayList<>(buttons);
        sorted.sort(java.util.Comparator.comparingInt(Btn::slot));
        List<UiPacket.Card> cards = new java.util.ArrayList<>();
        for (Btn b : sorted)
            cards.add(new UiPacket.Card(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(b.icon()).toString(), b.name(), b.info(), label(b)));
        List<String> lines = new java.util.ArrayList<>();
        if (title.equals("Банк")) {
            lines.add("Менеджер Зинаида:");
            lines.add("«Присаживайтесь. Кредит одобрим даже вам.»");
        } else if (title.equals("Ломбард")) {
            lines.add("Приёмщик Борис:");
            lines.add("«Несите, что есть. Цену скажу честную.»");
        }
        lines.add("Баланс: " + PatsanMod.fmt(player.getAttachedOrCreate(PatsanMod.MONEY)) + " ₽");
        lines.add("Долг: " + PatsanMod.fmt(player.getAttachedOrCreate(PatsanMod.DEBT)) + " ₽");
        int token = ++tokens;
        OPEN.put(player.getUUID(), new Session(token, sorted));
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
            new UiPacket(token, title.equals("Телефон") ? 1 : 0, title, lines, cards));
    }

    static void close(ServerPlayer player) {
        OPEN.remove(player.getUUID());
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, new UiPacket(0, -1, "", List.of(), List.of()));
    }

    static void click(ServerPlayer p, UiClick c) {
        Session s = OPEN.get(p.getUUID());
        if (s == null || s.token() != c.token()) return;
        if (c.index() < 0) { OPEN.remove(p.getUUID()); return; }
        if (c.index() < s.buttons().size()) s.buttons().get(c.index()).action().accept(p);
    }

    static void phone(ServerPlayer p) { Quests.phone(p); }

    static boolean pay(ServerPlayer p, int price) {
        if (p.getAttachedOrCreate(PatsanMod.MONEY) < price) { PatsanMod.say(p, "Не хватает денег."); return false; }
        PatsanMod.money(p, -price);
        return true;
    }

    static void bank(ServerPlayer p) { Extra.bank(p); }

    static void casino(ServerPlayer p) {
        open(p, "Казино (игровые деньги)", List.of(new Btn(13, Items.EMERALD, "Крутить", "Ставка 50", q -> {
            if (!pay(q, 50)) return;
            boolean win = q.getRandom().nextInt(100) < 45;
            if (win) PatsanMod.money(q, 100);
            PatsanMod.say(q, win ? "Выигрыш: 100!" : "Мимо.");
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
            list.add(new Btn(i, item, item.getName(new ItemStack(item)).getString(), "Цена: " + cost, q -> {
                if (pay(q, cost)) PatsanMod.give(q, new ItemStack(item));
                market(q);
            }));
        }
        open(p, "Маркет", list);
    }

    static final Item[] LOOT = {Items.DIAMOND, Items.GOLD_INGOT, Items.EMERALD, Items.AMETHYST_SHARD, Items.GOLD_NUGGET,
        Items.IRON_INGOT, Items.QUARTZ, Items.REDSTONE, Items.GLASS_BOTTLE, Items.STRING, Items.BRICK,
        PatsanMod.IPHONE, PatsanMod.KEYS, PatsanMod.WALLET, PatsanMod.CHAIN, PatsanMod.PLAYER_K7};
    static final int[] PRICES = {300, 200, 120, 60, 40, 35, 25, 15, 8, 5, 4, 250, 15, 80, 220, 100};

    static void pawn(ServerPlayer p) {
        List<Btn> list = new java.util.ArrayList<>();
        for (int i = 0; i < LOOT.length; i++) {
            Item item = LOOT[i]; int price = PRICES[i];
            list.add(new Btn(i, item, item.getName(new ItemStack(item)).getString(), "Продать 1 шт. Цена: " + price,
                q -> { PatsanMod.sell(q, item, price); pawn(q); }));
        }
        list.add(new Btn(18, PatsanMod.WIRE, "Медный провод", "Продать 1 шт. Цена: 25", q -> { PatsanMod.sell(q, PatsanMod.WIRE, 25); pawn(q); }));
        list.add(new Btn(19, PatsanMod.MASK, "Противогаз", "Продать 1 шт. Цена: 150", q -> { PatsanMod.sell(q, PatsanMod.MASK, 150); pawn(q); }));
        Item[] masks = {PatsanMod.MASK_GP, PatsanMod.MASK_PMK, PatsanMod.MASK_RARE};
        String[] names = {"Противогаз ГП-5", "Противогаз ПМК", "Редкий противогаз"};
        int[] cost = {200, 350, 900};
        for (int i = 0; i < 3; i++) {
            int n = i;
            list.add(new Btn(20 + i, masks[i], names[i], "Продать 1 шт. Цена: " + cost[i],
                q -> { PatsanMod.sell(q, masks[n], cost[n]); pawn(q); }));
        }
        open(p, "Ломбард", list);
    }

    static void shop(ServerPlayer p) {
        open(p, "Магазин — отделы", List.of(
            new Btn(10, Items.IRON_INGOT, "Взлом", "Отмычки и инструменты", Menus::breakIn),
            new Btn(12, Items.IRON_SWORD, "Оружие", "Нож, бита, пистолет и снаряжение", Menus::weapons),
            new Btn(14, Items.CHEST, "Мебель для дома", "Предметы для обустройства квартиры", Menus::furniture),
            new Btn(16, Items.COOKED_BEEF, "Еда и быт", "Еда, свет и полезные вещи", Menus::supplies),
            new Btn(22, Items.EMERALD, "Прочее", "Разные полезные товары", Menus::extras),
            new Btn(20, Items.LEATHER_CHESTPLATE, "Одежда", "Спортивки, куртки, кепки, кроссовки", Menus::clothes),
            new Btn(24, Items.GOLDEN_APPLE, "Аптека", "Лекарства", Menus::pharmacy)));
    }

    static void buy(ServerPlayer p, Item item, int price, String title, Runnable refresh) {
        if (pay(p, price)) PatsanMod.give(p, new ItemStack(item));
        refresh.run();
    }

    static void breakIn(ServerPlayer p) {
        open(p, "Магазин — взлом", List.of(
            new Btn(10, Items.TRIPWIRE_HOOK, "Отмычка", "Одноразовая. Цена: 50", q -> { if (pay(q,50)) PatsanMod.give(q,new ItemStack(PatsanMod.LOCKPICK)); breakIn(q); }),
            new Btn(12, PatsanMod.CROWBAR, "Лом", "Инструмент для грубого взлома. Цена: 1500", q -> { if (pay(q,1500)) PatsanMod.give(q,new ItemStack(PatsanMod.CROWBAR)); breakIn(q); }),
            new Btn(14, Items.SHEARS, "Набор для побега", "Одноразовый предмет для побега из камеры. Цена: 500", q -> { if (pay(q,500)) PatsanMod.give(q,new ItemStack(Items.SHEARS)); breakIn(q); }),
            new Btn(31, Items.ARROW, "Назад", "К отделам магазина", Menus::shop)));
    }

    static void weapons(ServerPlayer p) {
        open(p, "Магазин — оружие", List.of(
            new Btn(10, Items.IRON_SWORD, "Нож", "Цена: 250", q -> { if (pay(q,250)) PatsanMod.give(q,new ItemStack(Items.IRON_SWORD)); weapons(q); }),
            new Btn(12, PatsanMod.BAT, "Бита", "Цена: 150", q -> { if (pay(q,150)) PatsanMod.give(q,new ItemStack(PatsanMod.BAT)); weapons(q); }),
            new Btn(14, Items.CROSSBOW, "Пистолет (макет)", "Цена: 900. Для ролевой игры", q -> { if (pay(q,900)) PatsanMod.give(q,new ItemStack(Items.CROSSBOW)); weapons(q); }),
            new Btn(16, Items.LEATHER_CHESTPLATE, "Бронежилет", "Цена: 650", q -> { if (pay(q,650)) PatsanMod.give(q,new ItemStack(Items.LEATHER_CHESTPLATE)); weapons(q); }),
            new Btn(19, Items.SHIELD, "Щит", "Цена: 400", q -> { if (pay(q,400)) PatsanMod.give(q,new ItemStack(Items.SHIELD)); weapons(q); }),
            new Btn(31, Items.ARROW, "Назад", "К отделам магазина", Menus::shop)));
    }

    static void furniture(ServerPlayer p) {
        Item[] goods = {Items.WHITE_BED,Items.OAK_STAIRS,Items.BARREL,Items.CHEST,Items.FURNACE,Items.JUKEBOX,Items.PAINTING,Items.FLOWER_POT,Items.LANTERN,Items.RED_CARPET,Items.BOOKSHELF,Items.ITEM_FRAME};
        String[] names = {"Кровать","Стул","Шкаф-бочка","Сундук","Печь","Музыкальный центр","Картина","Цветок","Лампа","Ковёр","Книжный шкаф","Рамка"};
        List<Btn> list = new java.util.ArrayList<>();
        for (int i=0;i<goods.length;i++) { final Item it=goods[i]; final String nm=names[i]; final int cost= new int[]{180,60,120,150,220,300,80,45,90,50,160,35}[i]; list.add(new Btn(i,it,nm,"Цена: "+cost,q->{if(pay(q,cost)) PatsanMod.give(q,new ItemStack(it)); furniture(q);})); }
        list.add(new Btn(31,Items.ARROW,"Назад","К отделам магазина",Menus::shop)); open(p,"Магазин — мебель для дома",list);
    }

    static void supplies(ServerPlayer p) {
        open(p,"Магазин — еда и быт",List.of(
            new Btn(10,Items.BREAD,"Хлеб","Цена: 10",q->{if(pay(q,10)) { PatsanMod.give(q,new ItemStack(Items.BREAD,2)); Quests.event(q,"buy:bread"); } supplies(q);}),
            new Btn(12,Items.COOKED_BEEF,"Мясо","Цена: 30",q->{if(pay(q,30)) PatsanMod.give(q,new ItemStack(Items.COOKED_BEEF,2)); supplies(q);}),
            new Btn(14,Items.TORCH,"Факелы","Цена: 20",q->{if(pay(q,20)) PatsanMod.give(q,new ItemStack(Items.TORCH,8)); supplies(q);}),
            new Btn(31,Items.ARROW,"Назад","К отделам магазина",Menus::shop)));
    }

    static ItemStack cloth(Item base, int rgb, String name) {
        ItemStack s = new ItemStack(base);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        s.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(rgb));
        return s;
    }

    static void clothes(ServerPlayer p) {
        Item[] base = {Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_CHESTPLATE, Items.LEATHER_CHESTPLATE,
            Items.LEATHER_HELMET, Items.LEATHER_HELMET, Items.LEATHER_BOOTS, Items.LEATHER_BOOTS};
        int[] color = {0x1F3C88, 0x1F3C88, 0x2B2B2B, 0x6B4E3D, 0x555555, 0x7A1F1F, 0xE8E8E8, 0x3A2A1A};
        String[] name = {"Олимпийка", "Спортивные штаны", "Кожаная куртка", "Пальто", "Кепка", "Шапка", "Кроссовки", "Ботинки"};
        int[] cost = {300, 200, 700, 600, 100, 120, 250, 280};
        List<Btn> list = new java.util.ArrayList<>();
        for (int i = 0; i < base.length; i++) {
            Item b = base[i]; int rgb = color[i]; String nm = name[i]; int c = cost[i];
            list.add(new Btn(i + 9, b, nm, "Цена: " + c, q -> { if (pay(q, c)) PatsanMod.give(q, cloth(b, rgb, nm)); clothes(q); }));
        }
        list.add(new Btn(31, Items.ARROW, "Назад", "К отделам магазина", Menus::shop));
        open(p, "Магазин — одежда", list);
    }

    static void pharmacy(ServerPlayer p) {
        open(p, "Магазин — аптека", List.of(
            new Btn(10, Items.HONEY_BOTTLE, "Сироп от кашля", "Цена: 40", q -> { if (pay(q, 40)) PatsanMod.give(q, new ItemStack(Items.HONEY_BOTTLE)); pharmacy(q); }),
            new Btn(12, Items.GOLDEN_APPLE, "Сильное лекарство", "Цена: 200", q -> { if (pay(q, 200)) PatsanMod.give(q, new ItemStack(Items.GOLDEN_APPLE)); pharmacy(q); }),
            new Btn(14, Items.MILK_BUCKET, "Молоко", "Цена: 25", q -> { if (pay(q, 25)) PatsanMod.give(q, new ItemStack(Items.MILK_BUCKET)); pharmacy(q); }),
            new Btn(31, Items.ARROW, "Назад", "К отделам магазина", Menus::shop)));
    }

    static void extras(ServerPlayer p) {
        open(p,"Магазин — прочее",List.of(
            new Btn(10,Items.CLOCK,"Часы","Цена: 100",q->{if(pay(q,100)) PatsanMod.give(q,new ItemStack(Items.CLOCK)); extras(q);}),
            new Btn(12,Items.COMPASS,"Компас","Цена: 80",q->{if(pay(q,80)) PatsanMod.give(q,new ItemStack(Items.COMPASS)); extras(q);}),
            new Btn(31,Items.ARROW,"Назад","К отделам магазина",Menus::shop)));
    }

    static void race(ServerPlayer p) {
        int best = p.getAttachedOrCreate(City.BEST);
        open(p, "Гонки", List.of(
            new Btn(11, Items.LEATHER_BOOTS, "Старт", "Взнос 100. Успей за 11 с и получи 200", q -> {
                if (q.getAttachedOrCreate(City.JAIL) > 0) return;
                if (pay(q, 100)) { close(q); City.startRace(q); }
            }),
            new Btn(15, Items.CLOCK, "Твой рекорд", best == 0 ? "Ещё нет" : String.format("%.1f с", best / 20.0), q -> {})));
    }
}
