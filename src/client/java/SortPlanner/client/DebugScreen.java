package SortPlanner.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DebugScreen extends Screen {
    private static final int CARD_W = 9 * 18 + 8, GAP = 6, HEAD = 36;

    private record Card(String title, String category, int color, List<ItemStack> slots, boolean[] ok, int wrong) {
        int height(boolean plan) {
            return HEAD + ((slots.size() + 8) / 9) * 18 + 4 + (plan ? 10 : 0);
        }
    }

    private final List<Card> cards = new ArrayList<>();
    private boolean planMode = false;
    private boolean confirmWipe = false;
    private int scroll = 0;
    private int contentH = 0;
    private String stats = "";

    public DebugScreen() {
        super(Component.literal("Sort Planner"));
    }

    @Override
    protected void init() {
        Categorizer.ensureLoaded(minecraft);
        confirmWipe = false;
        int x = width - 114;
        addRenderableWidget(Button.builder(Component.literal(planMode ? "Show scan" : "Show plan"), b -> {
            planMode = !planMode; scroll = 0; rebuildWidgets();
        }).bounds(x, 32, 106, 20).tooltip(Tooltip.create(Component.literal(
                "Switch between what is in your containers now (scan) and where everything should go (plan)."))).build());
        addRenderableWidget(Button.builder(Component.literal("Settings"),
                        b -> minecraft.setScreenAndShow(new SettingsScreen(this))).bounds(x, 56, 106, 20)
                .tooltip(Tooltip.create(Component.literal("Open the Sort Planner settings."))).build());
        addRenderableWidget(Button.builder(Component.literal("Reload categories"), b -> {
            Categorizer.reload(minecraft); buildCards();
        }).bounds(x, 80, 106, 20).tooltip(Tooltip.create(Component.literal(
                "Re-read items.json after you edit it. Press L afterwards to rebuild the plan."))).build());
        addRenderableWidget(Button.builder(Component.literal("Clear plan"), b -> {
            Plan.TARGETS.clear(); Plan.SHELLS.clear(); save(); buildCards();
        }).bounds(x, 104, 106, 20).tooltip(Tooltip.create(Component.literal(
                "Delete the sort plan. Your scanned containers are kept."))).build());
        addRenderableWidget(Button.builder(Component.literal("Clear all data"), b -> {
            if (!confirmWipe) {
                confirmWipe = true;
                b.setMessage(Component.literal("Click to confirm"));
            } else {
                ScanData.CONTAINERS.clear(); Plan.TARGETS.clear(); Plan.SHELLS.clear(); save();
                confirmWipe = false; scroll = 0;
                b.setMessage(Component.literal("Clear all data"));
                buildCards();
            }
        }).bounds(x, 128, 106, 20).tooltip(Tooltip.create(Component.literal(
                "Delete ALL scanned containers and the plan for this world/server.\nClick twice to confirm."))).build());
        buildCards();
    }

    private void save() {
        if (minecraft != null && minecraft.level != null) Storage.save(minecraft.level.registryAccess());
    }

    private int categoryColor(String cat) {
        int idx = Math.max(0, Categorizer.categories().indexOf(cat));
        return 0xFF000000 | Mth.hsvToRgb(idx / (float) Math.max(1, Categorizer.categories().size()), 0.55f, 0.95f);
    }

    private Card makeCard(String key, ScanData.ContainerRecord r, List<ItemStack> slots, boolean[] ok, int wrong) {
        Map<String, Integer> counts = new HashMap<>();
        for (ItemStack s : slots)
            if (!s.isEmpty()) counts.merge(Categorizer.categoryOf(s.getItem()), 1, Integer::sum);
        String best = null;
        int bestN = 0;
        for (var e : counts.entrySet()) if (e.getValue() > bestN) { best = e.getKey(); bestN = e.getValue(); }
        String title = key.equals("ender") ? "Ender Chest\n" : r.type() + "\n" + r.pos().toShortString();
        return new Card(title, best == null ? "Empty" : Categorizer.displayName(best),
                best == null ? 0xFF888888 : categoryColor(best), slots, ok, wrong);
    }

    private void buildCards() {
        cards.clear();
        if (planMode) {
            for (var e : Plan.TARGETS.entrySet()) {
                ScanData.ContainerRecord r = ScanData.CONTAINERS.get(e.getKey());
                if (r == null) continue;
                List<ItemStack> t = e.getValue();
                boolean[] ok = new boolean[t.size()];
                int wrong = 0;
                for (int i = 0; i < t.size(); i++) { ok[i] = Plan.isCorrect(e.getKey(), i); if (!ok[i]) wrong++; }
                cards.add(makeCard(e.getKey(), r, t, ok, wrong));
            }
            int[] p = Plan.progress();
            stats = Plan.TARGETS.isEmpty() ? "" : p[0] + " / " + p[1] + " slots correct  (" + (p[1] == 0 ? 100 : p[0] * 100 / p[1]) + "%)";
        } else {
            int stacks = 0, free = 0;
            for (var e : ScanData.CONTAINERS.entrySet()) {
                ScanData.ContainerRecord r = e.getValue();
                for (ItemStack s : r.slots()) { if (s.isEmpty()) free++; else stacks++; }
                cards.add(makeCard(e.getKey(), r, r.slots(), null, 0));
            }
            stats = ScanData.CONTAINERS.size() + " containers  -  " + stacks + " stacks  -  " + free + " free slots"
                    + (ScanData.scanning ? "  -  scanning ON" : "");
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);

        int areaL = 10, areaT = 32, areaR = width - 124, areaB = height - 10;
        g.text(font, planMode ? "Sort Planner  -  Plan" : "Sort Planner  -  Scan", 10, 8, 0xFFFFFFFF);
        g.text(font, stats, 10 + font.width("Sort Planner  -  Scan") + 14, 8, 0xFFAAAAAA);
        if (planMode && !Plan.TARGETS.isEmpty()) {
            int[] p = Plan.progress();
            int w = areaR - areaL;
            g.fill(areaL, 21, areaR, 26, 0xFF303030);
            g.fill(areaL, 21, areaL + (p[1] == 0 ? w : w * p[0] / p[1]), 26, 0xFF40C040);
        }
        g.fill(areaL - 2, areaT - 2, areaR + 2, areaB + 2, 0x90101010);

        if (cards.isEmpty()) {
            g.centeredText(font, planMode ? "No plan yet - press L (default key)" : "Nothing scanned yet - press K, then open containers",
                    (areaL + areaR) / 2, (areaT + areaB) / 2, 0xFFAAAAAA);
            return;
        }

        int cols = Math.max(1, (areaR - areaL - 8 + GAP) / (CARD_W + GAP));
        int viewH = areaB - areaT;
        int maxScroll = Math.max(0, contentH - viewH);
        scroll = Mth.clamp(scroll, 0, maxScroll);

        ItemStack hover = null;
        int contentY = 0;
        g.enableScissor(areaL, areaT, areaR, areaB);
        for (int i = 0; i < cards.size(); i += cols) {
            int rowH = 0;
            int end = Math.min(cards.size(), i + cols);
            for (int j = i; j < end; j++) rowH = Math.max(rowH, cards.get(j).height(planMode));
            for (int j = i; j < end; j++) {
                int cx = areaL + 4 + (j - i) * (CARD_W + GAP);
                int cy = areaT + 4 + contentY - scroll;
                if (cy + rowH < areaT || cy > areaB) continue;
                ItemStack h = drawCard(g, cards.get(j), cx, cy, mouseX, mouseY, areaL, areaT, areaR, areaB);
                if (h != null) hover = h;
            }
            contentY += rowH + GAP;
        }
        g.disableScissor();
        contentH = contentY + 4;

        if (contentH > viewH) {                                  // scrollbar
            int th = Math.max(16, viewH * viewH / contentH);
            int ty = areaT + (maxScroll == 0 ? 0 : (viewH - th) * scroll / maxScroll);
            g.fill(areaR - 3, areaT, areaR, areaB, 0x50000000);
            g.fill(areaR - 3, ty, areaR, ty + th, 0xFFAAAAAA);
        }
        if (hover != null) g.setTooltipForNextFrame(font, hover, mouseX, mouseY);
    }

    private ItemStack drawCard(GuiGraphicsExtractor g, Card c, int cx, int cy, int mx, int my, int aL, int aT, int aR, int aB) {
        int h = c.height(planMode);
        g.fill(cx, cy, cx + CARD_W, cy + h, 0xC0202020);
        g.fill(cx, cy, cx + 2, cy + h, c.color());

        String[] parts = c.title().split("\n", 2);
        g.text(font, font.plainSubstrByWidth(parts[0], CARD_W - 12), cx + 6, cy + 4, 0xFFFFFFFF);
        if (parts.length > 1 && !parts[1].isEmpty()) g.text(font, parts[1], cx + 6, cy + 14, 0xFFAAAAAA);
        g.text(font, font.plainSubstrByWidth(c.category(), CARD_W - 12), cx + 6, cy + 24, c.color());

        ItemStack hover = null;
        boolean mouseInArea = mx >= aL && mx < aR && my >= aT && my < aB;
        for (int i = 0; i < c.slots().size(); i++) {
            int sx = cx + 4 + (i % 9) * 18, sy = cy + HEAD + (i / 9) * 18;
            int bg = c.ok() == null ? 0x50404040 : (c.ok()[i] ? 0x6035A035 : 0x60B03030);
            g.fill(sx, sy, sx + 16, sy + 16, bg);
        }
        for (int i = 0; i < c.slots().size(); i++) {
            ItemStack s = c.slots().get(i);
            if (s.isEmpty()) continue;
            int sx = cx + 4 + (i % 9) * 18, sy = cy + HEAD + (i / 9) * 18;
            g.item(s, sx, sy);
            g.itemDecorations(font, s, sx, sy);
            if (mouseInArea && mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) hover = s;
        }
        if (planMode) {
            int fy = cy + h - 11;
            g.text(font, c.wrong() == 0 ? "Done" : c.wrong() + " to fix", cx + 6, fy,
                    c.wrong() == 0 ? 0xFF55FF55 : 0xFFFF7070);
        }
        return hover;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) (scrollY * 24));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}