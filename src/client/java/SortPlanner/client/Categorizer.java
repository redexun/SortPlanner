package SortPlanner.client;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

public final class Categorizer {
    private static final String[][] DEFAULT_CATEGORIES = {
            {"wood", "Wood"}, {"stone", "Stone & Building"}, {"natural", "Natural Blocks"},
            {"plants", "Plants & Farming"}, {"food", "Food"}, {"colored", "Colored Blocks"},
            {"minerals", "Ores & Minerals"}, {"redstone", "Redstone & Transport"}, {"mob_drops", "Mob Drops"},
            {"brewing", "Brewing"}, {"nether", "Nether"}, {"end", "End"}, {"ocean", "Ocean"},
            {"gear", "Tools, Weapons & Armor"}, {"enchanting", "Enchanting"}, {"utility", "Utility & Decoration"},
            {"rare", "Rare & Collectibles"}, {"misc", "Misc"}};

    // Checked BEFORE food/wood. First match wins. Patterns match the item path (e.g. "oak_log").
    private static final List<Map.Entry<String, Pattern>> PRE = compile(new String[][]{
            {"rare", "nether_star|beacon|totem_of_undying|heart_of_the_sea|conduit|dragon_egg|enchanted_golden_apple|echo_shard|recovery_compass|.*_smithing_template|.*_pottery_sherd|music_disc_.*|disc_fragment_5|goat_horn|.*_banner_pattern|.*_spawn_egg|.*_head|.*_skull|heavy_core|trial_key|ominous_trial_key|ominous_bottle|knowledge_book"},
            {"enchanting", "enchanted_book|book|writable_book|written_book|bookshelf|chiseled_bookshelf|experience_bottle|enchanting_table|anvil|chipped_anvil|damaged_anvil|grindstone"},
            {"brewing", "potion|splash_potion|lingering_potion|brewing_stand|cauldron|glass_bottle|blaze_powder|nether_wart|fermented_spider_eye|magma_cream|glistering_melon_slice|rabbit_foot|dragon_breath|ghast_tear"},
            {"gear", ".*_(sword|pickaxe|axe|shovel|hoe|spear|helmet|chestplate|leggings|boots|horse_armor|harness)|bow|crossbow|trident|mace|shield|arrow|spectral_arrow|tipped_arrow|shears|fishing_rod|flint_and_steel|brush|spyglass|compass|clock|lead|name_tag|saddle|elytra|turtle_helmet|wolf_armor|wind_charge|fire_charge|firework_rocket|carrot_on_a_stick|warped_fungus_on_a_stick|bucket|.*_bucket"},
            {"utility", ".*shulker_box|.*bundle|.*chest|barrel|map|filled_map"},
            {"redstone", "redstone|redstone_block|redstone_torch|repeater|comparator|piston|sticky_piston|observer|hopper|dropper|dispenser|crafter|rail|powered_rail|detector_rail|activator_rail|.*minecart|tnt|redstone_lamp|lever|daylight_detector|target|tripwire_hook|note_block|.*sculk_sensor|.*lightning_rod|.*copper_bulb|slime_block|honey_block|stone_button|stone_pressure_plate|polished_blackstone_button|polished_blackstone_pressure_plate|light_weighted_pressure_plate|heavy_weighted_pressure_plate|jukebox"},
            {"end", "end_stone|end_stone_brick.*|purpur_.*|chorus_.*|popped_chorus_fruit|end_rod|shulker_shell|end_crystal|ender_eye|end_portal_frame"},
            {"ocean", "prismarine.*|dark_prismarine.*|sea_lantern|kelp|dried_kelp|dried_kelp_block|.*coral.*|sponge|wet_sponge|nautilus_shell|sea_pickle|seagrass|turtle_egg|turtle_scute"},
            {"mob_drops", "bone|string|gunpowder|rotten_flesh|spider_eye|slime_ball|feather|leather|rabbit_hide|ink_sac|glow_ink_sac|ender_pearl|phantom_membrane|breeze_rod|armadillo_scute|cobweb"},
            {"minerals", ".*_ore|ancient_debris|raw_iron|raw_gold|raw_copper|raw_.*_block|.*_ingot|.*_nugget|diamond|emerald|lapis_lazuli|coal|charcoal|netherite_scrap|(iron|gold|diamond|emerald|lapis|coal|copper|netherite)_block|amethyst_shard|amethyst_block|budding_amethyst|.*amethyst_bud|amethyst_cluster|flint"},
    });

    // Checked AFTER food/wood.
    private static final List<Map.Entry<String, Pattern>> POST = compile(new String[][]{
            {"nether", "netherrack|.*nether_brick.*|.*blackstone.*|.*basalt|soul_sand|soul_soil|quartz|.*quartz.*|glowstone|glowstone_dust|magma_block|blaze_rod|crimson_(nylium|fungus|roots)|warped_(nylium|fungus|roots|wart_block)|nether_wart_block|shroomlight|weeping_vines|twisting_vines|nether_sprouts|crying_obsidian|respawn_anchor|dried_ghast"},
            {"colored", "(white|light_gray|gray|black|brown|red|orange|yellow|lime|green|cyan|light_blue|blue|purple|magenta|pink)_(wool|carpet|terracotta|glazed_terracotta|concrete|concrete_powder|stained_glass|stained_glass_pane|bed|candle|banner|dye)|terracotta|glass|glass_pane|tinted_glass|candle"},
            {"natural", "dirt|coarse_dirt|rooted_dirt|grass_block|podzol|mycelium|dirt_path|farmland|gravel|sand|red_sand|clay|clay_ball|snow|snow_block|snowball|ice|packed_ice|blue_ice|mud|moss_block|moss_carpet|pale_moss_block|pale_moss_carpet|pale_hanging_moss|obsidian|calcite|dripstone_block|pointed_dripstone|bone_block|sculk|sculk_vein|sculk_catalyst|sculk_shrieker|suspicious_sand|suspicious_gravel|.*froglight"},
            {"plants", ".*_sapling|.*_leaves|mangrove_propagule|.*seeds|wheat|bone_meal|hay_block|sugar|egg|blue_egg|brown_egg|honeycomb|honey_bottle|cocoa_beans|bamboo|sugar_cane|cactus|.*mushroom.*|vine|melon|pumpkin|carved_pumpkin|jack_o_lantern|beehive|bee_nest|composter"},
            {"stone", "brick"},
    });

    private static final Map<String, String> TAB_FALLBACK = new HashMap<>(Map.of(
            "minecraft:building_blocks", "stone", "minecraft:colored_blocks", "colored",
            "minecraft:natural_blocks", "plants", "minecraft:functional_blocks", "utility",
            "minecraft:redstone_blocks", "redstone", "minecraft:tools_and_utilities", "gear",
            "minecraft:combat", "gear", "minecraft:food_and_drinks", "food",
            "minecraft:ingredients", "misc", "minecraft:spawn_eggs", "rare"));

    private static final String[] WOOD_TYPES = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
            "mangrove", "cherry", "pale_oak", "bamboo", "crimson", "warped"};
    private static final Pattern WOOD_PART = Pattern.compile("log|wood|planks|stairs|slab|fence|fence_gate|door|trapdoor|pressure_plate|button|sign|hanging_sign|boat|chest_boat|raft|chest_raft|stem|hyphae|block|mosaic|mosaic_stairs|mosaic_slab|shelf");

    private static final String HELP = "Edit an item's value to move it to another category. Item order = line order. "
            + "Reorder/rename entries in 'categories' to change layout order and display names. "
            + "Delete this file to regenerate it. Press 'Reload categories' on the J screen after editing.";

    private static final List<String> order = new ArrayList<>();
    private static final Map<String, String> names = new HashMap<>();
    private static final Map<Item, String> itemCat = new HashMap<>();
    private static final Map<Item, Integer> itemPos = new HashMap<>();
    private static boolean loaded = false;
    private static final Set<Item> bulk = new HashSet<>();
    private static final String[] DEFAULT_BULK = {"cobblestone", "cobbled_deepslate", "deepslate", "stone", "netherrack",
            "dirt", "sand", "gravel", "andesite", "diorite", "granite", "tuff", "blackstone", "basalt", "end_stone", "sandstone"};

    private Categorizer() {}

    private static List<Map.Entry<String, Pattern>> compile(String[][] rules) {
        List<Map.Entry<String, Pattern>> list = new ArrayList<>();
        for (String[] r : rules) list.add(Map.entry(r[0], Pattern.compile(r[1])));
        return list;
    }

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("sortplanner").resolve("items.json");
    }

    public static void ensureLoaded(Minecraft mc) {
        if (!loaded) reload(mc);
    }

    public static String categoryOf(Item item) { return itemCat.getOrDefault(item, "misc"); }
    public static String displayName(String cat) { return names.getOrDefault(cat, cat); }
    public static List<String> categories() { return Collections.unmodifiableList(order); }
    public static boolean isBulk(Item item) { return bulk.contains(item); }

    /** Global sort position: category order first, then position within the category. */
    public static long rank(Item item) {
        String c = itemCat.get(item);
        if (c == null) return Long.MAX_VALUE;
        return (long) order.indexOf(c) * 1_000_000L + itemPos.getOrDefault(item, 0);
    }

    public static void reload(Minecraft mc) {
        if (mc.level == null) return;
        order.clear(); names.clear(); itemCat.clear(); itemPos.clear(); bulk.clear();

        Map<String, Item> byId = new LinkedHashMap<>();
        for (Item item : BuiltInRegistries.ITEM)
            if (item != Items.AIR) byId.put(BuiltInRegistries.ITEM.getKey(item).toString(), item);

        Map<Item, Integer> creative = new HashMap<>();
        Map<Item, String> tabOf = new HashMap<>();
        scanTabs(mc, creative, tabOf);

        boolean changed = false; boolean hasBulk = false;
        Path f = file();
        if (Files.exists(f)) {
            try {
                JsonObject root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                for (var e : root.getAsJsonObject("categories").entrySet()) {
                    order.add(e.getKey());
                    names.put(e.getKey(), e.getValue().getAsString());
                }
                if (root.has("bulk")) {
                    hasBulk = true;
                    for (JsonElement e : root.getAsJsonArray("bulk")) {
                        Item it = byId.get(e.getAsString());
                        if (it != null) bulk.add(it);
                    }
                }
                int pos = 0;
                for (var e : root.getAsJsonObject("items").entrySet()) {
                    Item item = byId.get(e.getKey());
                    if (item == null) continue;
                    String cat = e.getValue().getAsString();
                    if (!names.containsKey(cat)) { order.add(cat); names.put(cat, cat); changed = true; }
                    itemCat.put(item, cat);
                    itemPos.put(item, pos++);
                }
            } catch (Exception ex) {
                System.err.println("[SortPlanner] items.json unreadable, regenerating: " + ex);
                order.clear(); names.clear(); itemCat.clear(); itemPos.clear();
                bulk.clear(); hasBulk = false;
            }
        }
        if (!hasBulk) {
            for (String id : DEFAULT_BULK) { Item it = byId.get("minecraft:" + id); if (it != null) bulk.add(it); }
            changed = true;
        }
        if (order.isEmpty()) {
            for (String[] c : DEFAULT_CATEGORIES) { order.add(c[0]); names.put(c[0], c[1]); }
            changed = true;
        }

        // Any item not in the file gets a rule-based category.
        List<Item> missing = new ArrayList<>();
        Map<Item, Integer> ranks = new HashMap<>();
        int regIdx = 0;
        for (Item item : byId.values()) {
            int fallback = 1_000_000 + regIdx++;
            if (itemCat.containsKey(item)) continue;
            String path = BuiltInRegistries.ITEM.getKey(item).getPath();
            String cat = ruleCategory(item, path, tabOf);
            if (!names.containsKey(cat)) { order.add(cat); names.put(cat, cat); }
            itemCat.put(item, cat);
            int base = creative.getOrDefault(item, fallback);
            int wt = woodType(path);
            ranks.put(item, cat.equals("wood") ? (wt < 0 ? WOOD_TYPES.length : wt) * 10_000_000 + base : base);
            missing.add(item);
        }
        if (!missing.isEmpty()) {
            changed = true;
            missing.sort(Comparator.comparingInt(ranks::get));
            int pos = itemPos.size();
            for (Item item : missing) itemPos.put(item, pos++);
        }

        if (changed) write(byId);
        loaded = true;
    }

    private static void scanTabs(Minecraft mc, Map<Item, Integer> order, Map<Item, String> tabOf) {
        CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), false, mc.level.registryAccess());
        int i = 0;
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
            String tabId = String.valueOf(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab));
            for (ItemStack s : tab.getDisplayItems()) {
                Item it = s.getItem();
                if (!order.containsKey(it)) { order.put(it, i++); tabOf.put(it, tabId); }
            }
        }
    }

    private static String ruleCategory(Item item, String path, Map<Item, String> tabOf) {
        for (var r : PRE) if (r.getValue().matcher(path).matches()) return r.getKey();
        if (new ItemStack(item).has(DataComponents.FOOD)) return "food";
        if (woodType(path) >= 0 || path.equals("stick") || path.equals("ladder") || path.equals("bowl")) return "wood";
        for (var r : POST) if (r.getValue().matcher(path).matches()) return r.getKey();
        return TAB_FALLBACK.getOrDefault(tabOf.get(item), "misc");
    }

    private static int woodType(String path) {
        String p = path.startsWith("stripped_") ? path.substring(9) : path;
        int best = -1, bestLen = 0;
        for (int i = 0; i < WOOD_TYPES.length; i++) {
            String t = WOOD_TYPES[i];
            if (p.startsWith(t + "_") && t.length() > bestLen
                    && WOOD_PART.matcher(p.substring(t.length() + 1)).matches()) {
                best = i; bestLen = t.length();
            }
        }
        return best;
    }

    private static void write(Map<String, Item> byId) {
        JsonObject root = new JsonObject();
        root.addProperty("_help", HELP);
        JsonObject cats = new JsonObject();
        for (String c : order) cats.addProperty(c, names.get(c));
        root.add("categories", cats);

        List<Map.Entry<String, Item>> list = new ArrayList<>(byId.entrySet());
        list.sort(Comparator.comparingLong(e -> rank(e.getValue())));
        JsonObject items = new JsonObject();
        for (var e : list) items.addProperty(e.getKey(), itemCat.get(e.getValue()));
        root.add("items", items);
        JsonArray bulkArr = new JsonArray();
        for (var e : byId.entrySet()) if (bulk.contains(e.getValue())) bulkArr.add(e.getKey());
        root.add("bulk", bulkArr);

        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (Exception ex) {
            System.err.println("[SortPlanner] Could not write items.json: " + ex);
        }
    }
}