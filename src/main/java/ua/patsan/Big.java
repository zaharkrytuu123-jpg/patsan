package ua.patsan;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Місто 3000x3000: чанки добудовуються навколо гравців, по одному за тик. */
final class Big {
    static final int HALF = 1500, RADIUS = 8;
    static final int[][] HOUSES = {{4, 6}, {46, 6}, {4, 46}, {46, 46}};
    static AttachmentType<Boolean> DONE;

    static void init() {
        DONE = AttachmentRegistry.create(PatsanMod.id("chunk_done"), b -> b.persistent(Codec.BOOL));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerLevel w = server.overworld();
            Long packed = w.getAttached(City.ORIGIN);
            if (packed == null) return;
            BlockPos o = BlockPos.of(packed);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.level() == w && buildNearest(w, o, p.getBlockX() >> 4, p.getBlockZ() >> 4)) return;
            }
        });
    }

    static boolean inside(BlockPos o, int x, int z) {
        return Math.abs(x - o.getX() - 31) <= HALF && Math.abs(z - o.getZ() - 31) <= HALF;
    }

    static boolean buildNearest(ServerLevel w, BlockPos o, int cx, int cz) {
        for (int r = 0; r <= RADIUS; r++)
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int x = cx + dx, z = cz + dz;
                    if (!inside(o, x * 16 + 8, z * 16 + 8) || !w.hasChunk(x, z)) continue;
                    var chunk = w.getChunk(x, z);
                    if (chunk.getAttached(DONE) != null) continue;
                    for (int i = 0; i < 16; i++)
                        for (int k = 0; k < 16; k++) column(w, o, x * 16 + i, z * 16 + k);
                    chunk.setAttached(DONE, true);
                    return true;
                }
        return false;
    }

    static void column(ServerLevel w, BlockPos o, int x, int z) {
        int rx = x - o.getX(), rz = z - o.getZ();
        if (!inside(o, x, z) || (rx >= 0 && rx <= 63 && rz >= 0 && rz <= 63)) return; // центр уже збудований
        int u = Math.floorMod(rx, 64), v = Math.floorMod(rz, 64);
        int top = Math.max(w.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - o.getY(), 22);
        boolean road = (u >= 30 && u <= 33) || (v >= 30 && v <= 33);
        for (int y = -8; y <= top; y++) {
            BlockState s;
            if (y < 0) s = Blocks.STONE.defaultBlockState();
            else if (y == 0) s = (road ? Blocks.GRAY_CONCRETE : Blocks.GRASS_BLOCK).defaultBlockState();
            else s = block(u, y, v);
            BlockPos pos = new BlockPos(x, o.getY() + y, z);
            if (w.getBlockState(pos) != s) w.setBlock(pos, s, 2);
        }
        for (int[] h : HOUSES)
            if (u == h[0] + 7 && v == h[1] + 4)
                City.fill(w, new BlockPos(x, o.getY() + 17, z), new ItemStack(PatsanMod.WIRE, 4));
    }

    static BlockState block(int u, int y, int v) {
        for (int[] h : HOUSES) {
            int i = u - h[0], k = v - h[1];
            if (i < 0 || i > 13 || k < 0 || k > 8) continue;
            if (y == 17 && i == 7 && k == 4) return Blocks.BARREL.defaultBlockState();
            if (y > 16) break;
            if (i == 1 && k == 1) return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH);
            boolean wall = i == 0 || i == 13 || k == 0 || k == 8;
            if (k == 8 && (i == 6 || i == 7) && y <= 2) return Blocks.AIR.defaultBlockState();
            if (wall && (k == 0 || k == 8) && y % 4 == 2 && i >= 2 && i <= 12 && (i - 2) % 3 < 2) return Blocks.GLASS.defaultBlockState();
            if (wall) return Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
            if (i == 7 && k == 4 && y % 4 == 3) return Blocks.SEA_LANTERN.defaultBlockState();
            return (y % 4 == 0 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.AIR).defaultBlockState();
        }
        return Blocks.AIR.defaultBlockState();
    }

    static void refill(ServerLevel w, BlockPos o) {
        for (ServerPlayer p : w.players()) {
            int gx = Math.floorDiv(p.getBlockX() - o.getX(), 64), gz = Math.floorDiv(p.getBlockZ() - o.getZ(), 64);
            for (int a = gx - 2; a <= gx + 2; a++)
                for (int b = gz - 2; b <= gz + 2; b++) {
                    if (a == 0 && b == 0) continue;
                    for (int[] h : HOUSES) {
                        BlockPos pos = o.offset(a * 64 + h[0] + 7, 17, b * 64 + h[1] + 4);
                        if (w.isLoaded(pos)) City.fill(w, pos, new ItemStack(PatsanMod.WIRE, 4));
                    }
                }
        }
    }
}
