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
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

public class FilterScreen extends Screen {
    // Tiefenschiefer, Redstone, Smaragd
    static final int BG = 0xFF1C1D21, SURFACE = 0xFF2B2D33, HOVER = 0xFF404450, LINE = 0xFF4A4D55,
            TEXT = 0xFFF2F1EA, MUTED = 0xFF9C9EA6, RED = 0xFFE5484D, GREEN = 0xFF2FBF7A;
    private static final String[] TABS = {"tab.blocks", "tab.items", "tab.inventory", "tab.listed", "tab.groups"};
    private static int tab = 0;

    private record Group(String key, Item icon, Predicate<Item> test) {}

    private static Predicate<Item> tag(TagKey<Item> tag) {
        return item -> new ItemStack(item).is(tag);
    }

    private static Predicate<Item> of(Item... items) {
        return Set.of(items)::contains;
    }

    private static final List<Group> GROUPS = List.of(
            new Group("saplings", Items.OAK_SAPLING, tag(ItemTags.SAPLINGS)),
            new Group("logs", Items.OAK_LOG, tag(ItemTags.LOGS)),
            new Group("planks", Items.OAK_PLANKS, tag(ItemTags.PLANKS)),
            new Group("wool", Items.WHITE_WOOL, tag(ItemTags.WOOL)),
            new Group("flowers", Items.POPPY, tag(ItemTags.FLOWERS)),
            new Group("stone", Items.COBBLESTONE, of(Items.STONE, Items.COBBLESTONE, Items.GRANITE, Items.DIORITE,
                    Items.ANDESITE, Items.DEEPSLATE, Items.COBBLED_DEEPSLATE, Items.TUFF)),
            new Group("seeds", Items.WHEAT_SEEDS, of(Items.WHEAT_SEEDS, Items.BEETROOT_SEEDS, Items.MELON_SEEDS,
                    Items.PUMPKIN_SEEDS, Items.TORCHFLOWER_SEEDS)),
            new Group("mobs", Items.ROTTEN_FLESH, of(Items.ROTTEN_FLESH, Items.BONE, Items.STRING,
                    Items.SPIDER_EYE, Items.GUNPOWDER, Items.ARROW)));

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
        gy = y + 102;
        gh = h - 132;
        String old = search == null ? "" : search.getValue();
        search = new EditBox(font, x + 33, y + 64, w - 48, 10, Component.literal(tr("search")));
        search.setBordered(false);
        search.setHint(Component.literal(tr("search.hint")).withStyle(ChatFormatting.DARK_GRAY));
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
                case 3 -> Config.current().items.contains(Config.id(item))
                        || Config.current().limits.containsKey(Config.id(item));
                default -> false;
            };
            if (inTab && (q.isEmpty() || Config.id(item).contains(q)
                    || new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q))) {
                shown.add(item);
            }
        }
        if (toTop) scroll = target = 0;
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("pickupfilter." + key, args).getString();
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

    private int groupAt(double mx, double my) {
        for (int i = 0; tab == 4 && i < GROUPS.size(); i++) {
            if (in(mx, my, x + 10 + i % 2 * ((w - 18) / 2), gy + i / 2 * 22, (w - 22) / 2, 20)) return i;
        }
        return -1;
    }

    private List<Item> members(Group group) {
        return BuiltInRegistries.ITEM.stream().filter(group.test()).toList();
    }

    private Item itemAt(double mx, double my) {
        if (tab == 4 || !in(mx, my, gx, gy, gw, gh)) return null;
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
            Integer limit = Config.current().limits.get(Config.id(item));
            List<Component> tip = List.of(
                    new ItemStack(item).getHoverName(),
                    Component.literal(Config.id(item)).withStyle(ChatFormatting.DARK_GRAY),
                    Component.literal(tr("tip.click")).withStyle(ChatFormatting.GRAY),
                    Component.literal(limit == null ? tr("tip.limit") : tr("tip.max", limit))
                            .withStyle(ChatFormatting.GREEN));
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
        int n = Config.current().items.size();
        String status = !Config.enabled ? tr("status.paused")
                : n == 0 ? tr(Config.current().whitelist ? "status.only" : "status.empty") : tr(Config.current().whitelist ? "status.allowed" : "status.count", n);
        g.drawString(font, status, x + 33, y + 22, Config.enabled ? MUTED : RED, false);

        // Schalter
        int sx = x + w - 42;
        box(g, sx, y + 13, 32, 14, Config.enabled ? GREEN : LINE);
        box(g, sx + 2 + Math.round(knob * 18), y + 15, 10, 10, TEXT);

        // Profile und Modus
        for (int i = 0; i < 3; i++) {
            chip(g, mx, my, x + 10 + i * 64, y + 38, 62, tr("profile." + Config.NAMES[i]), i == Config.active);
        }
        chip(g, mx, my, x + w - 98, y + 38, 88, tr(Config.current().whitelist ? "mode.white" : "mode.black"), false);

        // Suche
        box(g, x + 10, y + 58, w - 20, 20, search.isFocused() ? TEXT : LINE);
        box(g, x + 11, y + 59, w - 22, 18, 0xFF121316);
        g.renderItem(new ItemStack(Items.SPYGLASS), x + 13, y + 60);

        int tw = (w - 20) / 5;
        for (int i = 0; i < 5; i++) chip(g, mx, my, x + 10 + i * tw, y + 82, tw - 2, tr(TABS[i]), i == tab);

        int fy = y + h - 23;
        g.fill(x + 10, fy - 4, x + w - 10, fy - 3, SURFACE);
        g.drawString(font, tr("footer.hint"), x + 12, fy + 5, MUTED, false);
        chip(g, mx, my, x + w - 154, fy, 46, tr("copy"), false);
        chip(g, mx, my, x + w - 106, fy, 46, tr("paste"), false);
        chip(g, mx, my, x + w - 58, fy, 48, tr(confirmClear ? "confirm" : "clear"), confirmClear);
    }

    private void chip(GuiGraphics g, int mx, int my, int cx, int cy, int cw, String label, boolean active) {
        box(g, cx, cy, cw, 16, active ? TEXT : in(mx, my, cx, cy, cw, 16) ? HOVER : SURFACE);
        String text = font.plainSubstrByWidth(label, cw - 2);
        g.drawString(font, text, cx + (cw - font.width(text)) / 2, cy + 4, active ? BG : TEXT, false);
    }

    private void drawGrid(GuiGraphics g, int mx, int my) {
        if (tab == 4) {
            for (int i = 0; i < GROUPS.size(); i++) {
                Group group = GROUPS.get(i);
                int cx = x + 10 + i % 2 * ((w - 18) / 2), cy = gy + i / 2 * 22, cw = (w - 22) / 2;
                boolean all = members(group).stream().allMatch(m -> Config.current().items.contains(Config.id(m)));
                box(g, cx, cy, cw, 20, all ? (Config.current().whitelist ? 0xFF1F5C42 : 0xFF5C2327)
                        : i == groupAt(mx, my) ? HOVER : SURFACE);
                g.renderItem(new ItemStack(group.icon()), cx + 3, cy + 2);
                g.drawString(font, tr("group." + group.key()), cx + 24, cy + 6, TEXT, false);
            }
            return;
        }
        Item hovered = itemAt(mx, my);
        g.enableScissor(gx, gy, gx + gw, gy + gh);
        for (int i = 0; i < shown.size(); i++) {
            int cx = gx + i % cols * 22, cy = gy + i / cols * 22 - Math.round(scroll);
            if (cy + 22 < gy || cy > gy + gh) continue;
            Item item = shown.get(i);
            boolean blocked = Config.current().items.contains(Config.id(item)), hover = item == hovered;
            boolean white = Config.current().whitelist;
            Integer limit = Config.current().limits.get(Config.id(item));
            // Slot mit Kante wie im Inventar
            g.fill(cx + 1, cy + 1, cx + 21, cy + 21, hover ? TEXT : 0xFF101114);
            g.fill(cx + 2, cy + 2, cx + 21, cy + 21, hover ? TEXT : LINE);
            g.fill(cx + 2, cy + 2, cx + 20, cy + 20, blocked ? (white ? 0xFF1F5C42 : 0xFF5C2327) : hover ? HOVER : SURFACE);
            g.renderItem(new ItemStack(item), cx + 3, cy + 3);
            if (limit != null) {
                g.pose().pushPose();
                g.pose().translate(cx + 3, cy + 3, 210);
                g.pose().scale(0.6F, 0.6F, 1);
                box(g, 0, 0, font.width(String.valueOf(limit)) + 3, 11, GREEN);
                g.drawString(font, String.valueOf(limit), 2, 2, TEXT, false);
                g.pose().popPose();
            }
            if (blocked && !white) {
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

        if (shown.isEmpty() && tab != 4) {
            String empty = !search.getValue().isEmpty() ? tr("grid.none")
                    : tab == 3 ? tr("grid.no_listed") : tr("grid.empty");
            g.drawCenteredString(font, empty, x + w / 2, gy + gh / 2 - 4, MUTED);
        }
        float max = tab == 4 ? 0 : maxScroll();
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
        Item item = itemAt(mx, my);
        if (button == 1 && item != null) {
            Config.cycleLimit(item);
            if (tab == 3) refresh(false);
            return done();
        }
        if (button != 0) return super.mouseClicked(mx, my, button);
        if (in(mx, my, x + 10, y + 58, w - 20, 20)) {
            setFocused(search);
            super.mouseClicked(mx, my, button);
            return true;
        }
        if (in(mx, my, x + w - 42, y + 13, 32, 14)) {
            Config.enabled = !Config.enabled;
            return done();
        }
        for (int i = 0; i < 3; i++) {
            if (in(mx, my, x + 10 + i * 64, y + 38, 62, 16)) {
                Config.active = i;
                refresh(true);
                return done();
            }
        }
        if (in(mx, my, x + w - 98, y + 38, 88, 16)) {
            Config.current().whitelist = !Config.current().whitelist;
            return done();
        }
        int tw = (w - 20) / 5;
        for (int i = 0; i < 5; i++) {
            if (in(mx, my, x + 10 + i * tw, y + 82, tw - 2, 16)) {
                tab = i;
                refresh(true);
                return done();
            }
        }
        int fy = y + h - 23;
        if (in(mx, my, x + w - 154, fy, 46, 16)) {
            minecraft.keyboardHandler.setClipboard(Config.current().export());
            return done();
        }
        if (in(mx, my, x + w - 106, fy, 46, 16)) {
            Config.current().read(minecraft.keyboardHandler.getClipboard());
            refresh(true);
            return done();
        }
        if (in(mx, my, x + w - 58, fy, 48, 16)) {
            if (wasConfirm) {
                Config.current().items.clear();
                Config.current().limits.clear();
                refresh(false);
            } else {
                confirmClear = true;
            }
            return done();
        }
        int gi = groupAt(mx, my);
        if (gi >= 0) {
            List<String> ids = members(GROUPS.get(gi)).stream().map(Config::id).toList();
            if (Config.current().items.containsAll(ids)) ids.forEach(Config.current().items::remove);
            else Config.current().items.addAll(ids);
            return done();
        }
        if (tab != 4 && maxScroll() > 0 && in(mx, my, gx + gw, gy, 9, gh)) {
            dragging = true;
            drag(my);
            return true;
        }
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
