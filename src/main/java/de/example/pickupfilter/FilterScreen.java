package de.example.pickupfilter;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class FilterScreen extends Screen {
    // Tiefenschiefer, Redstone, Smaragd
    static final int BG = 0xFF1C1D21, SURFACE = 0xFF2B2D33, HOVER = 0xFF404450, LINE = 0xFF4A4D55,
            TEXT = 0xFFF2F1EA, MUTED = 0xFF9C9EA6, RED = 0xFFE5484D, GREEN = 0xFF2FBF7A;
    private static final String[] TABS = {"Blöcke", "Items", "Inventar", "Blockiert"};
    private static int tab = 0;

    private final Screen parent;
    private final List<Item> shown = new ArrayList<>();
    private EditBox search;
    private int x, y, w, h, cols, gx, gy, gw, gh;
    private float scroll, target, knob;
    private long opened, lastFrame;
    private boolean dragging, confirmClear;

    public FilterScreen(Screen parent) {
        super(Component.literal("Pickup Filter"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        w = Math.min(320, width - 8);
        h = Math.min(232, height - 8);
        x = (width - w) / 2;
        y = (height - h) / 2;
        cols = (w - 28) / 22;
        gw = cols * 22;
        gx = x + (w - gw - 6) / 2;
        gy = y + 82;
        gh = h - 112;
        String old = search == null ? "" : search.getValue();
        search = new EditBox(font, x + 33, y + 44, w - 48, 10, Component.literal("Suche"));
        search.setBordered(false);
        search.setHint(Component.literal("Name oder ID suchen").withStyle(ChatFormatting.DARK_GRAY));
        search.setValue(old);
        search.setResponder(s -> refresh(true));
        addRenderableWidget(search);
        if (opened == 0) {
            opened = lastFrame = Util.getMillis();
            knob = Config.enabled ? 1 : 0;
        }
        refresh(false);
    }

    private void refresh(boolean toTop) {
        shown.clear();
        String q = search.getValue().toLowerCase(Locale.ROOT).trim();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            boolean inTab = switch (tab) {
                case 0 -> item instanceof BlockItem;
                case 1 -> !(item instanceof BlockItem);
                case 2 -> minecraft.player.getInventory().countItem(item) > 0;
                default -> Config.has(item);
            };
            if (inTab && (q.isEmpty() || Config.id(item).contains(q)
                    || new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q))) {
                shown.add(item);
            }
        }
        if (toTop) scroll = target = 0;
    }

    static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private float maxScroll() {
        return Math.max(0, (shown.size() + cols - 1) / cols * 22 - gh);
    }

    private int thumb() {
        return Math.max(14, (int) (gh * gh / (gh + maxScroll())));
    }

    private Item itemAt(double mx, double my) {
        if (!in(mx, my, gx, gy, gw, gh)) return null;
        int i = (int) (my - gy + scroll) / 22 * cols + (int) (mx - gx) / 22;
        return i < shown.size() ? shown.get(i) : null;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        long now = Util.getMillis();
        float speed = Math.min(1, (now - lastFrame) / 60f);
        lastFrame = now;
        float t = 1 - Math.min(1, (now - opened) / 200f);
        target = Mth.clamp(target, 0, maxScroll());
        scroll += (target - scroll) * speed;
        knob += ((Config.enabled ? 1 : 0) - knob) * speed;

        renderBlurredBackground(partial);
        g.fill(0, 0, width, height, 0x90090A0C);
        g.pose().pushPose();
        g.pose().translate(0, t * t * t * 16, 0);
        drawPanel(g, mouseX, mouseY);
        drawGrid(g, mouseX, mouseY);
        for (Renderable r : renderables) r.render(g, mouseX, mouseY, partial);
        g.pose().popPose();

        Item item = itemAt(mouseX, mouseY);
        if (item != null) {
            boolean blocked = Config.has(item);
            List<Component> tip = List.of(
                    new ItemStack(item).getHoverName(),
                    Component.literal(Config.id(item)).withStyle(ChatFormatting.DARK_GRAY),
                    Component.literal(blocked ? "Klicken: wieder einsammeln" : "Klicken: nicht mehr einsammeln")
                            .withStyle(blocked ? ChatFormatting.GREEN : ChatFormatting.RED));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
        }
    }

    private void drawPanel(GuiGraphics g, int mx, int my) {
        box(g, x + 2, y + 4, w, h, 0x70000000);
        box(g, x - 1, y - 1, w + 2, h + 2, 0xFF000000);
        box(g, x, y, w, h, LINE);
        box(g, x + 1, y + 2, w - 2, h - 4, BG);

        g.renderItem(new ItemStack(Items.HOPPER), x + 11, y + 11);
        g.drawString(font, title.copy().withStyle(ChatFormatting.BOLD), x + 33, y + 10, TEXT, false);
        int n = Config.BLOCKED.size();
        String status = !Config.enabled ? "Pausiert, du sammelst alles ein"
                : n == 0 ? "Klick an, was liegen bleiben soll" : "Blockiert: " + n;
        g.drawString(font, status, x + 33, y + 22, Config.enabled ? MUTED : RED, false);

        // Schalter
        int sx = x + w - 42;
        box(g, sx, y + 13, 32, 14, Config.enabled ? GREEN : LINE);
        box(g, sx + 2 + Math.round(knob * 18), y + 15, 10, 10, TEXT);

        // Suche
        box(g, x + 10, y + 38, w - 20, 20, search.isFocused() ? TEXT : LINE);
        box(g, x + 11, y + 39, w - 22, 18, 0xFF121316);
        g.renderItem(new ItemStack(Items.SPYGLASS), x + 13, y + 40);

        // Reiter
        int tw = (w - 20) / 4;
        for (int i = 0; i < 4; i++) {
            int tx = x + 10 + i * tw;
            boolean active = i == tab, hover = in(mx, my, tx, y + 62, tw - 2, 16);
            box(g, tx, y + 62, tw - 2, 16, active ? TEXT : hover ? HOVER : SURFACE);
            g.drawString(font, TABS[i], tx + (tw - 2 - font.width(TABS[i])) / 2, y + 66, active ? BG : TEXT, false);
        }

        // Fusszeile
        int fy = y + h - 23;
        g.fill(x + 10, fy - 4, x + w - 10, fy - 3, SURFACE);
        boolean local = minecraft.hasSingleplayerServer();
        g.drawString(font, local ? "Bleibt am Boden liegen" : "Wird sofort wieder rausgeworfen",
                x + 12, fy + 5, MUTED, false);
        int bx = x + w - 86;
        box(g, bx, fy, 76, 18, confirmClear || in(mx, my, bx, fy, 76, 18) ? RED : SURFACE);
        String label = confirmClear ? "Sicher?" : "Alle erlauben";
        g.drawString(font, label, bx + (76 - font.width(label)) / 2, fy + 5, TEXT, false);
    }

    private void drawGrid(GuiGraphics g, int mx, int my) {
        Item hovered = itemAt(mx, my);
        g.enableScissor(gx, gy, gx + gw, gy + gh);
        for (int i = 0; i < shown.size(); i++) {
            int cx = gx + i % cols * 22, cy = gy + i / cols * 22 - Math.round(scroll);
            if (cy + 22 < gy || cy > gy + gh) continue;
            Item item = shown.get(i);
            boolean blocked = Config.has(item), hover = item == hovered;
            // Slot mit Kante wie im Inventar
            g.fill(cx + 1, cy + 1, cx + 21, cy + 21, hover ? TEXT : 0xFF101114);
            g.fill(cx + 2, cy + 2, cx + 21, cy + 21, hover ? TEXT : LINE);
            g.fill(cx + 2, cy + 2, cx + 20, cy + 20, blocked ? 0xFF5C2327 : hover ? HOVER : SURFACE);
            g.renderItem(new ItemStack(item), cx + 3, cy + 3);
            if (blocked) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                box(g, cx + 12, cy + 12, 9, 9, RED);
                for (int d = 0; d < 5; d++) {
                    g.fill(cx + 14 + d, cy + 14 + d, cx + 15 + d, cy + 15 + d, TEXT);
                    g.fill(cx + 18 - d, cy + 14 + d, cx + 19 - d, cy + 15 + d, TEXT);
                }
                g.pose().popPose();
            }
        }
        g.disableScissor();

        if (shown.isEmpty()) {
            String empty = !search.getValue().isEmpty() ? "Nichts gefunden"
                    : tab == 3 ? "Noch nichts blockiert" : "Hier ist noch nichts";
            g.drawCenteredString(font, empty, x + w / 2, gy + gh / 2 - 4, MUTED);
        }
        float max = maxScroll();
        if (max > 0) {
            int th = thumb();
            box(g, gx + gw + 2, gy, 4, gh, SURFACE);
            box(g, gx + gw + 2, gy + Math.round((gh - th) * scroll / max), 4, th, dragging ? TEXT : MUTED);
        }
    }

    private boolean done() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        Config.save();
        return true;
    }

    private void drag(double my) {
        int th = thumb();
        float pos = (float) (my - gy - th / 2f) / Math.max(1, gh - th);
        target = scroll = Mth.clamp(pos, 0, 1) * maxScroll();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        boolean wasConfirm = confirmClear;
        confirmClear = false;
        setFocused(null);
        if (button != 0) return super.mouseClicked(mx, my, button);
        if (in(mx, my, x + 10, y + 38, w - 20, 20)) {
            setFocused(search);
            super.mouseClicked(mx, my, button);
            return true;
        }
        if (in(mx, my, x + w - 42, y + 13, 32, 14)) {
            Config.enabled = !Config.enabled;
            return done();
        }
        int tw = (w - 20) / 4;
        for (int i = 0; i < 4; i++) {
            if (in(mx, my, x + 10 + i * tw, y + 62, tw - 2, 16)) {
                tab = i;
                refresh(true);
                return done();
            }
        }
        if (in(mx, my, x + w - 86, y + h - 23, 76, 18)) {
            if (wasConfirm) {
                Config.BLOCKED.clear();
                refresh(false);
            } else {
                confirmClear = true;
            }
            return done();
        }
        if (maxScroll() > 0 && in(mx, my, gx + gw, gy, 9, gh)) {
            dragging = true;
            drag(my);
            return true;
        }
        Item item = itemAt(mx, my);
        if (item != null) {
            Config.toggle(item);
            if (tab == 3) refresh(false);
            return done();
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(mx, my, button, dx, dy);
        drag(my);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        target = Mth.clamp(target - (float) sy * 33, 0, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (!search.isFocused() && minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
