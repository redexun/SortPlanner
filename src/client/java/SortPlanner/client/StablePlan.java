package SortPlanner.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.*;

/** Re-plans without moving things: existing assignments stay, only new items get placed. */
public final class StablePlan {
    private StablePlan() {}

    public static String run(Minecraft mc) {
        if (mc.level == null || Plan.TARGETS.isEmpty()) return Planner.run(mc);
        Categorizer.ensureLoaded(mc);

        // Everything that currently exists
        List<ItemStack> pool = new ArrayList<>();
        for (ScanData.ContainerRecord r : ScanData.CONTAINERS.values())
            for (ItemStack s : r.slots()) {
                if (s.isEmpty()) continue;
                ItemStack found = null;
                for (ItemStack p : pool) if (ItemKey.same(p, s)) { found = p; break; }
                if (found != null) found.setCount(found.getCount() + s.getCount());
                else pool.add(s.copy());
            }

        // Keep old assignments, as far as the items still exist
        Map<String, List<ItemStack>> next = new LinkedHashMap<>();
        Set<String> keys = new LinkedHashSet<>(Plan.TARGETS.keySet());
        keys.addAll(ScanData.CONTAINERS.keySet());
        for (String key : keys) {
            ScanData.ContainerRecord r = ScanData.CONTAINERS.get(key);
            if (r == null) continue;
            List<ItemStack> old = Plan.TARGETS.get(key);
            List<ItemStack> list = new ArrayList<>();
            for (int i = 0; i < r.slots().size(); i++) {
                ItemStack keep = ItemStack.EMPTY;
                if (old != null && i < old.size() && !old.get(i).isEmpty() && !Plan.isTemp(key)) {
                    for (ItemStack p : pool) {
                        if (p.isEmpty() || !ItemKey.same(p, old.get(i))) continue;
                        int n = Math.min(old.get(i).getCount(), p.getCount());
                        keep = p.copyWithCount(n);
                        p.shrink(n);
                        break;
                    }
                }
                list.add(keep);
            }
            next.put(key, list);
        }

        // Place what's left: top off partial stacks, then use empty slots
        int unplaced = 0;
        for (ItemStack p : pool) {
            for (List<ItemStack> list : next.values())
                for (ItemStack t : list) {
                    if (p.isEmpty() || t.isEmpty() || !ItemKey.same(t, p)) continue;
                    int n = Math.min(p.getCount(), t.getMaxStackSize() - t.getCount());
                    if (n > 0) { t.grow(n); p.shrink(n); }
                }
            while (!p.isEmpty()) {
                int n = Math.min(p.getCount(), p.getMaxStackSize());
                if (!place(next, p.copyWithCount(n))) { unplaced++; break; }
                p.shrink(n);
            }
        }

        Plan.TARGETS.clear();
        Plan.TARGETS.putAll(next);
        Storage.save(mc.level.registryAccess());
        return "Sort Planner: plan refreshed"
                + (unplaced > 0 ? " - WARNING: " + unplaced + " items don't fit" : "");
    }

    /** Prefers a container with the same item, then same category, then an empty one. */
    private static boolean place(Map<String, List<ItemStack>> plan, ItemStack s) {
        List<ItemStack> best = null;
        int bestScore = -1, bestSlot = -1;
        for (var e : plan.entrySet()) {
            String key = e.getKey();
            List<ItemStack> list = e.getValue();
            if (Plan.isTemp(key)) continue;
            if (key.equals("ender") && !category(s).equals("rare")) continue;
            if (isShulker(s) && ScanData.CONTAINERS.get(key).type().equals("Shulker Box")) continue;

            int score = 0, last = -1;
            boolean empty = true;
            for (int i = 0; i < list.size(); i++) {
                ItemStack t = list.get(i);
                if (t.isEmpty()) continue;
                empty = false;
                int sc = ItemKey.same(t, s) ? 3 : category(t).equals(category(s)) ? 2 : 0;
                if (sc > 0) { score = Math.max(score, sc); last = i; }
            }
            if (empty) score = 1;

            int slot = -1;
            for (int i = last + 1; i < list.size() && slot < 0; i++) if (list.get(i).isEmpty()) slot = i;
            for (int i = 0; i < list.size() && slot < 0; i++) if (list.get(i).isEmpty()) slot = i;
            if (slot >= 0 && score > bestScore) { best = list; bestScore = score; bestSlot = slot; }
        }
        if (best == null) return false;
        best.set(bestSlot, s);
        return true;
    }

    private static boolean isShulker(ItemStack s) {
        return s.getItem() instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock;
    }

    /** A filled shulker counts as the category of what it holds most. */
    private static String category(ItemStack s) {
        var c = s.get(DataComponents.CONTAINER);
        Item main = s.getItem();
        if (c != null) {
            Map<Item, Integer> counts = new HashMap<>();
            c.nonEmptyItemCopyStream().forEach(in -> counts.merge(in.getItem(), in.getCount(), Integer::sum));
            main = counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(main);
        }
        return Categorizer.categoryOf(main);
    }
}