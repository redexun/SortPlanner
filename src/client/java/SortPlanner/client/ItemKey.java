package SortPlanner.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Item comparison that ignores components the server changes on its own (listed in ignored_components.txt). */
public final class ItemKey {
    private static final String HEADER =
            "# Data components ignored when comparing items. One id per line.\n"
                    + "# Look for '[SortPlanner] components differ' lines in the game log to find ones to add.\n"
                    + "# Restart the game after editing.\n";
    private static Set<String> ignored = null;
    private static final Set<String> logged = new HashSet<>();

    private ItemKey() {}

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("sortplanner").resolve("ignored_components.txt");
    }

    private static Set<String> ignored() {
        if (ignored != null) return ignored;
        Set<String> s = new HashSet<>();
        try {
            Path f = file();
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                Files.writeString(f, HEADER + "minecraft:damage\nminecraft:repair_cost\n");
            }
            for (String line : Files.readAllLines(f)) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) s.add(line);
            }
        } catch (Exception e) {
            s.add("minecraft:damage");
            s.add("minecraft:repair_cost");
        }
        ignored = s;
        return s;
    }

    private static Set<String> diff(ItemStack a, ItemStack b) {
        Set<String> out = new TreeSet<>();
        var ca = a.getComponents();
        var cb = b.getComponents();
        Set<DataComponentType<?>> keys = new HashSet<>(ca.keySet());
        keys.addAll(cb.keySet());
        for (DataComponentType<?> t : keys) {
            if (!Objects.equals(ca.get(t), cb.get(t)))
                out.add(String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(t)));
        }
        return out;
    }

    /** Same item, ignoring count and ignored components. */
    public static boolean same(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return a.isEmpty() && b.isEmpty();
        if (!ItemStack.isSameItem(a, b)) return false;
        if (a.getComponents().equals(b.getComponents())) return true;
        Set<String> d = diff(a, b);
        if (d.isEmpty()) return true;
        boolean ok = ignored().containsAll(d);
        String msg = a.getItem() + " " + d;
        if (logged.add(msg))
            System.out.println("[SortPlanner] components differ on " + msg + " -> treated as " + (ok ? "SAME" : "DIFFERENT"));
        return ok;
    }

    /** Same item (loosely) and same count. */
    public static boolean matches(ItemStack a, ItemStack b) {
        return a.getCount() == b.getCount() && same(a, b);
    }
}