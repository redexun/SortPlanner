package SortPlanner.client;

import SortPlanner.client.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

public final class PlanOverlay {
    public enum Mode {
        BOTH, GHOSTS, PANEL, OFF;
        public Mode next() { return values()[(ordinal() + 1) % values().length]; }
    }

    public static Mode mode = Mode.BOTH;

    private static final int RED = 0xFFFF3030, YELLOW = 0xFFFFCC00, FADE = 0xAA8B8B8B;
    private static final int MAX_ENTRIES = 18;

    private PlanOverlay() {}

    public static void render(AbstractContainerScreen<?> screen, GuiGraphics g) {
        if (mode == Mode.OFF) return;
        ContainerCapture.Info info = ContainerCapture.currentInfo(screen);
        if (info == null) return;
        if (!Plan.has(info.key()) && info.type().equals("Shulker Box")
                && System.currentTimeMillis() - ContainerCapture.openTime() > 250) tryClaim(screen, info);
        List<ItemStack> target = Plan.TARGETS.get(info.key());
        if (target == null) return;

        AbstractContainerMenu menu = screen.getMenu();
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
        int left = acc.sortplanner$leftPos(), top = acc.sortplanner$topPos();
        Font font = Minecraft.getInstance().font;
        int n = Math.min(target.size(), info.size());

        if (mode != Mode.PANEL) {
            for (int i = 0; i < n; i++) {                      // ghost items
                ItemStack want = target.get(i), have = menu.getSlot(i).getItem();
                if (have.isEmpty() && !want.isEmpty()) {
                    Slot s = menu.getSlot(i);
                    g.renderItem(want, left + s.x, top + s.y);
                    g.renderItemDecorations(font, want, left + s.x, top + s.y);
                }
            }
            g.nextStratum();                                   // draw the following on top of items
            for (int i = 0; i < n; i++) {
                ItemStack want = target.get(i), have = menu.getSlot(i).getItem();
                if (ItemStack.matches(want, have)) continue;
                Slot s = menu.getSlot(i);
                int x = left + s.x, y = top + s.y;
                if (have.isEmpty()) g.fill(x, y, x + 16, y + 16, FADE);
                else border(g, x, y, ItemStack.isSameItemSameComponents(want, have) ? YELLOW : RED);
            }
        }

        if (mode != Mode.GHOSTS) panel(g, font, target, menu, n, screen);
    }

    private static void tryClaim(AbstractContainerScreen<?> screen, ContainerCapture.Info info) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Item box = mc.level.getBlockState(info.pos()).getBlock().asItem();
        List<ItemStack> current = new ArrayList<>();
        for (int i = 0; i < info.size(); i++) current.add(screen.getMenu().getSlot(i).getItem());
        Plan.tryClaim(info.key(), box, current);
    }

    private static void border(GuiGraphics g, int x, int y, int c) {
        g.fill(x - 1, y - 1, x + 17, y, c);
        g.fill(x - 1, y + 16, x + 17, y + 17, c);
        g.fill(x - 1, y, x, y + 16, c);
        g.fill(x + 16, y, x + 17, y + 16, c);
    }

    // ---- Side panel ----

    private static final class Agg {
        final List<ItemStack> items = new ArrayList<>();
        final List<Integer> counts = new ArrayList<>();
        void add(ItemStack s) {
            if (s.isEmpty()) return;
            for (int i = 0; i < items.size(); i++)
                if (ItemStack.isSameItemSameComponents(items.get(i), s)) { counts.set(i, counts.get(i) + s.getCount()); return; }
            items.add(s); counts.add(s.getCount());
        }
        int countOf(ItemStack s) {
            for (int i = 0; i < items.size(); i++)
                if (ItemStack.isSameItemSameComponents(items.get(i), s)) return counts.get(i);
            return 0;
        }
    }

    private static void panel(GuiGraphics g, Font font, List<ItemStack> target,
                              AbstractContainerMenu menu, int n, AbstractContainerScreen<?> screen) {
        PanelLayout L = PanelLayout.compute(screen, n);
        int rows = (n + 8) / 9;
        int w = PanelLayout.BASE_W, h = rows * 18 + 22;

        int wrong = 0;
        for (int i = 0; i < n; i++) if (!ItemStack.matches(target.get(i), menu.getSlot(i).getItem())) wrong++;
        int[] p = Plan.progress();
        int pct = p[1] == 0 ? 100 : p[0] * 100 / p[1];

        g.pose().pushMatrix();
        g.pose().translate(L.x(), L.y());
        g.pose().scale(L.scale(), L.scale());

        g.fill(0, 0, w, h, 0x90202020);
        String status = wrong == 0 ? "\u2714 Done" : wrong + " to fix";
        g.drawString(font, "Sorted  " + status + "  (" + pct + "% total)", 4, 4,
                wrong == 0 ? 0xFF55FF55 : 0xFFFFFFFF);

        int gx = 4, gy = 16;
        for (int i = 0; i < n; i++) {
            int sx = gx + (i % 9) * 18, sy = gy + (i / 9) * 18;
            boolean ok = ItemStack.matches(target.get(i), menu.getSlot(i).getItem());
            g.fill(sx, sy, sx + 16, sy + 16, ok ? 0x6030A030 : 0x60606060);
        }
        for (int i = 0; i < n; i++) {
            ItemStack t = target.get(i);
            if (t.isEmpty()) continue;
            int sx = gx + (i % 9) * 18, sy = gy + (i / 9) * 18;
            g.renderItem(t, sx, sy);
            g.renderItemDecorations(font, t, sx, sy);
        }
        g.nextStratum();
        g.fill(gx - 1, gy - 1, gx + 9 * 18, gy + rows * 18, 0x50202020);

        g.pose().popMatrix();
    }

    private static void add(List<String> lines, List<Integer> colors, String s, int c) {
        lines.add(s); colors.add(c);
    }

    /** Where an item that doesn't belong here should go, according to the plan. */
    private static String destination(ItemStack s, String currentKey) {
        for (var e : Plan.TARGETS.entrySet()) {
            if (e.getKey().equals(currentKey)) continue;
            for (ItemStack t : e.getValue())
                if (ItemStack.isSameItemSameComponents(t, s)) {
                    if (e.getKey().equals("ender")) return " \u2192 ender chest";
                    ScanData.ContainerRecord r = ScanData.CONTAINERS.get(e.getKey());
                    return r == null ? "" : " \u2192 " + r.pos().toShortString();
                }
        }
        return "";
    }
}