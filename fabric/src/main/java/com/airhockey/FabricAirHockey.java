package com.airhockey;

import com.airhockey.block.AirHockeyBlockEntity;
import com.airhockey.block.AirHockeyTableBlock;
import com.airhockey.block.CreativeTab;
import com.airhockey.block.DoublesTableBlock;
import com.airhockey.block.ScoreboardBlock;
import com.airhockey.block.ScoreboardBlockEntity;
import com.airhockey.net.ActionPayload;
import com.airhockey.net.LeaderboardPayload;
import com.airhockey.net.MalletPayload;
import com.airhockey.net.SeatPayload;
import com.airhockey.net.StakesPayload;
import com.airhockey.net.StatePayload;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class FabricAirHockey implements ModInitializer {
    @Override
    public void onInitialize() {
        AirHockeyTableBlock duel = registerBlock(AirHockey.TABLE_ID, AirHockeyTableBlock::new);
        AirHockeyTableBlock doubles = registerBlock(AirHockey.DOUBLES_ID, DoublesTableBlock::new);

        BlockEntityType<AirHockeyBlockEntity> type = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
                AirHockey.id(AirHockey.TABLE_ID),
                FabricBlockEntityTypeBuilder.create(AirHockeyBlockEntity::new, duel, doubles).build());
        AirHockey.TABLE_ENTITY = () -> type;

        ScoreboardBlock scoreboard = registerBlock(AirHockey.SCOREBOARD_ID, ScoreboardBlock::new);
        BlockEntityType<ScoreboardBlockEntity> scoreboardType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
                AirHockey.id(AirHockey.SCOREBOARD_ID),
                FabricBlockEntityTypeBuilder.create(ScoreboardBlockEntity::new, scoreboard).build());
        AirHockey.SCOREBOARD_ENTITY = () -> scoreboardType;

        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, AirHockey.id("tab"),
                FabricCreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.airhockey"))
                        .icon(() -> new ItemStack(duel))
                        .displayItems((parameters, output) -> {
                            for (ItemStack stack : CreativeTab.items(duel, doubles, scoreboard)) output.accept(stack);
                        })
                        .build());

        PayloadTypeRegistry.serverboundPlay().register(MalletPayload.TYPE, MalletPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ActionPayload.TYPE, ActionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SeatPayload.TYPE, SeatPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StatePayload.TYPE, StatePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StakesPayload.TYPE, StakesPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(LeaderboardPayload.TYPE, LeaderboardPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MalletPayload.TYPE,
                (payload, context) -> AirHockeyBlockEntity.onMallet(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE,
                (payload, context) -> AirHockeyBlockEntity.onAction(context.player(), payload));
    }

    private static <B extends Block> B registerBlock(String name, Function<BlockBehaviour.Properties, B> factory) {
        Identifier id = AirHockey.id(name);
        B block = Registry.register(BuiltInRegistries.BLOCK, id, factory.apply(
                AirHockey.tableProperties(BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id)))));
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey)));
        return block;
    }
}
