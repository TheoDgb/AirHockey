package com.airhockey;

import com.airhockey.client.AirHockeyClient;
import com.airhockey.client.AirHockeyRenderer;
import com.airhockey.client.ScoreboardRenderer;
import com.airhockey.net.LeaderboardPayload;
import com.airhockey.net.SeatPayload;
import com.airhockey.net.StakesPayload;
import com.airhockey.net.StatePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;

@Mod(value = AirHockey.MOD_ID, dist = Dist.CLIENT)
public class NeoForgeAirHockeyClient {
    private static final DependentDeferredRegister.BlockEntityRenderers RENDERERS =
            DependentDeferredRegister.createBlockEntityRenderers(AirHockey.MOD_ID);

    public NeoForgeAirHockeyClient(IEventBus modBus) {
        RENDERERS.registerRenderer(NeoForgeAirHockey.TABLE_ENTITY, AirHockeyRenderer::new);
        RENDERERS.registerRenderer(NeoForgeAirHockey.SCOREBOARD_ENTITY, ScoreboardRenderer::new);
        RENDERERS.register(modBus);
        modBus.addListener(NeoForgeAirHockeyClient::registerPayloadHandlers);
    }

    private static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(SeatPayload.TYPE, (payload, context) -> AirHockeyClient.onSeat(payload));
        event.register(StatePayload.TYPE, (payload, context) -> AirHockeyClient.onState(payload));
        event.register(StakesPayload.TYPE, (payload, context) -> AirHockeyClient.onStakes(payload));
        event.register(LeaderboardPayload.TYPE, (payload, context) -> AirHockeyClient.onLeaderboard(payload));
    }
}
