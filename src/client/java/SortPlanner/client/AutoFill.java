package SortPlanner.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AutoFill {
    private enum Mode { FILL, SWAP, SORT, TAKEOUT, AUTO }

    private static AbstractContainerScreen<?> job = null;
    private static Mode mode = Mode.FILL;
    private static int wait = 0;
    private static int phase = 0, passes = 0;
    private static boolean changed = false;
    private static final Set<Integer> tried = new HashSet<>();

    private AutoFill() {}

    public static void startFill(AbstractContainerScreen<?> screen) { start(screen, Mode.FILL); }
    public static void startSort(AbstractContainerScreen<?> screen) { start(screen, Mode.SORT); }
    public static void startTakeOut(AbstractContainerScreen<?> screen) { start(screen, Mode.TAKEOUT); }
    public static void startSwap(AbstractContainerScreen<?> screen) { start(screen, Mode.SWAP); }
    public static void startAuto(AbstractContainerScreen<?> screen) { start(screen, Mode.AUTO); }

    private static void start(AbstractContainerScreen<?> screen, Mode m) {
        job = screen;
        mode = m;
        wait = 0;
        tried.clear();
        phase = 0; passes = 0; changed = false;
    }

    /** Called every client tick. */
    public static void tick(Minecraft mc) {
        if (job == null) return;
        if (mc.screen != job) { job = null; return; }
        if (wait > 0) { wait--; return; }
        if (Settings.moveDelayTicks <= 0) {
            int guard = 0;
            while (guard++ < 500 && step(job)) { }
            job = null;
        } else if (step(job)) {
            wait = Settings.moveDelayTicks;
        } else {
            job = null;
        }
    }

    private static boolean step(AbstractContainerScreen<?> screen) {
        return switch (mode) {
            case FILL -> doOneFill(screen, false);
            case SWAP -> doOneFill(screen, true);
            case SORT -> doOneSort(screen);
            case TAKEOUT -> doOneTakeOut(screen);
            case AUTO -> doAuto(screen);
        };
    }

    /** Take out -> Sort -> Fill+Swap, repeated until a full pass changes nothing (max 5 passes). */
    private static boolean doAuto(AbstractContainerScreen<?> screen) {
        for (int tries = 0; tries < 12; tries++) {
            boolean did = switch (phase) {
                case 0 -> doOneTakeOut(screen);
                case 1 -> doOneSort(screen);
                default -> doOneFill(screen, true);
            };
            if (did) { changed = true; return true; }
            if (phase < 2) { phase++; continue; }
            if (!changed || ++passes >= 5) return false;
            phase = 0; changed = false; tried.clear();
        }
        return false;
    }

    /** Shift-click from the player inventory. Returns true if we handled it (vanilla is then skipped). */
    public static boolean redirectShiftClick(AbstractContainerScreen<?> screen, Slot slot) {
        ContainerCapture.Info info = ContainerCapture.currentInfo(screen);
        if (info == null) return false;
        List<ItemStack> target = Plan.TARGETS.get(info.key());
        if (target == null) return false;
        AbstractContainerMenu menu = screen.getMenu();
        if (slot.index < info.size() || !menu.getCarried().isEmpty() || slot.getItem().isEmpty()) return false;

        boolean movedAny = false;
        for (int guard = 0; guard < 64 && !slot.getItem().isEmpty(); guard++) {
            int dest = findDest(menu, target, info.size(), slot.getItem());
            if (dest < 0) break;
            move(menu, slot.index, dest, needed(menu, target, dest));
            movedAny = true;
        }
        return movedAny;
    }

    // ---- Fill from inventory ----

    private static boolean doOneFill(AbstractContainerScreen<?> screen, boolean swap) {
        ContainerCapture.Info info = ContainerCapture.currentInfo(screen);
        if (info == null) return false;
        List<ItemStack> target = Plan.TARGETS.get(info.key());
        if (target == null) return false;
        AbstractContainerMenu menu = screen.getMenu();
        if (!menu.getCarried().isEmpty()) return false;

        for (int src = info.size(); src < menu.slots.size(); src++) {      // normal moves first
            ItemStack s = menu.getSlot(src).getItem();
            if (s.isEmpty()) continue;
            int dest = findDest(menu, target, info.size(), s);
            if (dest >= 0) { move(menu, src, dest, needed(menu, target, dest)); return true; }
        }
        if (!swap) return false;
        for (int src = info.size(); src < menu.slots.size(); src++) {      // then swaps
            ItemStack s = menu.getSlot(src).getItem();
            if (s.isEmpty()) continue;
            int dest = findSwapDest(menu, target, info.size(), s);
            if (dest >= 0) { move(menu, src, dest, Integer.MAX_VALUE); return true; }
        }
        return false;
    }

    /** A planned slot for this item that currently holds a different item. */
    private static int findSwapDest(AbstractContainerMenu menu, List<ItemStack> target, int size, ItemStack s) {
        for (int i = 0; i < size && i < target.size(); i++) {
            ItemStack t = target.get(i), cur = menu.getSlot(i).getItem();
            if (t.isEmpty() || cur.isEmpty() || !ItemStack.isSameItemSameComponents(t, s)) continue;
            if (!ItemStack.isSameItemSameComponents(t, cur)) return i;
        }
        return -1;
    }

    // ---- Sort within the container ----

    private static boolean doOneSort(AbstractContainerScreen<?> screen) {
        ContainerCapture.Info info = ContainerCapture.currentInfo(screen);
        if (info == null) return false;
        List<ItemStack> target = Plan.TARGETS.get(info.key());
        if (target == null) return false;
        AbstractContainerMenu menu = screen.getMenu();
        if (!menu.getCarried().isEmpty()) return false;
        int size = Math.min(info.size(), target.size());

        for (int dest = 0; dest < size; dest++) {
            ItemStack t = target.get(dest);
            if (t.isEmpty()) continue;
            ItemStack cur = menu.getSlot(dest).getItem();
            if (ItemStack.matches(t, cur)) continue;
            boolean sameKind = ItemStack.isSameItemSameComponents(t, cur);
            if (sameKind && cur.getCount() > t.getCount()) continue; // too many here, surplus is handled elsewhere

            for (int src = 0; src < size; src++) {
                if (src == dest) continue;
                ItemStack s = menu.getSlot(src).getItem();
                if (s.isEmpty() || !ItemStack.isSameItemSameComponents(t, s)) continue;
                ItemStack st = target.get(src);
                if (ItemStack.matches(st, s)) continue;                    // already perfect
                if (ItemStack.isSameItemSameComponents(st, s) && s.getCount() <= st.getCount()) continue; // belongs there
                int need = (cur.isEmpty() || sameKind) ? t.getCount() - cur.getCount() : Integer.MAX_VALUE; // swap = place all
                move(menu, src, dest, need);
                return true;
            }
        }
        return false;
    }

    // ---- Take out misplaced items ----

    private static boolean doOneTakeOut(AbstractContainerScreen<?> screen) {
        ContainerCapture.Info info = ContainerCapture.currentInfo(screen);
        if (info == null) return false;
        List<ItemStack> target = Plan.TARGETS.get(info.key());
        if (target == null) return false;
        AbstractContainerMenu menu = screen.getMenu();
        if (!menu.getCarried().isEmpty()) return false;
        int size = Math.min(info.size(), target.size());

        List<ItemStack> kinds = new ArrayList<>();
        List<Integer> surplus = new ArrayList<>();       // have - want, per kind
        for (int i = 0; i < size; i++) {
            addKind(kinds, surplus, menu.getSlot(i).getItem(), +1);
            addKind(kinds, surplus, target.get(i), -1);
        }
        for (int i = 0; i < size; i++) {
            if (tried.contains(i)) continue;
            ItemStack cur = menu.getSlot(i).getItem();
            if (cur.isEmpty()) continue;
            if (ItemStack.isSameItemSameComponents(target.get(i), cur)) {   // right item, too many
                int excess = cur.getCount() - target.get(i).getCount();
                if (excess <= 0) continue;
                int amount = Math.min(excess, surplusOf(kinds, surplus, cur, menu, target, size));
                if (amount <= 0) continue;
                tried.add(i);
                if (trim(menu, i, cur.getCount() - amount, info.size())) return true;
                continue;
            }
            if (surplusOf(kinds, surplus, cur, menu, target, size) >= cur.getCount()) {
                tried.add(i);
                quickMove(menu, i);
                return true;
            }
        }
        return false;
    }

    /** Adds the counts of a stack to its kind. sign = +1 for items present, -1 for items wanted. */
    private static void addKind(List<ItemStack> kinds, List<Integer> counts, ItemStack s, int sign) {
        if (s.isEmpty()) return;
        for (int k = 0; k < kinds.size(); k++)
            if (ItemStack.isSameItemSameComponents(kinds.get(k), s)) { counts.set(k, counts.get(k) + sign * s.getCount()); return; }
        kinds.add(s);
        counts.add(sign * s.getCount());
    }

    private static int surplusOf(List<ItemStack> kinds, List<Integer> counts, ItemStack s,
                                 AbstractContainerMenu menu, List<ItemStack> target, int size) {
        for (int k = 0; k < kinds.size(); k++)
            if (ItemStack.isSameItemSameComponents(kinds.get(k), s)) return counts.get(k);
        return 0;
    }

    // ---- Shared helpers ----

    /** Best container slot for this item: one already holding it but short, else an empty planned slot. */
    private static int findDest(AbstractContainerMenu menu, List<ItemStack> target, int size, ItemStack s) {
        int emptyMatch = -1;
        for (int i = 0; i < size && i < target.size(); i++) {
            if (!ItemStack.isSameItemSameComponents(target.get(i), s) || needed(menu, target, i) <= 0) continue;
            if (!menu.getSlot(i).getItem().isEmpty()) return i;
            if (emptyMatch < 0) emptyMatch = i;
        }
        return emptyMatch;
    }

    private static int needed(AbstractContainerMenu menu, List<ItemStack> target, int i) {
        ItemStack t = target.get(i), cur = menu.getSlot(i).getItem();
        if (t.isEmpty()) return 0;
        if (cur.isEmpty()) return t.getCount();
        if (!ItemStack.isSameItemSameComponents(cur, t)) return 0;
        return t.getCount() - cur.getCount();
    }

    private static void move(AbstractContainerMenu menu, int src, int dest, int needed) {
        int carried = menu.getSlot(src).getItem().getCount();
        click(menu, src, 0, ClickType.PICKUP);                                 // pick up
        if (carried <= needed) click(menu, dest, 0, ClickType.PICKUP);         // place all (or swap)
        else for (int i = 0; i < needed; i++) click(menu, dest, 1, ClickType.PICKUP); // place exactly what's needed
        if (!menu.getCarried().isEmpty()) click(menu, src, 0, ClickType.PICKUP); // put the rest back
    }

    private static void quickMove(AbstractContainerMenu menu, int slot) {
        click(menu, slot, 0, ClickType.QUICK_MOVE);
    }

    /** Leaves 'keep' items in the slot and puts the rest into an inventory slot. */
    private static boolean trim(AbstractContainerMenu menu, int slot, int keep, int containerSize) {
        ItemStack cur = menu.getSlot(slot).getItem();
        int dest = -1;
        for (int j = containerSize; j < menu.slots.size() && dest < 0; j++) {
            ItemStack s = menu.getSlot(j).getItem();
            if (s.isEmpty() || (ItemStack.isSameItemSameComponents(s, cur) && s.getCount() < s.getMaxStackSize())) dest = j;
        }
        if (dest < 0) return false;                                    // inventory full
        click(menu, slot, 0, ClickType.PICKUP);                        // pick up the whole stack
        for (int k = 0; k < keep; k++) click(menu, slot, 1, ClickType.PICKUP); // put back what should stay
        click(menu, dest, 0, ClickType.PICKUP);                        // rest goes into the inventory
        if (!menu.getCarried().isEmpty()) click(menu, slot, 0, ClickType.PICKUP); // anything left over goes back
        return true;
    }

    private static void click(AbstractContainerMenu menu, int slot, int button, ClickType type) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode != null && mc.player != null)
            mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, button, type, mc.player);
    }
}