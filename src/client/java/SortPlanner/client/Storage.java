package SortPlanner.client;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

public final class Storage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path currentFile = null;

    private Storage() {}

    public static void onJoin(Minecraft mc, HolderLookup.Provider regs) {
        ScanData.CONTAINERS.clear();
        Plan.TARGETS.clear();
        Plan.SHELLS.clear();
        ScanData.scanning = false;
        currentFile = FabricLoader.getInstance().getGameDir().resolve("sortplanner").resolve(worldId(mc) + ".json");
        load(regs);
    }

    public static void onLeave() {
        currentFile = null;
        ScanData.CONTAINERS.clear();
        Plan.TARGETS.clear();
        Plan.SHELLS.clear();
        ScanData.scanning = false;
    }

    private static String worldId(Minecraft mc) {
        String id;
        ServerData sd = mc.getCurrentServer();
        if (sd != null) id = "server_" + sd.ip;
        else if (mc.getSingleplayerServer() != null) {
            Path p = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).normalize();
            id = "world_" + p.getFileName();
        } else id = "unknown";
        return id.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private static JsonArray writeSlots(List<ItemStack> slots, RegistryOps<JsonElement> ops) {
        JsonArray items = new JsonArray();
        for (int i = 0; i < slots.size(); i++) {
            ItemStack s = slots.get(i);
            if (s.isEmpty()) continue;
            JsonObject it = new JsonObject();
            it.addProperty("slot", i);
            ItemStack.CODEC.encodeStart(ops, s).result().ifPresent(j -> it.add("stack", j));
            items.add(it);
        }
        return items;
    }

    private static List<ItemStack> readSlots(JsonArray items, int size, RegistryOps<JsonElement> ops) {
        List<ItemStack> slots = new ArrayList<>(size);
        for (int i = 0; i < size; i++) slots.add(ItemStack.EMPTY);
        for (JsonElement ie : items) {
            JsonObject it = ie.getAsJsonObject();
            int slot = it.get("slot").getAsInt();
            if (slot < 0 || slot >= size || !it.has("stack")) continue;
            slots.set(slot, ItemStack.CODEC.parse(ops, it.get("stack")).result().orElse(ItemStack.EMPTY));
        }
        return slots;
    }

    public static void save(HolderLookup.Provider regs) {
        if (currentFile == null) return;
        RegistryOps<JsonElement> ops = regs.createSerializationContext(JsonOps.INSTANCE);
        JsonObject root = new JsonObject();
        root.addProperty("version", 2);

        JsonArray arr = new JsonArray();
        for (var e : ScanData.CONTAINERS.entrySet()) {
            ScanData.ContainerRecord r = e.getValue();
            JsonObject c = new JsonObject();
            c.addProperty("key", e.getKey());
            c.addProperty("type", r.type());
            c.addProperty("dim", r.dimension());
            c.addProperty("pos", r.pos().asLong());
            c.addProperty("size", r.slots().size());
            c.add("items", writeSlots(r.slots(), ops));
            arr.add(c);
        }
        root.add("containers", arr);

        JsonArray plan = new JsonArray();
        for (var e : Plan.TARGETS.entrySet()) {
            JsonObject c = new JsonObject();
            c.addProperty("key", e.getKey());
            c.addProperty("size", e.getValue().size());
            c.add("items", writeSlots(e.getValue(), ops));
            plan.add(c);
        }
        root.add("plan", plan);
        JsonArray shells = new JsonArray();
        for (Plan.Shell s : Plan.SHELLS) {
            JsonObject c = new JsonObject();
            ItemStack.CODEC.encodeStart(ops, s.orig).result().ifPresent(j -> c.add("orig", j));
            c.add("target", writeSlots(s.target, ops));
            if (s.claimKey != null) c.addProperty("claim", s.claimKey);
            shells.add(c);
        }
        root.add("shells", shells);

        try {
            Files.createDirectories(currentFile.getParent());
            Path tmp = currentFile.resolveSibling(currentFile.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(root));
            Files.move(tmp, currentFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception ex) {
            System.err.println("[SortPlanner] Save failed: " + ex);
        }
    }

    private static void load(HolderLookup.Provider regs) {
        if (currentFile == null || !Files.exists(currentFile)) return;
        RegistryOps<JsonElement> ops = regs.createSerializationContext(JsonOps.INSTANCE);
        try {
            JsonObject root = JsonParser.parseString(Files.readString(currentFile)).getAsJsonObject();
            for (JsonElement el : root.getAsJsonArray("containers")) {
                JsonObject c = el.getAsJsonObject();
                ScanData.CONTAINERS.put(c.get("key").getAsString(), new ScanData.ContainerRecord(
                        c.get("type").getAsString(), c.get("dim").getAsString(),
                        BlockPos.of(c.get("pos").getAsLong()),
                        readSlots(c.getAsJsonArray("items"), c.get("size").getAsInt(), ops)));
            }
            if (root.has("plan")) {
                for (JsonElement el : root.getAsJsonArray("plan")) {
                    JsonObject c = el.getAsJsonObject();
                    Plan.TARGETS.put(c.get("key").getAsString(),
                            readSlots(c.getAsJsonArray("items"), c.get("size").getAsInt(), ops));
                }
            }
            if (root.has("shells")) {
                for (JsonElement el : root.getAsJsonArray("shells")) {
                    JsonObject c = el.getAsJsonObject();
                    if (!c.has("orig")) continue;
                    ItemStack orig = ItemStack.CODEC.parse(ops, c.get("orig")).result().orElse(ItemStack.EMPTY);
                    if (orig.isEmpty()) continue;
                    Plan.Shell s = new Plan.Shell(orig, readSlots(c.getAsJsonArray("target"), 27, ops));
                    if (c.has("claim")) s.claimKey = c.get("claim").getAsString();
                    Plan.SHELLS.add(s);
                }
            }
        } catch (Exception ex) {
            System.err.println("[SortPlanner] Load failed: " + ex);
        }
    }
}