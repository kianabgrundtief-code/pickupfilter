package de.example.pickupfilter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;

@Mod(value = "pickupfilter", dist = Dist.CLIENT)
public class PickupFilter {
    private static final KeyMapping OPEN = new KeyMapping(
            "key.pickupfilter.open", InputConstants.KEY_V, "key.categories.pickupfilter");

    public PickupFilter(IEventBus modBus) {
        Config.load();
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(OPEN));

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (OPEN.consumeClick()) {
                if (mc.player != null && mc.screen == null) mc.setScreen(new FilterScreen(null));
            }
            AutoDrop.tick();
        });

        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            if (e.getScreen() instanceof InventoryScreen || e.getScreen() instanceof CreativeModeInventoryScreen) {
                e.addListener(new FilterButton((AbstractContainerScreen<?>) e.getScreen()));
            }
        });

        // Einzelwelt / LAN-Host: Aufheben direkt im eingebauten Server verhindern
        NeoForge.EVENT_BUS.addListener((ItemEntityPickupEvent.Pre e) -> {
            if (e.getPlayer() instanceof ServerPlayer p
                    && p.getServer().isSingleplayerOwner(p.getGameProfile())
                    && Config.blocks(e.getItemEntity().getItem().getItem())) {
                e.setCanPickup(TriState.FALSE);
            }
        });
    }
}
