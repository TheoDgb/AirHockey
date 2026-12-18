package com.airhockey.net;

import com.airhockey.AirHockey;
import com.airhockey.game.TableSpec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** Serveur vers joueurs assis, à chaque changement : mise de chaque place et qui est prêt (un bit par place). */
public record StakesPayload(BlockPos pos, List<ItemStack> items, int ready) implements CustomPacketPayload {
    public static final Type<StakesPayload> TYPE = new Type<>(AirHockey.id("stakes"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StakesPayload> CODEC =
            StreamCodec.of((buf, p) -> p.write(buf), StakesPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(items.size());
        for (ItemStack stack : items) ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
        buf.writeByte(ready);
    }

    private static StakesPayload read(RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int count = buf.readByte();
        if (count < 0 || count > TableSpec.MAX_SEATS) throw new IllegalArgumentException("Nombre de mises invalide : " + count);
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < count; i++) items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        return new StakesPayload(pos, items, buf.readByte());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
