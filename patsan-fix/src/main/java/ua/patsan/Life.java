package ua.patsan;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;

/** Ходьба прохожих, гопников и бабушек; уборка семян и саженцев. */
final class Life {
    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerLevel w = server.overworld();
            if (w.getAttached(City.ORIGIN) == null) return;
            var walkers = new HashSet<Entity>();
            for (ServerPlayer p : w.players()) {
                walkers.addAll(w.getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(48), e -> {
                    var t = e.getTags();
                    return t.contains("patsan_walker") || t.contains("patsan_gopnik") || t.contains("patsan_babka");
                }));
                if (w.getGameTime() % 20 == 0) {
                    for (ItemEntity item : w.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(96), i -> {
                        var s = i.getItem();
                        return s.is(Items.WHEAT_SEEDS) || s.is(ItemTags.SAPLINGS) || s.is(Items.STICK);
                    })) item.discard();
                }
            }
            for (Entity e : walkers) {
                if (e.getTags().contains("patsan_gopnik") && fight(w, e)) continue;
                walk(w, e);
            }
        });
    }

    static final java.util.Set<UUID> ANGRY = new HashSet<>();
    static final Map<UUID, Long> NEXT_HIT = new HashMap<>();

    /** Гопник замечает игрока на 6 блоках, гонится и бьёт раз в секунду. Возвращает true, если дерётся. */
    static boolean fight(ServerLevel w, Entity e) {
        ServerPlayer target = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : w.players()) {
            if (p.isCreative() || p.isSpectator() || p.isDeadOrDying() || p.getAttachedOrCreate(City.JAIL) > 0) continue;
            double d = e.distanceToSqr(p);
            if (d < best) { best = d; target = p; }
        }
        UUID id = e.getUUID();
        if (target == null || best > (ANGRY.contains(id) ? 196 : 36)) { ANGRY.remove(id); return false; }
        if (ANGRY.add(id)) PatsanMod.say(target, "Гопник: Эй, ты! Иди сюда!");
        Extra.chase(w, e, target, 0.17);
        long now = w.getGameTime();
        if (best < 3.5 && now >= NEXT_HIT.getOrDefault(id, 0L)) {
            NEXT_HIT.put(id, now + 20);
            if (e instanceof net.minecraft.world.entity.LivingEntity le) {
                le.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                target.hurtServer(w, w.damageSources().mobAttack(le), 2.0f);
            } else target.hurtServer(w, w.damageSources().generic(), 2.0f);
        }
        return true;
    }

    static void walk(ServerLevel w, Entity e) {
        float yaw = e.getYRot();
        double rad = Math.toRadians(yaw), dx = -Math.sin(rad), dz = Math.cos(rad);
        BlockPos ahead = BlockPos.containing(e.getX() + dx * 0.6, e.getY(), e.getZ() + dz * 0.6);
        boolean free = w.isLoaded(ahead) && w.getBlockState(ahead).isAir() && w.getBlockState(ahead.above()).isAir()
            && !w.getBlockState(ahead.below()).isAir();
        if (!free || w.random.nextInt(200) == 0) yaw = w.random.nextInt(4) * 90;
        else e.setPos(e.getX() + dx * 0.07, e.getY(), e.getZ() + dz * 0.07);
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }
}
