package de.example.pickupfilter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Knopf rechts unten neben dem Inventar. Wandert mit, wenn das Rezeptbuch aufgeht. */
class FilterButton extends AbstractButton {
    private final AbstractContainerScreen<?> screen;

    FilterButton(AbstractContainerScreen<?> screen) {
        super(0, 0, 22, 22, Component.literal("Pickup Filter"));
        this.screen = screen;
        setTooltip(Tooltip.create(Component.translatable("pickupfilter.button")));
        place();
    }

    private void place() {
        setX(screen.getGuiLeft() + screen.getXSize() + 3);
        setY(screen.getGuiTop() + screen.getYSize() - 24);
    }

    @Override
    public void onPress() {
        Minecraft.getInstance().setScreen(new FilterScreen(screen));
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        place();
        boolean hover = isHoveredOrFocused();
        FilterScreen.box(g, getX(), getY(), 22, 22, hover ? FilterScreen.TEXT : 0xFF000000);
        FilterScreen.box(g, getX() + 1, getY() + 1, 20, 20, hover ? FilterScreen.HOVER : FilterScreen.SURFACE);
        g.renderItem(new ItemStack(Items.HOPPER), getX() + 3, getY() + 3);
        int n = Config.current().items.size();
        if (n > 0 && Config.enabled) {
            var font = Minecraft.getInstance().font;
            String text = String.valueOf(n);
            int w = font.width(text) + 5;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            FilterScreen.box(g, getX() + 25 - w, getY() - 4, w, 11, FilterScreen.RED);
            g.drawString(font, text, getX() + 28 - w, getY() - 2, FilterScreen.TEXT, false);
            g.pose().popPose();
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
