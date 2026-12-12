package SortPlanner.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

public class SortPlannerClient implements ClientModInitializer {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("sortplanner", "main"));

    private static KeyMapping scanKey;
    private static KeyMapping debugKey;
    private static KeyMapping planKey;
    private static KeyMapping displayKey;
    private static KeyMapping outlineKey;
    private static KeyMapping settingsKey;

    private static final Set<Screen> hooked = Collections.newSetFromMap(new WeakHashMap<>());

    @Override
    public void onInitializeClient() {
        Settings.load();

        scanKey = register("key.sortplanner.scan", GLFW.GLFW_KEY_K);
        debugKey = register("key.sortplanner.debug", GLFW.GLFW_KEY_J);
        planKey = register("key.sortplanner.plan", GLFW.GLFW_KEY_L);
        displayKey = register("key.sortplanner.display", GLFW.GLFW_KEY_O);
        outlineKey = register("key.sortplanner.outlines", GLFW.GLFW_KEY_I);
        settingsKey = register("key.sortplanner.settings", GLFW.GLFW_KEY_U);

        OutlineRenderer.init();

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            AutoFill.tick(mc);
            while (scanKey.consumeClick()) ContainerCapture.toggleScan(mc);
            while (debugKey.consumeClick()) mc.setScreen(new DebugScreen());
            while (settingsKey.consumeClick()) mc.setScreen(new SettingsScreen(null));
            while (planKey.consumeClick()) {
                ScanData.scanning = false;
                String msg = Planner.run(mc);
                if (mc.player != null) mc.player.displayClientMessage(Component.literal(msg), true);
            }
            while (displayKey.consumeClick()) {
                PlanOverlay.mode = PlanOverlay.mode.next();
                Settings.save();
                if (mc.player != null)
                    mc.player.displayClientMessage(Component.literal("Sort Planner display: " + PlanOverlay.mode), true);
            }
            while (outlineKey.consumeClick()) {
                Settings.showOutlines = !Settings.showOutlines;
                Settings.save();
                if (mc.player != null)
                    mc.player.displayClientMessage(Component.literal("Sort Planner outlines: "
                            + (Settings.showOutlines ? "ON" : "OFF")), true);
            }
        });

        UseBlockCallback.EVENT.register(ContainerCapture::onUseBlock);

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
            ContainerCapture.onOpen(acs);
            if (hooked.add(screen)) {   // only once per screen, even after window resizes
                ScreenEvents.remove(screen).register(s -> ContainerCapture.onClose(acs));
                ScreenEvents.afterRender(screen).register((s, g, mx, my, d) -> PlanOverlay.render(acs, g));
            }

            ContainerCapture.Info info = ContainerCapture.currentInfo(acs);
            if (info != null && (Plan.has(info.key()) || info.type().equals("Shulker Box"))) {
                PanelLayout L = PanelLayout.compute(acs, info.size());
                int bw = (L.w() - 2) / 2;
                int x1 = L.x(), x2 = L.x() + bw + 2, y1 = L.buttonsY(), y2 = y1 + 22;
                button(screen, "Fill", "Fill from inventory: moves items from your inventory into their planned slots here.",
                        x1, y1, bw, () -> AutoFill.startFill(acs));
                button(screen, "Sort", "Sort within container: rearranges items inside this container to match the plan.",
                        x2, y1, bw, () -> AutoFill.startSort(acs));
                button(screen, "Take out", "Take out misplaced: moves everything this container shouldn't hold into your inventory.",
                        x1, y2, bw, () -> AutoFill.startTakeOut(acs));
                button(screen, "Swap", "Swap with inventory: if both are full, swaps wrong items here for correct ones from your inventory.",
                        x2, y2, bw, () -> AutoFill.startSwap(acs));
            }
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> Storage.onJoin(mc, handler.registryAccess()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> Storage.onLeave());
    }

    private static void button(Screen screen, String label, String tip, int x, int y, int w, Runnable action) {
        Screens.getButtons(screen).add(Button.builder(Component.literal(label), b -> action.run())
                .bounds(x, y, w, 20).tooltip(Tooltip.create(Component.literal(tip))).build());
    }

    private static KeyMapping register(String name, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, key, CATEGORY));
    }
}