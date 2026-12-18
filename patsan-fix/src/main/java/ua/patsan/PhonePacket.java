package ua.patsan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Клиент нажал M: просит сервер открыть телефон. */
record PhonePacket() implements CustomPacketPayload {
    static final CustomPacketPayload.Type<PhonePacket> TYPE = new CustomPacketPayload.Type<>(PatsanMod.id("phone"));
    static final StreamCodec<RegistryFriendlyByteBuf, PhonePacket> CODEC = StreamCodec.unit(new PhonePacket());

    @Override
    public CustomPacketPayload.Type<PhonePacket> type() { return TYPE; }
}
