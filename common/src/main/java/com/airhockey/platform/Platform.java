package com.airhockey.platform;

import java.util.ServiceLoader;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Le peu de choses que Fabric et NeoForge font différemment pendant le jeu. */
public interface Platform {
    Platform INSTANCE = ServiceLoader.load(Platform.class, Platform.class.getClassLoader())
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Air Hockey: couche loader introuvable"));

    void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

    /** À n'appeler que côté client. */
    void sendToServer(CustomPacketPayload payload);
}
