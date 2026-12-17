package ua.patsan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Будинок 30x15: під'їзд зі сходами, 6 квартир на поверсі. 9-поверхівки мають бомбосховище. */
final class Apt {
    static final int W = 30, D = 15;

    static BlockState of(Block b) { return b.defaultBlockState(); }

    static long mix(long s) {
        s = (s ^ (s >>> 30)) * 0xbf58476d1ce4e5b9L;
        s = (s ^ (s >>> 27)) * 0x94d049bb133111ebL;
        return (s ^ (s >>> 31)) & Long.MAX_VALUE;
    }

    static int floors(long seed) { return mix(seed) % 3 == 0 ? 9 : 5; }

    static BlockState door(Block b, Direction f, boolean upper) {
        return of(b).setValue(DoorBlock.FACING, f).setValue(DoorBlock.HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    /** null = блок не належить будинку. y=0 це рівень землі. */
    static BlockState block(int x, int y, int z, long seed) {
        if (x < 0 || x >= W || z < 0 || z >= D) return null;
        int floors = floors(seed), top = floors * 4;
        if (y < 0) {
            if (floors != 9 || y < -6) return null;
            if (x == 14 && y == -2 && z == 1 && hasCamera(seed))
                return of(Blocks.OBSERVER).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.SOUTH);
            return bunker(x, y, z);
        }
        if (y > top + 1) return null;
        if (y == top + 1) return of(x == 13 && z == 7 ? Blocks.BARREL : Blocks.AIR);
        int ly = y % 4;
        int roomCol = x < 8 ? 0 : x < 17 ? 1 : 2;
        int roomSide = z < 7 ? 0 : 1;
        int roomX0 = roomCol == 0 ? 1 : roomCol == 1 ? 9 : 18;
        int roomWidth = roomCol == 2 ? 7 : roomCol == 1 ? 8 : 7;
        int roomFloor = y / 4;
        if (y > 0 && ly == 2 && x == roomX0 + roomWidth - 2
            && z == (roomSide == 0 ? 2 : 12)
            && hasCamera(roomSeed(seed, roomFloor, roomCol, roomSide)))
            return of(Blocks.OBSERVER).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,
                roomSide == 0 ? Direction.SOUTH : Direction.NORTH);
        if (floors == 9 && x == 28 && z == 13 && y == 0) return ladder();
        // сходи
        if ((x == 27 || x == 28) && z >= 2 && z <= 5) {
            int i = z - 1;
            if (y >= i && y <= top && (y - i) % 4 == 0)
                return of(Blocks.STONE_BRICK_STAIRS).setValue(StairBlock.FACING, Direction.SOUTH);
            if (ly == 0 && y > 0 && i <= 3) return of(Blocks.AIR);
        }
        if (ly == 0) return of(y == 0 || y == top || x >= 25 || z == 7 ? Blocks.SMOOTH_STONE : planks(seed, x, y, z));
        if (x == 0 || x == W - 1 || z == 0 || z == D - 1) {
            if (x == W - 1 && z == 7 && y <= 2) return door(Blocks.OAK_DOOR, Direction.WEST, y == 2);
            boolean window = ly == 2 && (z == 0 || z == D - 1) && x % 4 >= 2 && x < 24;
            return of(window ? Blocks.GLASS : floors == 9 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.BRICKS);
        }
        if (x >= 25) {
            if (x == 25) return of(z == 7 ? Blocks.AIR : Blocks.WHITE_TERRACOTTA);
            if (floors == 9 && y <= 3 && z == 11) return x == 27 && y <= 2 ? door(Blocks.IRON_DOOR, Direction.SOUTH, y == 2) : of(Blocks.STONE_BRICKS);
            return of(Blocks.AIR);
        }
        if (z == 7) return of(x == 12 && ly == 3 ? Blocks.SEA_LANTERN : Blocks.AIR);
        int col = x < 8 ? 0 : x < 17 ? 1 : 2;
        if (z == 6 || z == 8) {
            int dx = col == 0 ? 4 : col == 1 ? 12 : 21;
            if (x == dx && ly <= 2) return door(Blocks.SPRUCE_DOOR, z == 6 ? Direction.SOUTH : Direction.NORTH, ly == 2);
            return of(Blocks.WHITE_TERRACOTTA);
        }
        if (x == 8 || x == 17) return of(Blocks.WHITE_TERRACOTTA);
        return furniture(x, y, z, seed, col);
    }

    static long flat(long seed, int x, int y, int z) {
        int col = x < 8 ? 0 : x < 17 ? 1 : 2;
        return mix(seed * 31 + (y / 4) * 6 + col * 2 + (z > 7 ? 1 : 0) + 1);
    }

    static Block planks(long seed, int x, int y, int z) {
        Block[] p = {Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.BIRCH_PLANKS, Blocks.DARK_OAK_PLANKS};
        return p[(int) (flat(seed, x, y, z) % 4)];
    }

    static BlockState furniture(int x, int y, int z, long seed, int col) {
        long r = flat(seed, x, y, z);
        int x0 = col == 0 ? 1 : col == 1 ? 9 : 18, width = col == 2 ? 7 : col == 1 ? 8 : 7;
        int lx = x - x0, lz = z < 7 ? z - 1 : 13 - z, ly = y % 4; // lz=0 біля вікна
        if ((r >> 3 & 1) == 1) lx = width - 1 - lx;
        if (ly == 3) return of(lx == 3 && lz == 2 ? Blocks.SEA_LANTERN : Blocks.AIR);
        Block[] beds = {Blocks.RED_BED, Blocks.BLUE_BED, Blocks.GREEN_BED, Blocks.WHITE_BED, Blocks.BROWN_BED, Blocks.YELLOW_BED};
        Block[] rugs = {Blocks.RED_CARPET, Blocks.BLUE_CARPET, Blocks.GREEN_CARPET, Blocks.BROWN_CARPET, Blocks.GRAY_CARPET, Blocks.ORANGE_CARPET};
        Block[] big = {Blocks.BOOKSHELF, Blocks.JUKEBOX, Blocks.NOTE_BLOCK, Blocks.LOOM, Blocks.BARREL};
        Block[] kitchen = {Blocks.FURNACE, Blocks.SMOKER, Blocks.CRAFTING_TABLE, Blocks.CAULDRON};
        Block[] plants = {Blocks.POTTED_POPPY, Blocks.POTTED_CACTUS, Blocks.POTTED_FERN, Blocks.AIR};
        if (ly == 1 && lx == 0 && lz <= 1) {
            return of(beds[(int) (r % 6)]).setValue(BedBlock.FACING, z < 7 ? Direction.NORTH : Direction.SOUTH)
                .setValue(BedBlock.PART, lz == 0 ? BedPart.HEAD : BedPart.FOOT);
        }
        if (lx == width - 1 && lz <= (r >> 5 & 1) + 1 && ly <= (r >> 7 & 1) + 1) return of(big[(int) ((r >> 9) % 5)]);
        if (ly != 1) return of(Blocks.AIR);
        if (lz == 4 && lx == width - 1) return of(Blocks.BARREL);
        if (lz == 4 && lx <= 1) return of(kitchen[(int) ((r >> (12 + lx * 2)) % 4)]);
        if (lz == 0 && lx == 2 + (r >> 17 & 1)) return of(plants[(int) ((r >> 19) % 4)]);
        if (lx == width - 3 && lz == 3) return of(Blocks.OAK_FENCE);
        if (lx == width - 2 && lz == 3) return of(Blocks.OAK_STAIRS).setValue(StairBlock.FACING, (r >> 3 & 1) == 1 ? Direction.WEST : Direction.EAST);
        if (lx >= 2 && lx <= 3 + (r >> 21 & 1) && lz >= 1 && lz <= 2) return of(rugs[(int) ((r >> 23) % 6)]);
        return of(Blocks.AIR);
    }

    static BlockState ladder() { return of(Blocks.LADDER).setValue(LadderBlock.FACING, Direction.WEST); }

    // Рідкісні події генеруються окремо для кожної квартири.
    static long roomSeed(long seed, int floor, int col, int side) {
        return mix(seed + floor * 1009L + col * 101L + side * 17L + 1);
    }
    static boolean hasCamera(long seed) { return mix(seed + 99) % 100 < 7; }
    static boolean hasResident(long seed) { return mix(seed + 199) % 100 < 11; }

    static final int[] SHELVES = {4, 6, 8, 10, 18, 20, 22, 24};

    static BlockState bunker(int x, int y, int z) {
        if (x == 28 && z == 13) return y == -6 ? of(Blocks.STONE_BRICKS) : ladder();
        if (y == -6) return of(Blocks.SMOOTH_STONE);
        if (y == -1) return of(Blocks.STONE_BRICKS);
        if (x == 0 || x == W - 1 || z == 0 || z == D - 1)
            return of(y == -5 ? Blocks.GREEN_TERRACOTTA : y == -4 ? Blocks.GREEN_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE);
        if (z == 1 && y == -4)
            for (int s : SHELVES) if (s == x)
                return of(Blocks.SPRUCE_SHELF).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        if (z == 12 && (y == -5 || y == -3) && x >= 3 && x <= 22 && x % 5 != 2) return of(Blocks.SPRUCE_SLAB);
        if (x == 14 && z >= 2 && z <= 5 && y <= -4) return of(Blocks.IRON_BARS);
        if (y == -5 && z == 10 && (x == 6 || x == 7)) return of(Blocks.CAULDRON);
        if (x == 8 && z == 4 && y == -5) return of(Blocks.BARREL);
        if (x % 6 == 3 && z == 7 && y == -2) return of(Blocks.SEA_LANTERN);
        return of(Blocks.AIR);
    }

    static final java.util.Set<Long> POPULATED = new java.util.HashSet<>();

    static void loot(ServerLevel w, BlockPos base, long seed) {
        if (POPULATED.add(base.asLong())) {
            for (int floor = 0; floor < floors(seed); floor++) for (int col = 0; col < 3; col++) for (int side = 0; side < 2; side++) {
                long room = roomSeed(seed, floor, col, side);
                if (!hasResident(room)) continue;
                int x = col == 0 ? 3 : col == 1 ? 12 : 21;
                int z = side == 0 ? 3 : 11;
                City.npc(w, base.offset(x, floor * 4 + 1, z), "Мешканець", "patsan_resident", "walker");
            }
        }
        City.fill(w, base.offset(13, floors(seed) * 4 + 1, 7), new ItemStack(PatsanMod.WIRE, 4));
        if (floors(seed) == 9) {
            City.fill(w, base.offset(8, -5, 4), new ItemStack(PatsanMod.WIRE, 6));
            for (int s : SHELVES) City.fill(w, base.offset(s, -4, 1), mask(w), ItemStack.EMPTY, ItemStack.EMPTY);
        }
        for (int f = 0; f < floors(seed); f++)
            for (int col = 0; col < 3; col++)
                for (int z : new int[]{5, 9}) {
                    int x0 = col == 0 ? 1 : col == 1 ? 9 : 18, width = col == 1 ? 8 : 7;
                    int y = f * 4 + 1;
                    boolean mirrored = (flat(seed, x0, y, z) >> 3 & 1) == 1;
                    BlockPos at = base.offset(mirrored ? x0 : x0 + width - 1, y, z);
                    if (rented(w, at)) continue;
                    City.fill(w, at, random(w), random(w));
                }
    }

    static boolean rented(ServerLevel w, BlockPos at) {
        Long packed = w.getAttached(City.ORIGIN);
        if (packed == null) return false;
        int mask = w.getAttachedOrCreate(Extra.RENTED);
        for (int t = 0; t < 3; t++)
            if ((mask & (1 << t)) != 0 && BlockPos.of(packed).offset(Extra.barrel(t)).equals(at)) return true;
        return false;
    }

    static ItemStack mask(ServerLevel w) {
        int r = w.random.nextInt(100);
        return r < 40 ? ItemStack.EMPTY : new ItemStack(r < 65 ? PatsanMod.MASK : r < 83 ? PatsanMod.MASK_GP : r < 96 ? PatsanMod.MASK_PMK : PatsanMod.MASK_RARE);
    }

    static ItemStack random(ServerLevel w) {
        int roll = w.random.nextInt(100), i = roll < 2 ? 0 : roll < 5 ? 1 : roll < 10 ? 2 : 3 + w.random.nextInt(Menus.LOOT.length - 3);
        return new ItemStack(Menus.LOOT[i]);
    }
}
