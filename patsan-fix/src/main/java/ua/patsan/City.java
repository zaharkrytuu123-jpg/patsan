package ua.patsan;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

final class City {
    static AttachmentType<Long> ORIGIN, JAIL;
    static AttachmentType<Integer> BEST;
    static final Map<UUID, Long> RACES = new HashMap<>();

    static void init() {
        Big.init();
        ORIGIN = AttachmentRegistry.create(PatsanMod.id("origin"), b -> b.persistent(Codec.LONG));
        JAIL = AttachmentRegistry.create(PatsanMod.id("jail"), b -> b.persistent(Codec.LONG).copyOnDeath().initializer(() -> 0L));
        BEST = AttachmentRegistry.create(PatsanMod.id("best"), b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 0));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            ServerPlayer p = handler.getPlayer();
            p.getAttachedOrCreate(PatsanMod.MONEY);
            if (!p.getInventory().hasAnyMatching(s -> s.is(PatsanMod.PHONE))) PatsanMod.give(p, new ItemStack(PatsanMod.PHONE));
            if (server.overworld().getAttached(ORIGIN) == null && p.level() == server.overworld()) {
                build(p);
                toPlaza(p);
            }
        }));

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RACES.clear());

        CommandRegistrationCallback.EVENT.register((d, access, env) -> d.register(Commands.literal("patsan").executes(c -> {
            toPlaza(c.getSource().getPlayerOrException());
            return 1;
        })));

        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            var tags = entity.getTags();
            if (tags.stream().noneMatch(t -> t.startsWith("patsan_"))) return InteractionResult.PASS;
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.SUCCESS;
            if (tags.contains("patsan_bank")) Menus.bank(p);
            else if (tags.contains("patsan_pawn")) Menus.pawn(p);
            else if (tags.contains("patsan_shop")) Menus.shop(p);
            else if (tags.contains("patsan_race")) Menus.race(p);
            else if (tags.contains("patsan_gopnik")) {
                if (Menus.pay(p, 20)) PatsanMod.say(p, "Гопнік: Дякую за внесок на район.");
            } else if (tags.contains("patsan_walker")) PatsanMod.say(p, "Перехожий: Не затримуй, на зміну спізнююсь.");
            else {
                String[] lines = {"Шапку вдягни, бандит!", "У мої часи дроти з дахів не тягали.", "Їв сьогодні? Бачу, що ні.", "Я все бачу з вікна!"};
                PatsanMod.say(p, "Бабуся: " + lines[p.getRandom().nextInt(lines.length)]);
            }
            return InteractionResult.SUCCESS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerLevel w = server.overworld();
            Long packed = w.getAttached(ORIGIN);
            if (packed == null) return;
            BlockPos o = BlockPos.of(packed);
            long now = w.getGameTime();
            if (now % 12000 == 0) { refill(w, o); Big.refill(w, o); }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.level() != w) continue;
                // Гопники можуть кинутися на гравця; охоронець живе 8 секунд, щоб не спамити мобами.
                if (now % 100 == 0 && p.getAttachedOrCreate(JAIL) == 0) {
                    boolean nearbyGopnik = !w.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                        p.getBoundingBox().inflate(9), e -> e.getTags().contains("patsan_gopnik")).isEmpty();
                    String thugTag = "thug_guard_" + p.getUUID();
                    boolean guardExists = !w.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                        p.getBoundingBox().inflate(18), e -> e.getTags().contains(thugTag)).isEmpty();
                    if (nearbyGopnik && !guardExists) {
                        var thug = EntityType.VINDICATOR.spawn(w, p.blockPosition().offset(2, 0, 2), EntitySpawnReason.EVENT);
                        if (thug != null) { thug.setCustomName(Component.literal("Гопнік")); thug.addTag(thugTag); thug.setTarget(p); }
                    }
                }
                long until = p.getAttachedOrCreate(JAIL);
                if (until > 0) {
                    BlockPos cell = o.offset(58, 1, 22);
                    if (now >= until) { p.setAttached(JAIL, 0L); toPlaza(p); PatsanMod.say(p, "Тебе випустили."); }
                    else if (p.blockPosition().distSqr(cell) > 9) tp(p, cell);
                }
                Long start = RACES.get(p.getUUID());
                if (start != null) {
                    int ticks = (int) (now - start);
                    if (p.blockPosition().distSqr(o.offset(60, 1, 1)) <= 4) {
                        RACES.remove(p.getUUID());
                        int best = p.getAttachedOrCreate(BEST);
                        if (best == 0 || ticks < best) p.setAttached(BEST, ticks);
                        if (ticks <= 220) PatsanMod.money(p, 200);
                        PatsanMod.say(p, String.format("Фініш: %.1f с. %s", ticks / 20.0, ticks <= 220 ? "Перемога, +200!" : "Запізно."));
                    } else if (ticks > 600) RACES.remove(p.getUUID());
                }
            }
        });
    }

    static void tp(ServerPlayer p, BlockPos pos) { p.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5); }

    static void toPlaza(ServerPlayer p) {
        ServerLevel w = p.level();
        Long packed = w.getAttached(ORIGIN);
        if (packed == null || p.getAttachedOrCreate(JAIL) > 0) return;
        RACES.remove(p.getUUID());
        tp(p, BlockPos.of(packed).offset(31, 1, 39));
    }

    static void startRace(ServerPlayer p) {
        Long packed = p.level().getAttached(ORIGIN);
        if (packed == null || p.getAttachedOrCreate(JAIL) > 0) return;
        tp(p, BlockPos.of(packed).offset(2, 1, 1));
        RACES.put(p.getUUID(), p.level().getGameTime());
        PatsanMod.say(p, "Старт! Біжи на схід до золотого блоку.");
    }

    static void arrest(ServerPlayer p) {
        if (p.level().getAttached(ORIGIN) == null) return;
        RACES.remove(p.getUUID());
        p.setAttached(JAIL, p.level().getGameTime() + 2400);
        PatsanMod.say(p, "Міліція! 120 секунд у «Шаурмісті».");
    }

    static void set(ServerLevel w, BlockPos o, int x, int y, int z, Block b) { w.setBlock(o.offset(x, y, z), b.defaultBlockState(), 18); }

    static void box(ServerLevel w, BlockPos o, int x1, int y1, int z1, int x2, int y2, int z2, Block b) {
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) set(w, o, x, y, z, b);
    }

    static void ladder(ServerLevel w, BlockPos pos) {
        BlockState s = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH);
        w.setBlock(pos, s, 2);
    }

    static void npc(ServerLevel w, BlockPos pos, String name, String tag, String skin) {
        var server = w.getServer();
        String cmd = String.format("summon minecraft:mannequin %d %d %d {profile:{texture:\"patsan:entity/%s\"},immovable:1b,Invulnerable:1b,hide_description:1b,Tags:[\"%s\"],CustomName:\"%s\",CustomNameVisible:1b}",
            pos.getX(), pos.getY(), pos.getZ(), skin, tag, name);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(w).withSuppressedOutput(), cmd);
    }

    static void booth(ServerLevel w, BlockPos o, int x, int z, Block wall, int front) {
        box(w, o, x - 2, 1, z - 2, x + 2, 4, z + 2, wall);
        box(w, o, x - 1, 1, z - 1, x + 1, 3, z + 1, Blocks.AIR);
        box(w, o, x - 1, 1, z + 2 * front, x + 1, 3, z + 2 * front, Blocks.AIR);
        set(w, o, x, 4, z, Blocks.SEA_LANTERN);
    }

    static void build(ServerPlayer p) {
        ServerLevel w = p.level();
        int x0 = p.getBlockX() - 31, z0 = p.getBlockZ() - 31;
        int ground = w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()) - 1;
        ground = Math.max(ground, w.getMinY() + 10);
        BlockPos o = new BlockPos(x0, ground, z0);

        box(w, o, 0, -2, 0, 63, -1, 63, Blocks.STONE);
        box(w, o, 0, 0, 0, 63, 0, 63, Blocks.GRASS_BLOCK);
        box(w, o, 0, 1, 0, 63, 42, 63, Blocks.AIR);
        box(w, o, 30, 0, 0, 33, 0, 63, Blocks.GRAY_CONCRETE);
        box(w, o, 0, 0, 30, 63, 0, 33, Blocks.GRAY_CONCRETE);
        box(w, o, 0, 0, 0, 63, 0, 2, Blocks.GRAY_CONCRETE);
        set(w, o, 60, 0, 1, Blocks.GOLD_BLOCK);

        box(w, o, 21, 0, 21, 42, 0, 42, Blocks.STONE_BRICKS);
        box(w, o, 29, 1, 29, 34, 1, 34, Blocks.STONE_BRICKS);
        box(w, o, 30, 1, 30, 33, 1, 33, Blocks.WATER);
        for (int n = 0; n < 3; n++) {
            int[] h = Big.HOUSES[n];
            for (int i = 0; i < Apt.W; i++)
                for (int k = 0; k < Apt.D; k++)
                    for (int y = -6; y <= 37; y++) {
                        var s = Apt.block(i, y, k, n);
                        if (s != null) w.setBlock(o.offset(h[0] + i, y, h[1] + k), s, 18);
                    }
        }
        booth(w, o, 26, 27, Blocks.YELLOW_TERRACOTTA, 1);
        booth(w, o, 37, 27, Blocks.BROWN_TERRACOTTA, 1);
        booth(w, o, 26, 36, Blocks.GREEN_TERRACOTTA, -1);
        booth(w, o, 37, 36, Blocks.RED_TERRACOTTA, -1);

        // Склад із замкненими дверима (пограбування)
        box(w, o, 46, 1, 46, 54, 5, 54, Blocks.BRICKS);
        box(w, o, 47, 1, 47, 53, 4, 53, Blocks.AIR);
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        w.setBlock(o.offset(50, 1, 46), door, 2);
        w.setBlock(o.offset(50, 2, 46), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
        set(w, o, 50, 1, 52, Blocks.BARREL);
        set(w, o, 50, 4, 50, Blocks.SEA_LANTERN);

        // В'язниця
        box(w, o, 56, 0, 20, 60, 4, 24, Blocks.STONE_BRICKS);
        box(w, o, 57, 1, 21, 59, 3, 23, Blocks.AIR);
        set(w, o, 58, 4, 22, Blocks.SEA_LANTERN);

        // Бомбосховище під площею
        box(w, o, 21, -7, 23, 29, -2, 31, Blocks.STONE_BRICKS);
        box(w, o, 22, -6, 24, 28, -3, 30, Blocks.AIR);
        box(w, o, 24, -6, 24, 24, -1, 24, Blocks.STONE_BRICKS);
        for (int y = -6; y <= 0; y++) ladder(w, o.offset(24, y, 25));
        set(w, o, 25, -2, 27, Blocks.SEA_LANTERN);
        set(w, o, 27, -6, 29, Blocks.BARREL);

        npc(w, o.offset(26, 1, 27), "Банк", "patsan_bank", "bank");
        npc(w, o.offset(37, 1, 27), "Ломбард", "patsan_pawn", "pawn");
        npc(w, o.offset(26, 1, 36), "Магазин", "patsan_shop", "shop");
        npc(w, o.offset(37, 1, 36), "Перегони", "patsan_race", "race");
        npc(w, o.offset(27, 1, 32), "Баба Зіна", "patsan_babka", "babka");
        npc(w, o.offset(36, 1, 32), "Баба Галя", "patsan_babka", "babka");
        for (int i = 0; i < 3; i++) npc(w, o.offset(24 + i * 2, 1, 40), "Гопнік", "patsan_gopnik", "gopnik");
        npc(w, o.offset(34, 1, 40), "Перехожий", "patsan_walker", "walker");
        for (int i = 0; i < 6; i++) {
            npc(w, o.offset(5 + i * 10, 1, 32), "Перехожий", "patsan_walker", "walker");
            npc(w, o.offset(8 + i * 9, 1, 38), "Гопнік", "patsan_gopnik", "gopnik");
        }

        w.setAttached(ORIGIN, o.asLong());
        refill(w, o);
    }

    static void refill(ServerLevel w, BlockPos o) {
        for (int n = 0; n < 3; n++) Apt.loot(w, o.offset(Big.HOUSES[n][0], 0, Big.HOUSES[n][1]), n);
        fill(w, o.offset(27, -6, 29), new ItemStack(PatsanMod.MASK), new ItemStack(PatsanMod.WIRE, 6));
        fill(w, o.offset(50, 1, 52), new ItemStack(Items.GOLD_NUGGET, 8));
    }

    static void fill(ServerLevel w, BlockPos pos, ItemStack... loot) {
        if (!(w.getBlockEntity(pos) instanceof Container c)) return;
        c.clearContent();
        for (int i = 0; i < loot.length; i++) c.setItem(i, loot[i]);
        c.setChanged();
        var state = w.getBlockState(pos);
        w.sendBlockUpdated(pos, state, state, 3);
    }
}
