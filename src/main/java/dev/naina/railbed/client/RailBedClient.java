package dev.naina.railbed.client;

import dev.naina.railbed.RailBedMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class RailBedClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(RailBedMod.RAIL_BED_ENTITY, RailBedEntityRenderer::new);
        RailBedDebug.initialize();
    }
}
