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
    static final int[][] HOUSES = {{0, 4}, {34, 4}, {0, 45}, {34, 45}};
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

    static long seed(int rx, int rz, int n) {
        return Math.floorDiv(rx, 64) * 73856093L ^ Math.floorDiv(rz, 64) * 19349663L ^ (n + 7);
    }

    static void column(ServerLevel w, BlockPos o, int x, int z) {
        int rx = x - o.getX(), rz = z - o.getZ();
        if (!inside(o, x, z) || (rx >= 0 && rx <= 63 && rz >= 0 && rz <= 63)) return;
        int u = Math.floorMod(rx, 64), v = Math.floorMod(rz, 64);
        int top = Math.max(w.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - o.getY(), 40);
        boolean road = (u >= 30 && u <= 33) || (v >= 30 && v <= 33);
        for (int y = -8; y <= top; y++) {
            BlockState s = (y < 0 ? Blocks.STONE : y > 0 ? Blocks.AIR : road ? Blocks.GRAY_CONCRETE : Blocks.GRASS_BLOCK).defaultBlockState();
            for (int n = 0; n < 4; n++) {
                BlockState part = Apt.block(u - HOUSES[n][0], y, v - HOUSES[n][1], seed(rx, rz, n));
                if (part != null) s = part;
            }
            BlockPos pos = new BlockPos(x, o.getY() + y, z);
            if (w.getBlockState(pos) != s) w.setBlock(pos, s, 18);
        }
        for (int n = 0; n < 4; n++)
            if (u == HOUSES[n][0] + 13 && v == HOUSES[n][1] + 7)
                Apt.loot(w, new BlockPos(x - 13, o.getY(), z - 7), seed(rx, rz, n));
        int[][] people = {{24, 27}, {12, 36}, {50, 27}, {31, 50}, {32, 14}, {40, 36}, {10, 27}, {56, 36}};
        for (int n = 0; n < people.length; n++)
            if (u == people[n][0] && v == people[n][1])
                City.npc(w, new BlockPos(x, o.getY() + 1, z), n < 5 ? "Перехожий" : "Гопнік",
                    n < 5 ? "patsan_walker" : "patsan_gopnik", n < 5 ? "walker" : "gopnik");
    }

    static void refill(ServerLevel w, BlockPos o) {
        for (ServerPlayer p : w.players()) {
            int gx = Math.floorDiv(p.getBlockX() - o.getX(), 64), gz = Math.floorDiv(p.getBlockZ() - o.getZ(), 64);
            for (int a = gx - 2; a <= gx + 2; a++)
                for (int c = gz - 2; c <= gz + 2; c++) {
                    if (a == 0 && c == 0) continue;
                    for (int n = 0; n < 4; n++) {
                        BlockPos base = o.offset(a * 64 + HOUSES[n][0], 0, c * 64 + HOUSES[n][1]);
                        if (w.isLoaded(base)) Apt.loot(w, base, seed(a * 64, c * 64, n));
                    }
                }
        }
    }
}
