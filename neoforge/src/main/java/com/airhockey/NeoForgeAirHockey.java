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
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(AirHockey.MOD_ID)
public class NeoForgeAirHockey {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AirHockey.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AirHockey.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AirHockey.MOD_ID);

    static final DeferredBlock<AirHockeyTableBlock> TABLE =
            BLOCKS.registerBlock(AirHockey.TABLE_ID, AirHockeyTableBlock::new, AirHockey::tableProperties);
    static final DeferredBlock<DoublesTableBlock> DOUBLES =
            BLOCKS.registerBlock(AirHockey.DOUBLES_ID, DoublesTableBlock::new, AirHockey::tableProperties);
    static final DeferredItem<Item> DOUBLES_ITEM =
            ITEMS.registerItem(AirHockey.DOUBLES_ID, properties -> new BlockItem(DOUBLES.get(), properties));
    static final DeferredItem<Item> TABLE_ITEM =
            ITEMS.registerItem(AirHockey.TABLE_ID, properties -> new BlockItem(TABLE.get(), properties));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AirHockeyBlockEntity>> TABLE_ENTITY =
            BLOCK_ENTITIES.register(AirHockey.TABLE_ID, () -> new BlockEntityType<>(AirHockeyBlockEntity::new, TABLE.get(), DOUBLES.get()));

    static final DeferredBlock<ScoreboardBlock> SCOREBOARD =
            BLOCKS.registerBlock(AirHockey.SCOREBOARD_ID, ScoreboardBlock::new, AirHockey::tableProperties);
    static final DeferredItem<Item> SCOREBOARD_ITEM =
            ITEMS.registerItem(AirHockey.SCOREBOARD_ID, properties -> new BlockItem(SCOREBOARD.get(), properties));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ScoreboardBlockEntity>> SCOREBOARD_ENTITY =
            BLOCK_ENTITIES.register(AirHockey.SCOREBOARD_ID, () -> new BlockEntityType<>(ScoreboardBlockEntity::new, SCOREBOARD.get()));

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AirHockey.MOD_ID);

    static {
        TABS.register("tab", () -> CreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.airhockey"))
                        .icon(() -> new ItemStack(TABLE.get()))
                        .displayItems((parameters, output) -> {
                            for (ItemStack stack : CreativeTab.items(TABLE.get(), DOUBLES.get(), SCOREBOARD.get())) output.accept(stack);
                        })
                        .build());
    }

    public NeoForgeAirHockey(IEventBus modBus) {
        AirHockey.SCOREBOARD_ENTITY = SCOREBOARD_ENTITY;
        AirHockey.TABLE_ENTITY = TABLE_ENTITY;
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        modBus.addListener(NeoForgeAirHockey::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(MalletPayload.TYPE, MalletPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) AirHockeyBlockEntity.onMallet(player, payload);
        });
        registrar.playToServer(ActionPayload.TYPE, ActionPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) AirHockeyBlockEntity.onAction(player, payload);
        });
        // Les réactions côté client sont déclarées dans NeoForgeAirHockeyClient.
        registrar.playToClient(SeatPayload.TYPE, SeatPayload.CODEC);
        registrar.playToClient(StatePayload.TYPE, StatePayload.CODEC);
        registrar.playToClient(StakesPayload.TYPE, StakesPayload.CODEC);
        registrar.playToClient(LeaderboardPayload.TYPE, LeaderboardPayload.CODEC);
    }
}
