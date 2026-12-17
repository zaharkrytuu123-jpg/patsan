package ua.patsan;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;

/** Квартирні тривоги, удари битою, поліцейська погоня та оренда квартир. */
final class Extra {
    static final int[] RENT = {3000, 8000, 20000};
    static final int[] FLOOR = {0, 2, 4};
    static AttachmentType<Integer> HOME, RENTED;
    static AttachmentType<Long> HOME_UNTIL;
    static final Map<UUID, Long> ALARM = new HashMap<>();
    static final Map<UUID, BlockPos> ALARM_ORIGIN = new HashMap<>();
    static final Map<UUID, BlockPos> LAST_SEEN = new HashMap<>();
    static final Map<UUID, Long> LOST_SIGHT = new HashMap<>();
    static final Map<UUID, Long> BEATEN = new HashMap<>();

    static void init() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer p) || !p.getItemInHand(hand).is(PatsanMod.BAT))
                return net.minecraft.world.InteractionResult.PASS;
            var tags = entity.getTags();
            if (!(tags.contains("patsan_walker") || tags.contains("patsan_gopnik") || tags.contains("patsan_resident")))
                return net.minecraft.world.InteractionResult.PASS;
            if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
                living.hurt(p.damageSources().playerAttack(p), tags.contains("patsan_gopnik") ? 10.0F : 7.0F);
            }
            long now = p.level().getGameTime();
            if (tags.contains("patsan_gopnik")) PatsanMod.say(p, "Ти вдарив гопніка битою!");
            else if (tags.contains("patsan_resident")) {
                PatsanMod.say(p, "Мешканець злякався та викликає поліцію!");
                startAlarm(p, now, "Мешканець викликав поліцію! У тебе 10 секунд!");
            } else if (now >= BEATEN.getOrDefault(entity.getUUID(), 0L)) {
                BEATEN.put(entity.getUUID(), now + 6000);
                int money = 25 + p.getRandom().nextInt(176);
                PatsanMod.money(p, money);
                PatsanMod.say(p, "З перехожого випало " + money + "$");
                if (p.getRandom().nextInt(100) < 35) startAlarm(p, now, "Свідок викликає поліцію! У тебе 10 секунд!");
            }
            return net.minecraft.world.InteractionResult.SUCCESS;
        });
        HOME = AttachmentRegistry.create(PatsanMod.id("home"), b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 0));
        HOME_UNTIL = AttachmentRegistry.create(PatsanMod.id("home_until"), b -> b.persistent(Codec.LONG).copyOnDeath().initializer(() -> 0L));
        RENTED = AttachmentRegistry.create(PatsanMod.id("rented"), b -> b.persistent(Codec.INT).initializer(() -> 0));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            ALARM.clear(); ALARM_ORIGIN.clear(); LAST_SEEN.clear(); LOST_SIGHT.clear(); BEATEN.clear(); Apt.POPULATED.clear();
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
                    PatsanMod.say(p, "Оренда квартири закінчилась.");
                }
                if (p.getAttachedOrCreate(City.JAIL) == 0 && !ALARM.containsKey(p.getUUID())) {
                    Long seed = apartmentSeed(o, p.blockPosition());
                    if (seed != null) {
                        boolean camera = Apt.hasCamera(seed);
                        boolean resident = Apt.hasResident(seed) && w.getEntitiesOfClass(Entity.class,
                            p.getBoundingBox().inflate(9), e -> e.getTags().contains("patsan_resident")).size() > 0;
                        if (camera) startAlarm(p, now, "Камера помітила тебе! Поліція буде через 10 секунд!");
                        else if (resident) startAlarm(p, now, "Мешканець помітив тебе! Поліція буде через 10 секунд!");
                    }
                }
                Long start = ALARM.get(p.getUUID());
                if (start == null) continue;
                long t = now - start;
                if (t < 200) continue; // 10 секунд на втечу
                String tag = "police_" + p.getUUID();
                if (t == 200) {
                    for (int i = 0; i < 2; i++) {
                        BlockPos spot = spawnSpot(w, p.blockPosition(), i);
                        Mob police = EntityType.VINDICATOR.spawn(w, spot, EntitySpawnReason.EVENT);
                        if (police != null) {
                            police.setCustomName(Component.literal("Міліція"));
                            police.setCustomNameVisible(true);
                            police.addTag(tag);
                            police.setTarget(p);
                        }
                    }
                    LAST_SEEN.put(p.getUUID(), p.blockPosition());
                    PatsanMod.say(p, "Стояти! Міліція! Тікай на 67 блоків або сховайся!");
                }
                BlockPos origin = ALARM_ORIGIN.getOrDefault(p.getUUID(), p.blockPosition());
                if (p.blockPosition().distSqr(origin) >= 67L * 67L) {
                    clearPolice(w, tag, p); clearAlarm(p); PatsanMod.say(p, "Ти відірвався від поліції!"); continue;
                }
                var police = w.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(110), e -> e.getTags().contains(tag));
                boolean caught = false, visible = false;
                for (Mob mob : police) {
                    if (mob.distanceToSqr(p) < 2.5) { caught = true; break; }
                    if (mob.hasLineOfSight(p)) {
                        visible = true; LAST_SEEN.put(p.getUUID(), p.blockPosition()); LOST_SIGHT.remove(p.getUUID());
                        mob.setTarget(p);
                    } else {
                        mob.setTarget(null);
                        BlockPos last = LAST_SEEN.get(p.getUUID());
                        if (last != null && mob.blockPosition().distSqr(last) > 4)
                            mob.getNavigation().moveTo(last.getX() + .5, last.getY(), last.getZ() + .5, 1.0);
                    }
                }
                if (caught) {
                    City.arrest(p); clearPolice(w, tag, p); clearAlarm(p);
                    PatsanMod.say(p, "Тебе спіймали! Ти у в'язниці на 120 секунд.");
                    continue;
                }
                if (!visible && !police.isEmpty()) {
                    long lost = LOST_SIGHT.computeIfAbsent(p.getUUID(), k -> now);
                    if (now - lost >= 400) {
                        clearPolice(w, tag, p); clearAlarm(p);
                        PatsanMod.say(p, "Поліція втратила твій слід. Ти сховався!");
                    }
                }
                if (police.isEmpty() && t > 240) {
                    clearAlarm(p); PatsanMod.say(p, "Поліція не знайшла тебе.");
                }
                if (t > 2400) { clearPolice(w, tag, p); clearAlarm(p); }
            }
        });
    }

    static void startAlarm(ServerPlayer p, long now, String message) {
        if (ALARM.containsKey(p.getUUID())) return;
        ALARM.put(p.getUUID(), now);
        ALARM_ORIGIN.put(p.getUUID(), p.blockPosition());
        PatsanMod.say(p, message);
    }

    static void clearAlarm(ServerPlayer p) {
        ALARM.remove(p.getUUID()); ALARM_ORIGIN.remove(p.getUUID());
        LAST_SEEN.remove(p.getUUID()); LOST_SIGHT.remove(p.getUUID());
    }

    static void clearPolice(ServerLevel w, String tag, ServerPlayer p) {
        w.getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(120), e -> e.getTags().contains(tag)).forEach(Entity::discard);
    }

    static Long apartmentSeed(BlockPos o, BlockPos p) {
        int rx = p.getX() - o.getX(), rz = p.getZ() - o.getZ();
        if (p.getY() - o.getY() < 1 || p.getY() - o.getY() > 36) return null;
        boolean core = rx >= 0 && rx <= 63 && rz >= 0 && rz <= 63;
        int u = Math.floorMod(rx, 64), v = Math.floorMod(rz, 64);
        for (int n = 0; n < 4; n++) {
            int x = u - Big.HOUSES[n][0], z = v - Big.HOUSES[n][1];
            if (x >= 1 && x <= 28 && z >= 1 && z <= 13) {
                long building = core ? (long)n : Big.seed(rx, rz, n);
                int floor = Math.max(0, (p.getY() - o.getY()) / 4);
                int col = x < 8 ? 0 : x < 17 ? 1 : 2;
                int side = z < 7 ? 0 : 1;
                if (floor >= Apt.floors(building)) return null;
                return Apt.roomSeed(building, floor, col, side);
            }
        }
        return null;
    }

    static BlockPos spawnSpot(ServerLevel w, BlockPos at, int i) {
        for (int d = 8; d >= 2; d--)
            for (int[] dir : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                BlockPos s = at.offset(dir[0] * d + i, 0, dir[1] * d);
                if (w.getBlockState(s).isAir() && w.getBlockState(s.above()).isAir() && !w.getBlockState(s.below()).isAir()) return s;
            }
        return at.offset(2 + i, 0, 0);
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
        if (p.getAttachedOrCreate(HOME) > 0) { PatsanMod.say(p, "У тебе вже є квартира."); return; }
        if ((w.getAttachedOrCreate(RENTED) & (1 << tier)) != 0) { PatsanMod.say(p, "Ця квартира зайнята."); return; }
        if (!Menus.pay(p, RENT[tier])) return;
        w.setAttached(RENTED, w.getAttachedOrCreate(RENTED) | (1 << tier));
        p.setAttached(HOME, tier + 1);
        p.setAttached(HOME_UNTIL, w.getGameTime() + 72000);
        BlockPos b = BlockPos.of(packed).offset(barrel(tier));
        if (w.getBlockEntity(b) instanceof Container c) { c.clearContent(); c.setChanged(); }
        PatsanMod.say(p, "Квартиру орендовано на годину. Бочка в ній тепер твоя.");
    }

    static void bank(ServerPlayer p) {
        List<Menus.Btn> list = new ArrayList<>();
        list.add(new Menus.Btn(10, Items.GOLD_INGOT, "Кредит 1000", "Повернути 1200 за 10 хвилин", q -> { PatsanMod.loan(q); bank(q); }));
        list.add(new Menus.Btn(11, Items.EMERALD, "Погасити борг", "Уся сума одразу", q -> { PatsanMod.repay(q); bank(q); }));
        String[] names = {"Квартира, 1 поверх", "Квартира, 3 поверх", "Квартира, 5 поверх"};
        for (int i = 0; i < 3; i++) {
            int tier = i;
            list.add(new Menus.Btn(13 + i, Items.OAK_DOOR, names[i], "Оренда на годину: " + RENT[i], q -> { rent(q, tier); bank(q); }));
        }
        list.add(new Menus.Btn(22, Items.COMPASS, "Додому", "Перейти в орендовану квартиру", q -> {
            int home = q.getAttachedOrCreate(HOME);
            Long packed = q.level().getAttached(City.ORIGIN);
            if (home == 0 || packed == null || q.getAttachedOrCreate(City.JAIL) > 0 || ALARM.containsKey(q.getUUID())) return;
            q.closeContainer();
            City.tp(q, BlockPos.of(packed).offset(12, FLOOR[home - 1] * 4 + 1, Big.HOUSES[0][1] + 4));
        }));
        Menus.open(p, "Банк", list);
    }
}
