package SortPlanner.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

public class SettingsScreen extends Screen {
    private final Screen parent;
    private int count;

    public SettingsScreen(Screen parent) {
        super(Component.literal("Sort Planner Settings"));
        this.parent = parent;
    }

    private static int next(int[] values, int cur) {
        for (int i = 0; i < values.length; i++) if (values[i] == cur) return values[(i + 1) % values.length];
        return values[0];
    }

    private void option(Supplier<String> text, Runnable change, String tip) {
        int x = width / 2 - 154 + (count % 2) * 158;
        int y = 36 + (count / 2) * 24;
        count++;
        addRenderableWidget(Button.builder(Component.literal(text.get()), b -> {
            change.run();
            Settings.save();
            b.setMessage(Component.literal(text.get()));
        }).bounds(x, y, 150, 20).tooltip(Tooltip.create(Component.literal(tip))).build());
    }

    @Override
    protected void init() {
        count = 0;
        Categorizer.ensureLoaded(minecraft);

        option(() -> "Display: " + PlanOverlay.mode, () -> PlanOverlay.mode = PlanOverlay.mode.next(),
                "How the plan shows inside containers.\nBoth = ghost items + mirror panel.\nGhosts = faded items in empty slots only.\nPanel = mirror panel only.\nOff = hidden.");
        option(() -> "Outlines: " + (Settings.showOutlines ? "On" : "Off"), () -> Settings.showOutlines = !Settings.showOutlines,
                "Draw boxes around planned containers in the world.\nRed = still needs sorting, green = done.");
        option(() -> "Through walls: " + (Settings.outlinesThroughWalls ? "On" : "Off"), () -> Settings.outlinesThroughWalls = !Settings.outlinesThroughWalls,
                "On = outlines are visible through blocks.\nOff = only when you can actually see the container.");
        option(() -> "Outline range: " + Settings.outlineRange, () -> Settings.outlineRange = next(new int[]{32, 64, 128, 256}, Settings.outlineRange),
                "Furthest distance (in blocks) at which container outlines are drawn.");
        option(() -> "Move speed: " + (Settings.moveDelayTicks == 0 ? "Instant" : Settings.moveDelayTicks + " ticks"),
                () -> Settings.moveDelayTicks = next(new int[]{0, 1, 2, 4, 8, 20}, Settings.moveDelayTicks),
                "Delay between item moves for Fill, Sort, Take out and Swap.\nInstant = everything at once.\nHigher = slower, more human-looking (20 ticks = 1 second).\nUseful on servers that dislike instant clicking.");
        option(() -> "Shulker packing: " + (Settings.packShulkers ? "On" : "Off"), () -> Settings.packShulkers = !Settings.packShulkers,
                "On = large piles of an item are planned into full shulker boxes (27 stacks).\nOff = everything stays as loose stacks.\nApplies on the next plan (L).");
        option(() -> "Pack threshold: " + Settings.packThresholdStacks, () -> Settings.packThresholdStacks = next(new int[]{27, 54, 81, 108, 162}, Settings.packThresholdStacks),
                "Pack threshold = stacks of a non-bulk item before it gets a shulker.\nBulk items (cobblestone, deepslate, netherrack...) always qualify at 27 stacks.\nApplies on the next plan (L).");
        option(() -> "Growth room: " + Settings.growthRoomPercent + "%", () -> Settings.growthRoomPercent = next(new int[]{0, 25, 50, 75, 100}, Settings.growthRoomPercent),
                "How much of your spare space is left empty after each category, so it can grow later.\n0% = packed tight, 100% = as much room as possible.\nApplies on the next plan (L).");
        option(() -> "Row alignment: " + (Settings.rowAlign ? "On" : "Off"), () -> Settings.rowAlign = !Settings.rowAlign,
                "On = a new category starts on a fresh row when there is space to spare, so categories line up neatly.\nApplies on the next plan (L).");
        option(() -> "Link distance: " + Settings.clusterDistance, () -> Settings.clusterDistance = next(new int[]{1, 2, 3, 4, 6}, Settings.clusterDistance),
                "How close (in blocks, per axis) two containers must be to count as one storage area.\nHigher = containers further apart get grouped together.\nApplies on the next plan (L).");

        int by = 36 + ((count + 1) / 2) * 24 + 6;
        addRenderableWidget(Button.builder(Component.literal("Reload categories"), b -> Categorizer.reload(minecraft))
                .bounds(width / 2 - 154, by, 150, 20)
                .tooltip(Tooltip.create(Component.literal("Re-read items.json after you edit it.\nThen press L to rebuild the plan."))).build());
        addRenderableWidget(Button.builder(Component.literal("Open scan data"), b ->
                        openFolder(FabricLoader.getInstance().getGameDir().resolve("sortplanner")))
                .bounds(width / 2 + 4, by, 150, 20)
                .tooltip(Tooltip.create(Component.literal("Opens the sortplanner folder: items.json (categories), settings.json and your saved worlds/servers."))).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(width / 2 - 100, by + 28, 200, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.centeredText(font, title, width / 2, 15, 0xFFFFFFFF);
        g.centeredText(font, "Hover a button to see what it does. Planner options apply the next time you press L.",
                width / 2, height - 16, 0xFF999999);
    }

    private static void openFolder(java.nio.file.Path dir) {
        try {
            java.nio.file.Files.createDirectories(dir);
            String os = System.getProperty("os.name", "").toLowerCase();
            String cmd = os.contains("win") ? "explorer.exe" : os.contains("mac") ? "open" : "xdg-open";
            new ProcessBuilder(cmd, dir.toString()).start();
        } catch (Exception ex) {
            System.err.println("[SortPlanner] Could not open folder: " + ex);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }
}