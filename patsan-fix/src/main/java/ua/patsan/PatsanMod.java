package ua.patsan;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;

public class PatsanMod implements ModInitializer {
    static Item PHONE, CROWBAR, WIRE, MASK, MASK_GP, MASK_PMK, MASK_RARE, BAT, IPHONE, KEYS, WALLET, CHAIN, PLAYER_K7, LOCKPICK;
    static AttachmentType<Integer> MONEY, DEBT;
    static AttachmentType<Long> DUE;

    static Identifier id(String p) { return Identifier.fromNamespaceAndPath("patsan", p); }

    static Item item(String name, int stack) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(stack)));
    }

    static Item mask(String name) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key).stacksTo(1)
            .equippable(net.minecraft.world.entity.EquipmentSlot.HEAD)));
    }

    @Override
    public void onInitialize() {
        PHONE = item("phone", 1);
        CROWBAR = item("crowbar", 1);
        WIRE = item("copper_wire", 64);
        MASK = mask("gas_mask");
        MASK_GP = mask("gas_mask_gp5");
        MASK_PMK = mask("gas_mask_pmk");
        MASK_RARE = mask("gas_mask_rare");
        BAT = item("bat", 1);
        IPHONE = item("iphone", 16);
        KEYS = item("keys", 16);
        WALLET = item("wallet", 16);
        CHAIN = item("gold_chain", 16);
        PLAYER_K7 = item("cassette_player", 16);
        LOCKPICK = item("lockpick", 16);
        Extra.init();
        MONEY = AttachmentRegistry.create(id("money"), b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 200)
            .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.targetOnly()));
        DEBT = AttachmentRegistry.create(id("debt"), b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 0));
        DUE = AttachmentRegistry.create(id("due"), b -> b.persistent(Codec.LONG).copyOnDeath().initializer(() -> 0L));

        City.init();
        Life.init();

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!player.getItemInHand(hand).is(PHONE)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) Menus.phone(p);
            return InteractionResult.SUCCESS;
        });

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var pos = hit.getBlockPos();
            var state = level.getBlockState(pos);
            if (player instanceof ServerPlayer p && state.getBlock() instanceof DoorBlock door) {
                if (!p.getItemInHand(hand).is(LOCKPICK) && !p.getItemInHand(hand).is(CROWBAR)) {
                    PatsanMod.say(p, "Двері замкнені. Потрібна відмичка.");
                    return InteractionResult.FAIL;
                }
                if (!level.isClientSide()) {
                    ItemStack tool = p.getItemInHand(hand);
                    if (tool.is(LOCKPICK)) tool.shrink(1);
                    door.setOpen(p, level, state, pos, !state.getValue(DoorBlock.OPEN));
                    Extra.crime(p, "Ти зламав замок! Поліція шукає тебе.");
                }
                return InteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer p && state.is(net.minecraft.world.level.block.Blocks.BARREL)) {
                if (!level.isClientSide()) Extra.crime(p, "Ти почав обшук бочки! Поліція шукає тебе.");
            }
            return InteractionResult.PASS;
        });

        // Колектори: кожні 2 хвилини після прострочення
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.tickCount % 2400 != 0 || p.getAttachedOrCreate(DEBT) == 0) continue;
                var level = p.level();
                if (level.getGameTime() < p.getAttachedOrCreate(DUE)) continue;
                for (int i = 0; i < 2; i++) {
                    var mob = EntityType.VINDICATOR.spawn(level, p.blockPosition().offset(6 + i, 0, 6), EntitySpawnReason.EVENT);
                    if (mob == null) continue;
                    mob.setCustomName(Component.literal("Колектор"));
                    mob.setTarget(p);
                }
                say(p, "Борг сам себе не поверне!");
            }
        });
    }

    static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), false); }

    static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    static void money(ServerPlayer p, int delta) { p.setAttached(MONEY, p.getAttachedOrCreate(MONEY) + delta); }

    static void loan(ServerPlayer p) {
        if (p.getAttachedOrCreate(DEBT) > 0) { say(p, "Спершу поверни старий борг."); return; }
        p.setAttached(DEBT, 1200);
        p.setAttached(DUE, p.level().getGameTime() + 12000);
        money(p, 1000);
    }

    static void repay(ServerPlayer p) {
        int debt = p.getAttachedOrCreate(DEBT);
        if (debt == 0) return;
        if (p.getAttachedOrCreate(MONEY) < debt) { say(p, "Не вистачає грошей."); return; }
        money(p, -debt);
        p.setAttached(DEBT, 0);
    }

    static void sell(ServerPlayer p, Item item, int price) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(item)) { inv.removeItem(i, 1); money(p, price); return; }
        }
        say(p, "У тебе немає цієї речі.");
    }

    static void buy(ServerPlayer p, Item item, int price) {
        if (p.getAttachedOrCreate(MONEY) < price) { say(p, "Не вистачає грошей."); return; }
        money(p, -price);
        give(p, new ItemStack(item));
    }
}
