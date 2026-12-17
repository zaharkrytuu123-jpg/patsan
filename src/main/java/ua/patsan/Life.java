package ua.patsan;

import java.util.HashSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;

/** Ходьба перехожих, гопніків і бабусь; прибирання насіння та саджанців. */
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
            for (Entity e : walkers) walk(w, e);
        });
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
