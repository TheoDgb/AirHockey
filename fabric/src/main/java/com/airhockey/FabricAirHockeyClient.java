package com.airhockey;

import com.airhockey.block.ScoreboardBlockEntity;
import com.airhockey.client.AirHockeyClient;
import com.airhockey.client.AirHockeyRenderer;
import com.airhockey.client.ScoreboardRenderer;
import com.airhockey.net.LeaderboardPayload;
import com.airhockey.net.SeatPayload;
import com.airhockey.net.StakesPayload;
import com.airhockey.net.StatePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Registry;

public class FabricAirHockeyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BlockEntityRendererProvider<?, ?> renderer = renderer();
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, AirHockey.id(AirHockey.TABLE_ID), renderer);
        BlockEntityRendererProvider<?, ?> scoreboard = scoreboardRenderer();
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, AirHockey.id(AirHockey.SCOREBOARD_ID), scoreboard);
        ClientPlayNetworking.registerGlobalReceiver(SeatPayload.TYPE, (payload, context) -> AirHockeyClient.onSeat(payload));
        ClientPlayNetworking.registerGlobalReceiver(StatePayload.TYPE, (payload, context) -> AirHockeyClient.onState(payload));
        ClientPlayNetworking.registerGlobalReceiver(StakesPayload.TYPE, (payload, context) -> AirHockeyClient.onStakes(payload));
        ClientPlayNetworking.registerGlobalReceiver(LeaderboardPayload.TYPE, (payload, context) -> AirHockeyClient.onLeaderboard(payload));
    }

    private static BlockEntityRendererProvider<com.airhockey.block.AirHockeyBlockEntity, AirHockeyRenderer.State> renderer() {
        return AirHockeyRenderer::new;
    }

    private static BlockEntityRendererProvider<ScoreboardBlockEntity, ScoreboardRenderer.State> scoreboardRenderer() {
        return ScoreboardRenderer::new;
    }
}
