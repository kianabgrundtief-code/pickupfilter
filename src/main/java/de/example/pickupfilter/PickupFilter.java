package de.example.pickupfilter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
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

    private static final KeyMapping QUICK = new KeyMapping(
            "key.pickupfilter.quick", InputConstants.KEY_B, "key.categories.pickupfilter");
    private static final KeyMapping NEXT = new KeyMapping(
            "key.pickupfilter.profile", InputConstants.KEY_N, "key.categories.pickupfilter");

    public PickupFilter(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(QUICK);
            e.register(NEXT);
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> Config.loadForCurrentWorld());

        // Taste B ueber einem Item im Inventar
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Pre e) -> {
            if (e.getScreen() instanceof AbstractContainerScreen<?> screen
                    && !(screen.getFocused() instanceof EditBox)
                    && QUICK.matches(e.getKeyCode(), e.getScanCode())) {
                Slot slot = screen.getSlotUnderMouse();
                if (slot != null && slot.hasItem()) {
                    Config.toggle(slot.getItem().getItem());
                    Config.save();
                    Minecraft.getInstance().getSoundManager()
                            .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    e.setCanceled(true);
                }
            }
        });

        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent e) -> {
            if (Config.current().items.contains(Config.id(e.getItemStack().getItem()))) {
                e.getToolTip().add(Component.translatable(Config.current().whitelist
                        ? "pickupfilter.mark.allowed" : "pickupfilter.mark.blocked").withStyle(ChatFormatting.GRAY));
            }
        });
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(OPEN));

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (OPEN.consumeClick()) {
                if (mc.player != null && mc.screen == null) mc.setScreen(new FilterScreen(null));
            }
            while (NEXT.consumeClick()) {
                if (mc.player == null) continue;
                Config.active = (Config.active + 1) % 3;
                Config.save();
                mc.player.displayClientMessage(Component.translatable("pickupfilter.profile." + Config.NAMES[Config.active]), true);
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
                    && p.getInventory().countItem(e.getItemEntity().getItem().getItem())
                    >= Config.cap(e.getItemEntity().getItem().getItem())) {
                e.setCanPickup(TriState.FALSE);
            }
        });
    }
}
