package SortPlanner.client;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.*;

public final class Settings {
    /** 0 = instant. Otherwise ticks to wait between item moves ("humanize"). */
    public static int moveDelayTicks = 0;
    public static boolean packShulkers = true;
    public static int packThresholdStacks = 54;
    public static boolean showOutlines = true;
    public static boolean outlinesThroughWalls = false;
    public static int outlineRange = 64;
    public static int growthRoomPercent = 50;
    public static boolean rowAlign = true;
    public static int clusterDistance = 2;

    private Settings() {}

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("sortplanner").resolve("settings.json");
    }

    private static int num(JsonObject o, String k, int def) { return o.has(k) ? o.get(k).getAsInt() : def; }
    private static boolean flag(JsonObject o, String k, boolean def) { return o.has(k) ? o.get(k).getAsBoolean() : def; }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            moveDelayTicks = num(o, "moveDelayTicks", moveDelayTicks);
            packShulkers = flag(o, "packShulkers", packShulkers);
            packThresholdStacks = num(o, "packThresholdStacks", packThresholdStacks);
            showOutlines = flag(o, "showOutlines", showOutlines);
            outlinesThroughWalls = flag(o, "outlinesThroughWalls", outlinesThroughWalls);
            outlineRange = num(o, "outlineRange", outlineRange);
            growthRoomPercent = num(o, "growthRoomPercent", growthRoomPercent);
            rowAlign = flag(o, "rowAlign", rowAlign);
            clusterDistance = num(o, "clusterDistance", clusterDistance);
            if (o.has("displayMode")) PlanOverlay.mode = PlanOverlay.Mode.valueOf(o.get("displayMode").getAsString());
        } catch (Exception ex) {
            System.err.println("[SortPlanner] settings.json unreadable, using defaults: " + ex);
        }
    }

    public static void save() {
        JsonObject o = new JsonObject();
        o.addProperty("moveDelayTicks", moveDelayTicks);
        o.addProperty("packShulkers", packShulkers);
        o.addProperty("packThresholdStacks", packThresholdStacks);
        o.addProperty("showOutlines", showOutlines);
        o.addProperty("outlinesThroughWalls", outlinesThroughWalls);
        o.addProperty("outlineRange", outlineRange);
        o.addProperty("growthRoomPercent", growthRoomPercent);
        o.addProperty("rowAlign", rowAlign);
        o.addProperty("clusterDistance", clusterDistance);
        o.addProperty("displayMode", PlanOverlay.mode.name());
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(o));
        } catch (Exception ex) {
            System.err.println("[SortPlanner] Could not save settings: " + ex);
        }
    }
}