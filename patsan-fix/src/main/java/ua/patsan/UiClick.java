package ua.patsan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Клиент -> сервер: нажата карточка (index >= 0) или экран закрыт (index = -1). */
record UiClick(int token, int index) implements CustomPacketPayload {
    static final CustomPacketPayload.Type<UiClick> TYPE = new CustomPacketPayload.Type<>(PatsanMod.id("ui_click"));
    static final StreamCodec<RegistryFriendlyByteBuf, UiClick> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, UiClick::token, ByteBufCodecs.VAR_INT, UiClick::index, UiClick::new);

    @Override
    public CustomPacketPayload.Type<UiClick> type() { return TYPE; }
}
