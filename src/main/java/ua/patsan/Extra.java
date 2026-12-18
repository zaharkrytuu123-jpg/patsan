package ua.patsan;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;

/** Камеры в бомбоубежищах, погоня милиции и аренда квартир. */
public final class Extra {
    static final int[] RENT = {3000, 8000, 20000};
    static final int[] FLOOR = {0, 2, 4};
    static AttachmentType<Integer> HOME, RENTED;
    static AttachmentType<Long> HOME_UNTIL;
    static final Map<UUID, Long> ALARM = new HashMap<>();
    static final Map<UUID, BlockPos> CRIME_POS = new HashMap<>();

    static final Map<UUID, Long> BEATEN = new HashMap<>();

    static void init() {
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer p) || !p.getItemInHand(hand).is(PatsanMod.BAT)
                || !entity.getTags().contains("patsan_walker")) return net.minecraft.world.InteractionResult.PASS;
            long now = p.level().getGameTime();
            if (now < BEATEN.getOrDefault(entity.getUUID(), 0L)) {
                PatsanMod.say(p, "Карманы уже пусты.");
            } else {
                BEATEN.put(entity.getUUID(), now + 6000);
                int money = 25 + p.getRandom().nextInt(176);
                PatsanMod.money(p, money);
                PatsanMod.say(p, "У прохожего выпало " + money + " ₽");
                if (p.getRandom().nextInt(100) < 35 && !ALARM.containsKey(p.getUUID())) {
                    ALARM.put(p.getUUID(), now); CRIME_POS.put(p.getUUID(), p.blockPosition());
                    PatsanMod.say(p, "Кто-то вызвал милицию! Она прибудет на место преступления.");
                }
            }
            return net.minecraft.world.InteractionResult.SUCCESS;
        });
        HOME = AttachmentRegistry.create(PatsanMod.id("home"), b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 0)
            .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.targetOnly()));
        HOME_UNTIL = AttachmentRegistry.create(PatsanMod.id("home_until"), b -> b.persistent(Codec.LONG).copyOnDeath().initializer(() -> 0L));
        RENTED = AttachmentRegistry.create(PatsanMod.id("rented"), b -> b.persistent(Codec.INT).initializer(() -> 0));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { ALARM.clear(); CRIME_POS.clear(); BEATEN.clear(); Life.ANGRY.clear(); Life.NEXT_HIT.clear(); Menus.OPEN.clear(); });

        // Игрок вышел во время розыска: убираем милицию, чтобы она не осталась в мире навсегда.
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer p = handler.getPlayer();
            if (ALARM.remove(p.getUUID()) != null) removePolice(p);
            CRIME_POS.remove(p.getUUID());
        });

        // «Набор для побега» (ножницы): одноразово выпускает из камеры.
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) -> {
            var stack = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer p) || !stack.is(Items.SHEARS) || p.getAttachedOrCreate(City.JAIL) == 0)
                return net.minecraft.world.InteractionResult.PASS;
            stack.shrink(1);
            p.setAttached(City.JAIL, 0L);
            City.toPlaza(p);
            PatsanMod.say(p, "Ты сбежал из камеры!");
            return net.minecraft.world.InteractionResult.SUCCESS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerLevel w = server.overworld();
            Long packed = w.getAttached(City.ORIGIN);
            if (packed == null) return;
            BlockPos o = BlockPos.of(packed);
            long now = w.getGameTime();
            for (ServerPlayer p : w.players()) {
                int home = p.getAttachedOrCreate(HOME);
                if (home > 0 && now >= p.getAttachedOrCreate(HOME_UNTIL)) {
                    w.setAttached(RENTED, w.getAttachedOrCreate(RENTED) & ~(1 << (home - 1)));
                    p.setAttached(HOME, 0);
                    PatsanMod.say(p, "Аренда квартиры закончилась.");
                }
                Long start = ALARM.get(p.getUUID());
                if (start == null) {
                    if (p.getAttachedOrCreate(City.JAIL) == 0 && camera(o, p.blockPosition())) {
                        ALARM.put(p.getUUID(), now); CRIME_POS.put(p.getUUID(), p.blockPosition());
                        PatsanMod.say(p, "Камера зафиксировала преступление! Милиция едет на место.");
                    }
                    continue;
                }
                long t = now - start;
                if (t < 600) continue;
                String tag = "police_" + p.getUUID();
                if (t == 600) {
                    BlockPos crime = CRIME_POS.getOrDefault(p.getUUID(), p.blockPosition());
                    for (int i = 0; i < 2; i++) City.npc(w, spawnSpot(w, crime, i), "Милиция", tag, "police");
                    PatsanMod.say(p, "Стоять! Милиция!");
                }
                var police = w.getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(96), e -> e.getTags().contains(tag));
                boolean caught = false;
                for (Entity e : police) {
                    chase(w, e, p);
                    if (e.distanceToSqr(p) < 2.5) caught = true;
                }
                if (caught) City.arrest(p);
                if (caught || t > 1800 || police.isEmpty() && t > 620) {
                    police.forEach(Entity::discard);
                    removePolice(p);
                    ALARM.remove(p.getUUID()); CRIME_POS.remove(p.getUUID());
                    if (!caught) PatsanMod.say(p, "Ты оторвался от милиции.");
                }
            }
        });
    }

    static void removePolice(ServerPlayer p) {
        String tag = "police_" + p.getUUID();
        p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(400), e -> e.getTags().contains(tag)).forEach(Entity::discard);
    }

    static boolean ownsDoor(ServerPlayer p, BlockPos pos) {
        int home = p.getAttachedOrCreate(HOME);
        Long packed = p.level().getAttached(City.ORIGIN);
        if (home == 0 || packed == null) return false;
        BlockPos r = pos.subtract(BlockPos.of(packed));
        return r.getX() == Big.HOUSES[0][0] + 12 && r.getZ() == Big.HOUSES[0][1] + 6 && r.getY() > 0 && r.getY() / 4 == FLOOR[home - 1];
    }

    static boolean ownsBarrel(ServerPlayer p, BlockPos pos) {
        int home = p.getAttachedOrCreate(HOME);
        Long packed = p.level().getAttached(City.ORIGIN);
        return home > 0 && packed != null && pos.equals(BlockPos.of(packed).offset(barrel(home - 1)));
    }

    /** Регистрирует преступление, запоминает место и запускает 10-секундный таймер милиции. */
    public static void crime(ServerPlayer player, String message) {
        if (player == null || player.level().isClientSide()) return;
        UUID id = player.getUUID();
        long now = player.level().getGameTime();
        // Не перезапускаем таймер, если розыск уже идёт.
        if (!ALARM.containsKey(id)) {
            ALARM.put(id, now);
            CRIME_POS.put(id, player.blockPosition());
        }
        PatsanMod.say(player, message);
    }

    static boolean camera(BlockPos o, BlockPos p) {
        int rx = p.getX() - o.getX(), ry = p.getY() - o.getY(), rz = p.getZ() - o.getZ();
        if (ry < -5 || ry > -2) return false;
        boolean core = rx >= 0 && rx <= 63 && rz >= 0 && rz <= 63;
        int u = Math.floorMod(rx, 64), v = Math.floorMod(rz, 64);
        for (int n = 0; n < (core ? 3 : 4); n++) {
            int x = u - Big.HOUSES[n][0], z = v - Big.HOUSES[n][1];
            if (x < 1 || x > 28 || z < 1 || z > 13) continue;
            long seed = core ? n : Big.seed(rx, rz, n);
            return Apt.floors(seed) == 9 && Apt.hasCamera(seed);
        }
        return false;
    }

    static BlockPos spawnSpot(ServerLevel w, BlockPos at, int i) {
        for (int d = 8; d >= 2; d--)
            for (int[] dir : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                BlockPos s = at.offset(dir[0] * d + i, 0, dir[1] * d);
                if (w.getBlockState(s).isAir() && w.getBlockState(s.above()).isAir() && !w.getBlockState(s.below()).isAir()) return s;
            }
        return at.offset(2 + i, 0, 0);
    }

    static boolean free(ServerLevel w, double x, double y, double z) {
        BlockPos b = BlockPos.containing(x, y, z);
        return w.getBlockState(b).getCollisionShape(w, b).isEmpty() && w.getBlockState(b.above()).getCollisionShape(w, b.above()).isEmpty();
    }

    static void chase(ServerLevel w, Entity e, ServerPlayer p) { chase(w, e, p, 0.24); }

    static void chase(ServerLevel w, Entity e, ServerPlayer p, double speed) {
        double dx = p.getX() - e.getX(), dz = p.getZ() - e.getZ(), len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        double x = e.getX() + dx / len * speed, y = e.getY(), z = e.getZ() + dz / len * speed;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        if (!free(w, x, y, z)) {
            if (free(w, x, y + 1, z)) y += 1;
            else { x = e.getX(); z = e.getZ(); }
        } else if (free(w, x, y - 0.5, z)) y -= 0.5;
        e.setPos(x, y, z);
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    static BlockPos barrel(int tier) {
        int y = FLOOR[tier] * 4 + 1;
        boolean mirrored = (Apt.flat(0, 9, y, 5) >> 3 & 1) == 1;
        return new BlockPos(Big.HOUSES[0][0] + (mirrored ? 9 : 16), y, Big.HOUSES[0][1] + 5);
    }

    static void rent(ServerPlayer p, int tier) {
        ServerLevel w = p.level();
        Long packed = w.getAttached(City.ORIGIN);
        if (packed == null) return;
        if (p.getAttachedOrCreate(HOME) > 0) { PatsanMod.say(p, "У тебя уже есть квартира."); return; }
        if ((w.getAttachedOrCreate(RENTED) & (1 << tier)) != 0) { PatsanMod.say(p, "Эта квартира занята."); return; }
        if (!Menus.pay(p, RENT[tier])) return;
        w.setAttached(RENTED, w.getAttachedOrCreate(RENTED) | (1 << tier));
        p.setAttached(HOME, tier + 1);
        p.setAttached(HOME_UNTIL, w.getGameTime() + 72000);
        BlockPos b = BlockPos.of(packed).offset(barrel(tier));
        if (w.getBlockEntity(b) instanceof Container c) { c.clearContent(); c.setChanged(); }
        PatsanMod.say(p, "Квартира снята на час. Бочка в ней теперь твоя.");
        Quests.event(p, "rent");
    }

    static void bank(ServerPlayer p) {
        List<Menus.Btn> list = new ArrayList<>();
        list.add(new Menus.Btn(10, Items.GOLD_INGOT, "Кредит 1000", "Вернуть 1200 за 10 минут", q -> { PatsanMod.loan(q); bank(q); }));
        list.add(new Menus.Btn(11, Items.EMERALD, "Погасить долг", "Вся сумма сразу", q -> { PatsanMod.repay(q); bank(q); }));
        String[] names = {"Квартира, 1 этаж", "Квартира, 3 этаж", "Квартира, 5 этаж"};
        for (int i = 0; i < 3; i++) {
            int tier = i;
            list.add(new Menus.Btn(13 + i, Items.OAK_DOOR, names[i], "Аренда на час: " + RENT[i], q -> { rent(q, tier); bank(q); }));
        }
        list.add(new Menus.Btn(22, Items.COMPASS, "Домой", "Перейти в снятую квартиру", q -> {
            int home = q.getAttachedOrCreate(HOME);
            Long packed = q.level().getAttached(City.ORIGIN);
            if (home == 0 || packed == null || q.getAttachedOrCreate(City.JAIL) > 0 || ALARM.containsKey(q.getUUID())) return;
            Menus.close(q);
            City.tp(q, BlockPos.of(packed).offset(12, FLOOR[home - 1] * 4 + 1, Big.HOUSES[0][1] + 4));
        }));
        Menus.open(p, "Банк", list);
    }
}
