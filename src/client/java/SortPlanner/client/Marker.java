package SortPlanner.client;

import SortPlanner.client.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** "Mark new items" mode: click inventory slots, then add those stacks to the plan. */
public final class Marker {
    private static AbstractContainerScreen<?> screen = null;
    private static boolean active = false;
    private static final Set<Integer> marked = new LinkedHashSet<>();
    private static Button button = null;

    private Marker() {}

    public static void onInit(AbstractContainerScreen<?> s, Button b) {
        if (screen != s) { screen = s; active = false; marked.clear(); }
        button = b;
    }

    /** The Mark / Add button was pressed. */
    public static void press(AbstractContainerScreen<?> s) {
        if (!active) { active = true; marked.clear(); return; }
        List<ItemStack> items = new ArrayList<>();
        for (int idx : marked) {
            ItemStack st = s.getMenu().getSlot(idx).getItem();
            if (!st.isEmpty()) items.add(st.copy());
        }
        active = false;
        marked.clear();
        if (items.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        String msg = Planner.addItems(mc, items);
        if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(msg));
    }

    /** Called from the slot-click mixin. Returns true if the click was used for marking. */
    public static boolean click(AbstractContainerScreen<?> s, Slot slot) {
        if (!active || s != screen) return false;
        ContainerCapture.Info info = ContainerCapture.currentInfo(s);
        if (info == null || slot.index < info.size()) return false;   // only inventory slots
        if (!slot.getItem().isEmpty() && !marked.remove(slot.index)) marked.add(slot.index);
        return true;
    }

    public static void render(AbstractContainerScreen<?> s, GuiGraphicsExtractor g) {
        if (s != screen) return;
        if (button != null)
            button.setMessage(Component.literal(!active ? "Mark new" : marked.isEmpty() ? "Cancel" : "Add (" + marked.size() + ")"));
        if (!active) return;

        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) s;
        int left = acc.sortplanner$leftPos(), top = acc.sortplanner$topPos();
        g.nextStratum();
        for (int idx : marked) {
            Slot sl = s.getMenu().getSlot(idx);
            int x = left + sl.x, y = top + sl.y, c = 0xFF30A0FF;
            g.fill(x, y, x + 16, y + 16, 0x6030A0FF);
            g.fill(x - 1, y - 1, x + 17, y, c);
            g.fill(x - 1, y + 16, x + 17, y + 17, c);
            g.fill(x - 1, y, x, y + 16, c);
            g.fill(x + 16, y, x + 17, y + 16, c);
        }
        g.centeredText(Minecraft.getInstance().font, "Click the new items in your inventory, then press Add",
                s.width / 2, Math.max(2, top - 12), 0xFF55AAFF);
    }
}