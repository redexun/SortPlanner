package SortPlanner.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.*;

public final class Planner {
    private static final class Pool {
        final ItemStack tmpl; int count;
        Pool(ItemStack t, int c) { tmpl = t; count = c; }
    }

    private Planner() {}

    public static String run(Minecraft mc) {
        if (mc.level == null) return "Sort Planner: not in a world";
        Categorizer.ensureLoaded(mc);
        if (ScanData.CONTAINERS.isEmpty()) return "Sort Planner: nothing scanned yet";

        // 1. Merge identical items. Shulker boxes are handled separately.
        List<Pool> pools = new ArrayList<>();
        List<Shell> shells = new ArrayList<>();        // shulker boxes available as packaging
        List<ItemStack> keptPacks = new ArrayList<>(); // shulkers that already hold 27 full stacks of one item
        for (ScanData.ContainerRecord r : ScanData.CONTAINERS.values())
            for (ItemStack s : r.slots()) {
                if (s.isEmpty()) continue;
                if (Settings.packShulkers && isShulkerItem(s)) {
                    if (isFullPack(s)) { keptPacks.add(s.copy()); continue; }
                    ItemContainerContents c = s.get(DataComponents.CONTAINER);
                    if (c != null) for (ItemStack in : c.nonEmptyItems()) addToPool(pools, in);
                    ItemStack empty = s.copy();
                    empty.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
                    shells.add(new Shell(s.copy(), empty));
                    continue;
                }
                addToPool(pools, s);
            }

        // 1b. Fill shulkers: bulk-list items first, then the biggest piles
        Plan.SHELLS.clear();
        List<Pool> bulk = new ArrayList<>();
        for (Pool p : pools) {
            int max = p.tmpl.getMaxStackSize();
            if (max <= 1) continue;
            int stacks = p.count / max;
            if (stacks >= 27 && (Categorizer.isBulk(p.tmpl.getItem()) || stacks >= Settings.packThresholdStacks)) bulk.add(p);
        }
        bulk.sort(Comparator.comparing((Pool p) -> !Categorizer.isBulk(p.tmpl.getItem()))
                .thenComparingInt(p -> -(p.count / p.tmpl.getMaxStackSize())));
        for (Pool p : bulk) {
            int max = p.tmpl.getMaxStackSize();
            while (!shells.isEmpty() && p.count >= 27 * max) {
                Shell sh = shells.remove(0);
                List<ItemStack> contents = new ArrayList<>();
                for (int i = 0; i < 27; i++) contents.add(p.tmpl.copyWithCount(max));
                ItemStack packed = sh.empty().copy();
                packed.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
                p.count -= 27 * max;
                Plan.SHELLS.add(new Plan.Shell(sh.orig(), contents));
                addToPool(pools, packed);
            }
        }
        for (Shell sh : shells) {                      // unused shulkers stay empty
            List<ItemStack> none = new ArrayList<>();
            for (int i = 0; i < 27; i++) none.add(ItemStack.EMPTY);
            Plan.SHELLS.add(new Plan.Shell(sh.orig(), none));
            addToPool(pools, sh.empty());
        }
        for (ItemStack k : keptPacks) addToPool(pools, k);

        // 2. Sort and split into stacks, grouped by category (comes out in category order)
        pools.sort(Comparator.comparingLong((Pool p) -> Categorizer.rank(mainItem(p.tmpl)))
                .thenComparingInt(p -> isShulkerItem(p.tmpl) ? 0 : 1)
                .thenComparing(p -> p.tmpl.getHoverName().getString())
                .thenComparingInt(p -> -p.count));
        LinkedHashMap<String, List<ItemStack>> blocks = new LinkedHashMap<>();
        int needed = 0;
        for (Pool p : pools) {
            if (p.count <= 0) continue;
            List<ItemStack> b = blocks.computeIfAbsent(Categorizer.categoryOf(mainItem(p.tmpl)), k -> new ArrayList<>());
            int max = p.tmpl.getMaxStackSize();
            for (int left = p.count; left > 0; left -= max) { b.add(p.tmpl.copyWithCount(Math.min(max, left))); needed++; }
        }

        // 3. Empty targets, in physical order
        List<String> orderKeys = orderContainers();
        Map<String, ItemStack[]> target = new LinkedHashMap<>();
        for (String k : orderKeys) target.put(k, empty(ScanData.CONTAINERS.get(k).slots().size()));
        if (ScanData.CONTAINERS.containsKey("ender")) target.put("ender", empty(ScanData.CONTAINERS.get("ender").slots().size()));

        // 4. Ender chest gets rare items first
        ItemStack[] ender = target.get("ender");
        List<ItemStack> rare = blocks.get("rare");
        if (ender != null && rare != null) {
            int i = 0;
            while (i < ender.length && !rare.isEmpty()) { ender[i++] = rare.remove(0); needed--; }
        }

        // 5. Pack categories into the ordered containers
        List<ItemStack[]> order = new ArrayList<>();
        int total = 0;
        for (String k : orderKeys) { order.add(target.get(k)); total += target.get(k).length; }
        int slack = total - needed;
        int reserveBudget = Math.max(0, slack * Settings.growthRoomPercent / 100);
        int[] cur = {0, 0}; // {container index, slot index}
        List<ItemStack> overflow = new ArrayList<>();

        for (List<ItemStack> block : blocks.values()) {
            int n = block.size();
            if (n == 0) continue;
            int reserve = needed <= 0 ? 0 : (int) ((long) reserveBudget * n / needed);

            if (cur[0] < order.size() && cur[1] > 0) {
                int free = order.get(cur[0]).length - cur[1];
                int toRow = (9 - cur[1] % 9) % 9;
                if (n > free && free <= slack) {            // start in a fresh container
                    slack -= free; cur[0]++; cur[1] = 0;
                } else if (Settings.rowAlign && toRow <= slack && (n > free || n <= free - toRow)) {
                    slack -= toRow; skip(order, cur, toRow);
                }
            }
            List<ItemStack> deferred = new ArrayList<>();
            for (ItemStack s : block) {
                if (cur[0] >= order.size()) { overflow.add(s); continue; }
                if (isShulkerItem(s) && isShulkerBox(orderKeys.get(cur[0]))) { deferred.add(s); continue; }
                order.get(cur[0])[cur[1]] = s;
                skip(order, cur, 1);
            }
            for (ItemStack s : deferred) {   // shulkers can't go in shulkers: move to the next non-shulker container
                while (cur[0] < order.size() && isShulkerBox(orderKeys.get(cur[0]))) { cur[0]++; cur[1] = 0; }
                if (cur[0] >= order.size()) { overflow.add(s); continue; }
                order.get(cur[0])[cur[1]] = s;
                skip(order, cur, 1);
            }
            if (cur[0] < order.size() && cur[1] > 0) {     // growth room, never past this container's end
                int room = order.get(cur[0]).length - cur[1];
                int r = Math.max(0, Math.min(Math.min(reserve, slack), room));
                slack -= r;
                skip(order, cur, r);
            }
        }

        // 6. Anything left goes into any empty slot (only if storage is very tight)
        for (var e : target.entrySet()) {
            ItemStack[] arr = e.getValue();
            for (int i = 0; i < arr.length && !overflow.isEmpty(); i++) {
                if (!arr[i].isEmpty()) continue;
                for (int j = 0; j < overflow.size(); j++) {
                    if (isShulkerItem(overflow.get(j)) && isShulkerBox(e.getKey())) continue;
                    arr[i] = overflow.remove(j);
                    break;
                }
            }
        }

        Plan.TARGETS.clear();
        for (var e : target.entrySet()) Plan.TARGETS.put(e.getKey(), new ArrayList<>(Arrays.asList(e.getValue())));
        Storage.save(mc.level.registryAccess());

        String msg = "Sort Planner: plan ready (" + Plan.TARGETS.size() + " containers)";
        if (!overflow.isEmpty()) msg += " - WARNING: " + overflow.size() + " stacks don't fit";
        return msg;
    }

    private record Shell(ItemStack orig, ItemStack empty) {}

    private static void addToPool(List<Pool> pools, ItemStack s) {
        for (Pool p : pools)
            if (ItemStack.isSameItemSameComponents(p.tmpl, s)) { p.count += s.getCount(); return; }
        pools.add(new Pool(s.copyWithCount(1), s.getCount()));
    }

    /** A shulker holding exactly 27 full stacks of one item. */
    private static boolean isFullPack(ItemStack s) {
        ItemContainerContents c = s.get(DataComponents.CONTAINER);
        if (c == null) return false;
        ItemStack first = null;
        int n = 0;
        for (ItemStack in : c.nonEmptyItems()) {
            if (first == null) first = in;
            if (!ItemStack.isSameItemSameComponents(first, in) || in.getCount() != in.getMaxStackSize()) return false;
            n++;
        }
        return n == 27 && first != null && first.getMaxStackSize() > 1;
    }

    private static boolean isShulkerItem(ItemStack s) {
        return s.getItem() instanceof net.minecraft.world.item.BlockItem bi
                && bi.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock;
    }

    private static boolean isShulkerBox(String key) {
        ScanData.ContainerRecord r = ScanData.CONTAINERS.get(key);
        return r != null && r.type().equals("Shulker Box");
    }

    /** For a filled shulker box: the item it holds most of. Otherwise the item itself. */
    private static Item mainItem(ItemStack s) {
        ItemContainerContents c = s.get(DataComponents.CONTAINER);
        if (c == null) return s.getItem();
        Map<Item, Integer> counts = new HashMap<>();
        for (ItemStack in : c.nonEmptyItems()) counts.merge(in.getItem(), in.getCount(), Integer::sum);
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(s.getItem());
    }

    private static ItemStack[] empty(int size) {
        ItemStack[] a = new ItemStack[size];
        Arrays.fill(a, ItemStack.EMPTY);
        return a;
    }

    private static void skip(List<ItemStack[]> order, int[] cur, int count) {
        for (int i = 0; i < count && cur[0] < order.size(); i++)
            if (++cur[1] >= order.get(cur[0]).length) { cur[0]++; cur[1] = 0; }
    }

    // ---- Incremental updates (no re-plan) ----

    private record Spot(String key, int index, boolean near) {}

    /** Puts these stacks into the existing plan without moving anything else. */
    public static String addItems(Minecraft mc, List<ItemStack> items) {
        if (mc.level == null) return "Sort Planner: not in a world";
        if (Plan.TARGETS.isEmpty()) return "Sort Planner: no plan yet - press L first";
        Categorizer.ensureLoaded(mc);

        List<Pool> pools = new ArrayList<>();
        for (ItemStack s : items) {
            if (s.isEmpty()) continue;
            Pool found = null;
            for (Pool p : pools) if (ItemStack.isSameItemSameComponents(p.tmpl, s)) { found = p; break; }
            if (found != null) found.count += s.getCount();
            else pools.add(new Pool(s.copyWithCount(1), s.getCount()));
        }

        int topped = 0, near = 0, elsewhere = 0, noFit = 0;
        for (Pool p : pools) {
            int max = p.tmpl.getMaxStackSize();
            int left = p.count;
            for (var e : Plan.TARGETS.entrySet()) {                 // 1. top up planned stacks
                if (Plan.isTemp(e.getKey())) continue;
                List<ItemStack> t = e.getValue();
                for (int i = 0; i < t.size() && left > 0; i++) {
                    ItemStack s = t.get(i);
                    if (s.isEmpty() || !ItemStack.isSameItemSameComponents(s, p.tmpl) || s.getCount() >= max) continue;
                    int add = Math.min(max - s.getCount(), left);
                    t.set(i, s.copyWithCount(s.getCount() + add));
                    left -= add; topped++;
                }
            }
            String cat = Categorizer.categoryOf(mainItem(p.tmpl));
            while (left > 0) {                                      // 2. new stacks in free planned slots
                Spot spot = findSpot(p.tmpl, cat);
                if (spot == null) { noFit += (left + max - 1) / max; break; }
                int n = Math.min(max, left);
                Plan.TARGETS.get(spot.key()).set(spot.index(), p.tmpl.copyWithCount(n));
                left -= n;
                if (spot.near()) near++; else elsewhere++;
            }
        }
        Storage.save(mc.level.registryAccess());
        String msg = "Sort Planner: added to plan (" + topped + " topped up, " + near + " near their category, " + elsewhere + " elsewhere)";
        if (noFit > 0) msg += " - " + noFit + " stacks don't fit";
        return msg;
    }

    private static Spot findSpot(ItemStack tmpl, String cat) {
        boolean shulkerItem = isShulkerItem(tmpl);
        Spot best = null;
        int bestDist = Integer.MAX_VALUE;
        for (var e : Plan.TARGETS.entrySet()) {                     // free slot closest to the same category
            String key = e.getKey();
            if (key.equals("ender") || Plan.isTemp(key) || (shulkerItem && isShulkerBox(key))) continue;
            List<ItemStack> t = e.getValue();
            List<Integer> same = new ArrayList<>();
            for (int i = 0; i < t.size(); i++)
                if (!t.get(i).isEmpty() && Categorizer.categoryOf(mainItem(t.get(i))).equals(cat)) same.add(i);
            if (same.isEmpty()) continue;
            for (int i = 0; i < t.size(); i++) {
                if (!t.get(i).isEmpty()) continue;
                int d = Integer.MAX_VALUE;
                for (int j : same) d = Math.min(d, Math.abs(i - j));
                if (d < bestDist) { bestDist = d; best = new Spot(key, i, true); }
            }
        }
        if (best != null) return best;

        int bestFree = 0;                                           // else: container with the most free slots
        for (var e : Plan.TARGETS.entrySet()) {
            String key = e.getKey();
            if (key.equals("ender") || Plan.isTemp(key) || (shulkerItem && isShulkerBox(key))) continue;
            List<ItemStack> t = e.getValue();
            int free = 0, last = -1;
            for (int i = 0; i < t.size(); i++) { if (t.get(i).isEmpty()) free++; else last = i; }
            if (free <= bestFree) continue;
            int pick = -1;
            for (int i = last + 1; i < t.size() && pick < 0; i++) if (t.get(i).isEmpty()) pick = i;
            for (int i = 0; i < t.size() && pick < 0; i++) if (t.get(i).isEmpty()) pick = i;
            bestFree = free;
            best = new Spot(key, pick, false);
        }
        return best;
    }

    /** Items you took out since this container was last scanned stop being "to fix". */
    public static String acceptRemovals(Minecraft mc, net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        ContainerCapture.Info info = ContainerCapture.currentInfo(screen);
        if (info == null || mc.level == null) return "Sort Planner: open a scanned container first";
        List<ItemStack> target = Plan.TARGETS.get(info.key());
        ScanData.ContainerRecord rec = ScanData.CONTAINERS.get(info.key());
        if (target == null || rec == null) return "Sort Planner: this container isn't in the plan";

        int n = 0;
        for (int i = 0; i < info.size() && i < target.size() && i < rec.slots().size(); i++) {
            ItemStack before = rec.slots().get(i), t = target.get(i), cur = screen.getMenu().getSlot(i).getItem();
            if (before.isEmpty() || t.isEmpty() || !ItemStack.isSameItemSameComponents(before, t)) continue;
            int taken;
            if (cur.isEmpty()) taken = before.getCount();
            else if (ItemStack.isSameItemSameComponents(cur, before) && cur.getCount() < before.getCount())
                taken = before.getCount() - cur.getCount();
            else continue;
            int left = t.getCount() - taken;
            target.set(i, left <= 0 ? ItemStack.EMPTY : t.copyWithCount(left));
            n++;
        }
        if (n > 0) Storage.save(mc.level.registryAccess());
        return n == 0 ? "Sort Planner: nothing taken out since the last scan" : "Sort Planner: accepted " + n + " removed slots";
    }

    // ---- Physical container order ----

    private static BlockPos pos(String key) { return ScanData.CONTAINERS.get(key).pos(); }

    static List<String> orderContainers() {
        Map<String, List<String>> byDim = new LinkedHashMap<>();
        for (var e : ScanData.CONTAINERS.entrySet()) {
            if (e.getKey().equals("ender")) continue;
            byDim.computeIfAbsent(e.getValue().dimension(), d -> new ArrayList<>()).add(e.getKey());
        }
        List<String> result = new ArrayList<>();
        for (List<String> keys : byDim.values()) {
            List<List<String>> remaining = cluster(keys); // first cluster holds the first-opened container
            List<String> current = remaining.remove(0);
            while (true) {
                result.addAll(current);
                if (remaining.isEmpty()) break;
                BlockPos last = pos(current.get(current.size() - 1));
                remaining.sort(Comparator.comparingDouble(cl -> cl.stream().mapToDouble(k -> last.distSqr(pos(k))).min().orElse(0)));
                current = remaining.remove(0);
            }
        }
        return result;
    }

    private static List<List<String>> cluster(List<String> keys) {
        List<List<String>> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String start : keys) {
            if (!seen.add(start)) continue;
            List<String> c = new ArrayList<>();
            Deque<String> q = new ArrayDeque<>(List.of(start));
            while (!q.isEmpty()) {
                String k = q.poll();
                c.add(k);
                for (String o : keys)
                    if (!seen.contains(o) && near(pos(k), pos(o))) { seen.add(o); q.add(o); }
            }
            sortWithin(c);
            out.add(c);
        }
        return out;
    }

    private static boolean near(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) <= Settings.clusterDistance && Math.abs(a.getY() - b.getY()) <= Settings.clusterDistance && Math.abs(a.getZ() - b.getZ()) <= Settings.clusterDistance;
    }

    private static void sortWithin(List<String> c) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (String k : c) {
            BlockPos p = pos(k);
            minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
            minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());
        }
        boolean alongX = (maxX - minX) >= (maxZ - minZ);
        c.sort(Comparator.comparingInt((String k) -> -pos(k).getY())
                .thenComparingInt(k -> alongX ? pos(k).getX() : pos(k).getZ())
                .thenComparingInt(k -> alongX ? pos(k).getZ() : pos(k).getX()));
    }
}