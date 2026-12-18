package ua.patsan;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;

/** Телефон: задания, сообщения, контакты, история звонков, репутация в группировках, новости. */
final class Quests {
    record Q(String title, String from, String text, String key, int reward, int gang) {}

    static final String[] GANGS = {"Северные", "Заводские", "Вокзальные"};
    static final String[] GANG_INFO = {"Район у площади. Лидер: Кирпич.", "Рабочие кварталы. Лидер: Токарь.", "Район вокзала. Лидер: Шпала."};

    static final Q[] LIST = {
        new Q("Знакомство", "Баба Зина", "Подойди ко мне на площадь, познакомимся.", "talk:babka", 100, 0),
        new Q("Купи продукты", "Баба Зина", "Сходи в магазин, купи хлеба. Спасибо!", "buy:bread", 100, 0),
        new Q("Подработка", "Ломбард", "Принеси что-нибудь на продажу.", "sell", 150, 1),
        new Q("Быстрые ноги", "Гонки", "Пробеги трассу за 11 секунд.", "race", 300, 2),
        new Q("Рискованное дело", "Гопник", "Вскрой чужую дверь отмычкой. Только не попадись.", "lockpick", 250, 1),
        new Q("Свой угол", "Банк", "Сними квартиру. Хватит ночевать где попало.", "rent", 300, 0),
    };

    static final String[] NEWS = {
        "Во дворах на Заводской опять пропали провода с крыш.",
        "Милиция усиливает патрули у площади.",
        "В ломбард привезли редкий противогаз.",
        "Гонки на трассе: рекорд всё ещё не побит.",
        "Баба Галя утверждает, что видела гопника с кошельком.",
        "В банке снизили ставку по кредиту. Шутка.",
        "На вокзале замечены подозрительные личности.",
        "Магазин объявил скидки на хлеб. Очередь до угла.",
        "Жильцов 9-этажек просят не лазить в подвалы.",
        "Погода: у кого есть шапка — тот не мёрзнет.",
    };

    static final String[] CONTACT_TAGS = {"patsan_babka", "patsan_bank", "patsan_pawn", "patsan_shop", "patsan_clothes", "patsan_pharmacy", "patsan_race", "patsan_gopnik"};

    static AttachmentType<Integer> STAGE;
    static AttachmentType<List<String>> INBOX, CALLS, CONTACTS, REP;

    static void init() {
        Codec<List<String>> strings = Codec.STRING.listOf();
        STAGE = AttachmentRegistry.create(PatsanMod.id("quest_stage"), b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 0));
        INBOX = AttachmentRegistry.create(PatsanMod.id("inbox"), b -> b.persistent(strings).copyOnDeath().initializer(() -> List.of()));
        CALLS = AttachmentRegistry.create(PatsanMod.id("calls"), b -> b.persistent(strings).copyOnDeath().initializer(() -> List.of()));
        CONTACTS = AttachmentRegistry.create(PatsanMod.id("contacts"), b -> b.persistent(strings).copyOnDeath().initializer(() -> List.of()));
        REP = AttachmentRegistry.create(PatsanMod.id("rep"), b -> b.persistent(strings).copyOnDeath().initializer(() -> List.of("0", "0", "0")));
    }

    static void push(ServerPlayer p, AttachmentType<List<String>> type, String line, int max) {
        List<String> l = new ArrayList<>(p.getAttachedOrCreate(type));
        l.add(0, line);
        while (l.size() > max) l.remove(l.size() - 1);
        p.setAttached(type, List.copyOf(l));
    }

    /** Новое сообщение на телефон. */
    static void message(ServerPlayer p, String from, String text) {
        push(p, INBOX, from + ": " + text, 15);
        p.displayClientMessage(Component.literal("Телефон: новое сообщение от " + from), true);
        PatsanMod.say(p, "Сообщение от " + from + ": " + text);
    }

    static int rep(ServerPlayer p, int gang) {
        try { return Integer.parseInt(p.getAttachedOrCreate(REP).get(gang)); } catch (RuntimeException e) { return 0; }
    }

    static void addRep(ServerPlayer p, int gang, int delta) {
        List<String> l = new ArrayList<>(List.of("0", "0", "0"));
        for (int i = 0; i < 3; i++) l.set(i, String.valueOf(rep(p, i)));
        l.set(gang, String.valueOf(rep(p, gang) + delta));
        p.setAttached(REP, List.copyOf(l));
    }

    static void welcome(ServerPlayer p) {
        if (p.getAttachedOrCreate(INBOX).isEmpty() && p.getAttachedOrCreate(STAGE) == 0) {
            addContact(p, "Баба Зина");
            message(p, LIST[0].from(), LIST[0].text());
        }
    }

    static void addContact(ServerPlayer p, String name) {
        if (name == null || p.getAttachedOrCreate(CONTACTS).contains(name)) return;
        List<String> l = new ArrayList<>(p.getAttachedOrCreate(CONTACTS));
        l.add(name);
        p.setAttached(CONTACTS, List.copyOf(l));
        PatsanMod.say(p, "Контакт добавлен в телефон: " + name);
    }

    /** Игрок поговорил с NPC: добавляем в контакты. */
    static void meet(ServerPlayer p, Entity e) {
        for (String t : CONTACT_TAGS)
            if (e.getTags().contains(t) && e.getCustomName() != null) { addContact(p, e.getCustomName().getString()); return; }
    }

    /** Игровое событие: если оно совпало с текущим заданием, задание выполнено. */
    static void event(ServerPlayer p, String key) {
        int stage = p.getAttachedOrCreate(STAGE);
        if (stage >= LIST.length || !LIST[stage].key().equals(key)) return;
        Q q = LIST[stage];
        PatsanMod.money(p, q.reward());
        addRep(p, q.gang(), 10);
        p.setAttached(STAGE, stage + 1);
        PatsanMod.say(p, "Задание выполнено: " + q.title() + ". Награда: " + q.reward() + " ₽, репутация у «" + GANGS[q.gang()] + "» +10.");
        if (stage + 1 < LIST.length) message(p, LIST[stage + 1].from(), LIST[stage + 1].text());
        else message(p, "Баба Зина", "Ты молодец, все дела района сделаны. Заходи ещё.");
    }

    static String weather(ServerPlayer p) {
        var w = p.level();
        long t = w.getGameTime() % 24000;
        String day = t < 6000 ? "утро" : t < 12000 ? "день" : t < 18000 ? "вечер" : "ночь";
        return (w.isThundering() ? "гроза" : w.isRaining() ? "дождь или снег" : "ясно") + ", " + day;
    }

    // ---------- меню телефона ----------

    static void phone(ServerPlayer p) {
        Menus.open(p, "Телефон", List.of(
            new Menus.Btn(10, Items.GOLD_INGOT, "Банк", "Кредит и долг", Menus::bank),
            new Menus.Btn(11, Items.CHEST, "Маркет", "30 товаров", Menus::market),
            new Menus.Btn(12, Items.PLAYER_HEAD, "Контакты", "Позвонить знакомым", Quests::contacts),
            new Menus.Btn(13, Items.PAPER, "Сообщения", "Входящие", Quests::inbox),
            new Menus.Btn(14, Items.WRITABLE_BOOK, "Задания", "Журнал заданий", Quests::journal),
            new Menus.Btn(15, Items.MAP, "Карта города", "Куда идти", Quests::map),
            new Menus.Btn(16, Items.EMERALD, "Казино", "Ставка 50, выигрыш 100, шанс 45%", Menus::casino),
            new Menus.Btn(19, Items.NETHERITE_SWORD, "Группировки", "Репутация", Quests::gangs),
            new Menus.Btn(20, Items.BELL, "Новости", "Новости города и погода", Quests::news),
            new Menus.Btn(21, Items.CLOCK, "История звонков", "Последние звонки", Quests::calls),
            new Menus.Btn(22, Items.GOLD_NUGGET, "Баланс", "Деньги и долг", q -> { PatsanMod.say(q, "Баланс: " + PatsanMod.fmt(q.getAttachedOrCreate(PatsanMod.MONEY)) + " ₽, долг: " + PatsanMod.fmt(q.getAttachedOrCreate(PatsanMod.DEBT)) + " ₽"); phone(q); }),
            new Menus.Btn(23, Items.COMPASS, "Такси на площадь", "Цена: 20", q -> {
                if (q.getAttachedOrCreate(City.JAIL) > 0) { PatsanMod.say(q, "Из камеры такси не вызвать."); return; }
                if (Menus.pay(q, 20)) { Menus.close(q); City.toPlaza(q); }
            })));
    }

    static void back(List<Menus.Btn> l) { l.add(new Menus.Btn(31, Items.ARROW, "Назад", "В меню телефона", Quests::phone)); }

    static void contacts(ServerPlayer p) {
        List<Menus.Btn> l = new ArrayList<>();
        List<String> c = p.getAttachedOrCreate(CONTACTS);
        for (int i = 0; i < c.size() && i < 27; i++) {
            String name = c.get(i);
            l.add(new Menus.Btn(i, Items.PLAYER_HEAD, name, "Нажми, чтобы позвонить", q -> { call(q, name); contacts(q); }));
        }
        if (c.isEmpty()) l.add(new Menus.Btn(13, Items.BARRIER, "Пусто", "Познакомься с жителями: поговори с ними", q -> {}));
        back(l);
        Menus.open(p, "Контакты", l);
    }

    static void call(ServerPlayer p, String name) {
        String[] answers = {"Алло? Не до тебя сейчас.", "Слышу тебя, заходи на площадь.", "Дел много, потом перезвоню.", "Ну что у тебя опять?"};
        String a = name.startsWith("Баба") ? "Ой, милок, звонишь! Хлеба принеси." : answers[p.getRandom().nextInt(answers.length)];
        push(p, CALLS, name + " (исходящий)", 15);
        PatsanMod.say(p, name + ": " + a);
    }

    static void inbox(ServerPlayer p) {
        List<Menus.Btn> l = new ArrayList<>();
        List<String> m = p.getAttachedOrCreate(INBOX);
        for (int i = 0; i < m.size() && i < 27; i++) {
            String line = m.get(i);
            int k = line.indexOf(": ");
            l.add(new Menus.Btn(i, Items.PAPER, k > 0 ? line.substring(0, k) : "Сообщение", k > 0 ? line.substring(k + 2) : line, q -> {}));
        }
        if (m.isEmpty()) l.add(new Menus.Btn(13, Items.BARRIER, "Нет сообщений", "Пока тихо", q -> {}));
        back(l);
        Menus.open(p, "Сообщения", l);
    }

    static void calls(ServerPlayer p) {
        List<Menus.Btn> l = new ArrayList<>();
        List<String> c = p.getAttachedOrCreate(CALLS);
        for (int i = 0; i < c.size() && i < 27; i++) l.add(new Menus.Btn(i, Items.CLOCK, c.get(i), "Звонок", q -> {}));
        if (c.isEmpty()) l.add(new Menus.Btn(13, Items.BARRIER, "Звонков не было", "Позвони кому-нибудь из контактов", q -> {}));
        back(l);
        Menus.open(p, "История звонков", l);
    }

    static void journal(ServerPlayer p) {
        List<Menus.Btn> l = new ArrayList<>();
        int stage = p.getAttachedOrCreate(STAGE);
        for (int i = 0; i < LIST.length; i++) {
            Q q = LIST[i];
            var icon = i < stage ? Items.LIME_DYE : i == stage ? Items.WRITABLE_BOOK : Items.GRAY_DYE;
            String state = i < stage ? "Выполнено" : i == stage ? "Текущее: " + q.text() : "Скрыто";
            l.add(new Menus.Btn(i, icon, i <= stage ? q.title() : "???", state + (i == stage ? " Награда: " + q.reward() + " ₽" : ""), x -> {}));
        }
        back(l);
        Menus.open(p, "Задания", l);
    }

    static void map(ServerPlayer p) {
        Long packed = p.level().getAttached(City.ORIGIN);
        List<Menus.Btn> l = new ArrayList<>();
        if (packed != null) {
            BlockPos o = BlockPos.of(packed);
            Object[][] places = {
                {"Площадь", 31, 28, Items.STONE_BRICKS}, {"Банк", 25, 26, Items.GOLD_INGOT}, {"Ломбард", 32, 26, Items.EMERALD},
                {"Магазин", 39, 26, Items.BREAD}, {"Одежда", 25, 37, Items.LEATHER_CHESTPLATE}, {"Аптека", 32, 37, Items.GOLDEN_APPLE},
                {"Гонки (вход)", 39, 37, Items.LEATHER_BOOTS}, {"Тюрьма «Шаурмист»", 58, 22, Items.IRON_BARS}, {"Склад", 50, 46, Items.BRICKS},
            };
            for (int i = 0; i < places.length; i++) {
                BlockPos at = o.offset((int) places[i][1], 0, (int) places[i][2]);
                int dist = (int) Math.sqrt(p.blockPosition().distSqr(at));
                l.add(new Menus.Btn(i, (net.minecraft.world.item.Item) places[i][3], (String) places[i][0],
                    "X " + at.getX() + ", Z " + at.getZ() + " (" + dist + " м)", q -> {}));
            }
        }
        back(l);
        Menus.open(p, "Карта города", l);
    }

    static void gangs(ServerPlayer p) {
        List<Menus.Btn> l = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            int r = rep(p, i);
            l.add(new Menus.Btn(11 + i * 2, Items.IRON_SWORD, GANGS[i], GANG_INFO[i] + " Репутация: " + r, q -> {}));
        }
        back(l);
        Menus.open(p, "Группировки", l);
    }

    static void news(ServerPlayer p) {
        List<Menus.Btn> l = new ArrayList<>();
        int day = (int) (p.level().getGameTime() / 24000);
        for (int i = 0; i < 4; i++) l.add(new Menus.Btn(10 + i * 2, Items.PAPER, "Новость " + (i + 1), NEWS[(day + i) % NEWS.length], q -> {}));
        l.add(new Menus.Btn(22, Items.SUNFLOWER, "Погода", weather(p), q -> {}));
        back(l);
        Menus.open(p, "Новости", l);
    }
}
