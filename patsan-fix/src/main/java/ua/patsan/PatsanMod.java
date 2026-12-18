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
import net.minecraft.world.entity.Entity;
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
        DEBT = AttachmentRegistry.create(id("debt"), b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 0)
            .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.targetOnly()));
        DUE = AttachmentRegistry.create(id("due"), b -> b.persistent(Codec.LONG).copyOnDeath().initializer(() -> 0L)
            .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate.targetOnly()));

        Quests.init();
        City.init();
        Life.init();

        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playC2S().register(PhonePacket.TYPE, PhonePacket.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playC2S().register(UiClick.TYPE, UiClick.CODEC);
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(UiPacket.TYPE, UiPacket.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(UiClick.TYPE, (payload, ctx) -> Menus.click(ctx.player(), payload));
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(PhonePacket.TYPE, (payload, ctx) -> {
            ServerPlayer p = ctx.player();
            if (p.getInventory().hasAnyMatching(s -> s.is(PHONE))) Menus.phone(p);
            else say(p, "У тебя нет телефона.");
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!player.getItemInHand(hand).is(PHONE)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) Menus.phone(p);
            return InteractionResult.SUCCESS;
        });

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            var pos = hit.getBlockPos();
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof DoorBlock door) {
                // Открытую дверь всегда можно закрыть, а дверь своей съёмной квартиры ломать не нужно.
                if (state.getValue(DoorBlock.OPEN) || Extra.ownsDoor(p, pos)) {
                    door.setOpen(p, level, state, pos, !state.getValue(DoorBlock.OPEN));
                    return InteractionResult.SUCCESS;
                }
                ItemStack tool = p.getMainHandItem().is(LOCKPICK) || p.getMainHandItem().is(CROWBAR) ? p.getMainHandItem() : p.getOffhandItem();
                if (!tool.is(LOCKPICK) && !tool.is(CROWBAR)) {
                    PatsanMod.say(p, "Дверь заперта. Нужна отмычка.");
                    return InteractionResult.FAIL;
                }
                if (tool.is(LOCKPICK)) { tool.shrink(1); Quests.event(p, "lockpick"); }
                door.setOpen(p, level, state, pos, true);
                Extra.crime(p, "Ты взломал замок! Милиция ищет тебя.");
                return InteractionResult.SUCCESS;
            }
            if (state.is(net.minecraft.world.level.block.Blocks.BARREL) && !Extra.ownsBarrel(p, pos))
                Extra.crime(p, "Ты начал обыск бочки! Милиция ищет тебя.");
            return InteractionResult.PASS;
        });

        // Коллекторы: каждые 2 минуты после просрочки
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.tickCount % 2400 != 0 || p.getAttachedOrCreate(DEBT) == 0) continue;
                var level = p.level();
                if (level.getGameTime() < p.getAttachedOrCreate(DUE)) continue;
                String tag = collectorTag(p);
                if (!level.getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(64), e -> e.getTags().contains(tag)).isEmpty()) continue;
                for (int i = 0; i < 2; i++) {
                    var mob = EntityType.VINDICATOR.spawn(level, p.blockPosition().offset(6 + i, 0, 6), EntitySpawnReason.EVENT);
                    if (mob == null) continue;
                    mob.addTag(tag);
                    mob.setCustomName(Component.literal("Коллектор"));
                    mob.setTarget(p);
                }
                say(p, "Долг сам себя не вернёт!");
            }
        });
    }

    static String fmt(int n) {
        String s = String.valueOf(Math.abs(n)), out = "";
        for (int i = 0; i < s.length(); i++) { if (i > 0 && (s.length() - i) % 3 == 0) out += " "; out += s.charAt(i); }
        return (n < 0 ? "-" : "") + out;
    }

    static String collectorTag(ServerPlayer p) { return "collector_" + p.getUUID(); }

    static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), false); }

    static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    static void money(ServerPlayer p, int delta) { p.setAttached(MONEY, p.getAttachedOrCreate(MONEY) + delta); }

    static void loan(ServerPlayer p) {
        if (p.getAttachedOrCreate(DEBT) > 0) { say(p, "Сначала верни старый долг."); return; }
        p.setAttached(DEBT, 1200);
        p.setAttached(DUE, p.level().getGameTime() + 12000);
        money(p, 1000);
    }

    static void repay(ServerPlayer p) {
        int debt = p.getAttachedOrCreate(DEBT);
        if (debt == 0) return;
        if (p.getAttachedOrCreate(MONEY) < debt) { say(p, "Не хватает денег."); return; }
        money(p, -debt);
        p.setAttached(DEBT, 0);
        String tag = collectorTag(p);
        p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(128), e -> e.getTags().contains(tag)).forEach(Entity::discard);
    }

    static void sell(ServerPlayer p, Item item, int price) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(item)) { inv.removeItem(i, 1); money(p, price); Quests.event(p, "sell"); return; }
        }
        say(p, "У тебя нет этой вещи.");
    }

    static void buy(ServerPlayer p, Item item, int price) {
        if (p.getAttachedOrCreate(MONEY) < price) { say(p, "Не хватает денег."); return; }
        money(p, -price);
        give(p, new ItemStack(item));
    }
}
