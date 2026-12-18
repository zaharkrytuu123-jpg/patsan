package ua.patsan;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер -> клиент: открыть экран (список карточек или сетка приложений телефона). style -1 = закрыть. */
record UiPacket(int token, int style, String title, List<String> lines, List<Card> cards) implements CustomPacketPayload {
    record Card(String icon, String name, String info, String label) {}

    static final CustomPacketPayload.Type<UiPacket> TYPE = new CustomPacketPayload.Type<>(PatsanMod.id("ui"));
    static final StreamCodec<RegistryFriendlyByteBuf, UiPacket> CODEC = StreamCodec.ofMember(UiPacket::write, UiPacket::read);

    void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(token);
        buf.writeVarInt(style + 1);
        buf.writeUtf(title);
        buf.writeVarInt(lines.size());
        for (String s : lines) buf.writeUtf(s);
        buf.writeVarInt(cards.size());
        for (Card c : cards) { buf.writeUtf(c.icon()); buf.writeUtf(c.name()); buf.writeUtf(c.info()); buf.writeUtf(c.label()); }
    }

    static UiPacket read(RegistryFriendlyByteBuf buf) {
        int token = buf.readVarInt(), style = buf.readVarInt() - 1;
        String title = buf.readUtf();
        List<String> lines = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) lines.add(buf.readUtf());
        List<Card> cards = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) cards.add(new Card(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf()));
        return new UiPacket(token, style, title, lines, cards);
    }

    @Override
    public CustomPacketPayload.Type<UiPacket> type() { return TYPE; }
}
