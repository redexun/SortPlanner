package SortPlanner.client;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Plan {
    /** Key = same container key as ScanData. Value = target contents, one entry per slot. */
    public static final Map<String, List<ItemStack>> TARGETS = new LinkedHashMap<>();

    /** A shulker box item found inside a container, plus what it should hold in the end. */
    public static final class Shell {
        public final ItemStack orig;          // as scanned
        public final List<ItemStack> target;  // 27 slots
        public String claimKey = null;        // key of the placed shulker box matched to this one
        public Shell(ItemStack orig, List<ItemStack> target) { this.orig = orig; this.target = target; }
    }

    public static final List<Shell> SHELLS = new ArrayList<>();

    private Plan() {}

    public static boolean has(String key) { return TARGETS.containsKey(key); }

    /** A placed shulker box that stands in for a shulker item (not part of the real storage). */
    public static boolean isTemp(String key) {
        for (Shell s : SHELLS) if (key.equals(s.claimKey)) return true;
        return false;
    }

    /** Match a freshly placed shulker box to an unclaimed shell by color and current contents. */
    public static boolean tryClaim(String key, Item boxItem, List<ItemStack> current) {
        if (TARGETS.isEmpty() || isTemp(key)) return false;
        for (Shell s : SHELLS) {
            if (s.claimKey != null || s.orig.getItem() != boxItem) continue;
            if (!sameContents(s.orig, current)) continue;
            s.claimKey = key;
            TARGETS.put(key, new ArrayList<>(s.target));
            return true;
        }
        return false;
    }

    private static boolean sameContents(ItemStack shell, List<ItemStack> current) {
        NonNullList<ItemStack> have = NonNullList.withSize(27, ItemStack.EMPTY);
        ItemContainerContents c = shell.get(DataComponents.CONTAINER);
        if (c != null) c.copyInto(have);
        for (int i = 0; i < 27 && i < current.size(); i++)
            if (!ItemStack.matches(have.get(i), current.get(i))) return false;
        return true;
    }

    public static boolean isCorrect(String key, int slot) {
        List<ItemStack> t = TARGETS.get(key);
        ScanData.ContainerRecord r = ScanData.CONTAINERS.get(key);
        if (t == null || r == null || slot >= t.size() || slot >= r.slots().size()) return true;
        return ItemStack.matches(t.get(slot), r.slots().get(slot));
    }

    /** {correct slots, total slots}; placed stand-in shulkers don't count. */
    public static int[] progress() {
        int ok = 0, total = 0;
        for (var e : TARGETS.entrySet()) {
            if (isTemp(e.getKey())) continue;
            for (int i = 0; i < e.getValue().size(); i++) { total++; if (isCorrect(e.getKey(), i)) ok++; }
        }
        return new int[]{ok, total};
    }
}