package SortPlanner.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;

public final class ContainerCapture {
    public record Info(String key, String type, String dim, BlockPos pos, int size) {}

    private static BlockPos lastClicked = null;
    private static AbstractContainerScreen<?> openScreen = null;
    private static Info openInfo = null;
    private static long openTime = 0;

    private ContainerCapture() {}

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof LocalPlayer) lastClicked = hit.getBlockPos();
        return InteractionResult.PASS;
    }

    public static void toggleScan(Minecraft mc) {
        ScanData.scanning = !ScanData.scanning;
        String msg = ScanData.scanning
                ? "Sort Planner: scan started"
                : "Sort Planner: scan stopped (" + ScanData.CONTAINERS.size() + " containers)";
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(msg), true);
    }

    /** Info for the container screen currently open, or null. */
    public static Info currentInfo(Screen s) {
        return s == openScreen ? openInfo : null;
    }
    public static long openTime() { return openTime; }
    public static void onOpen(AbstractContainerScreen<?> screen) {
        if (screen == openScreen) return; // re-init after a window resize
        openTime = System.currentTimeMillis();
        openScreen = screen;
        openInfo = identify(screen, lastClicked);
        lastClicked = null;
    }

    public static void onClose(AbstractContainerScreen<?> screen) {
        if (screen != openScreen) return;
        Info info = openInfo;
        openScreen = null;
        openInfo = null;
        Minecraft mc = Minecraft.getInstance();
        if (info == null || mc.level == null) return;
        if (Plan.isTemp(info.key())) return;
        if (!ScanData.scanning && !Plan.has(info.key())) return;

        int[] before = Plan.progress();

        AbstractContainerMenu menu = screen.getMenu();
        List<ItemStack> slots = new ArrayList<>(info.size());
        for (int i = 0; i < info.size(); i++) slots.add(menu.getSlot(i).getItem().copy());
        ScanData.CONTAINERS.put(info.key(), new ScanData.ContainerRecord(info.type(), info.dim(), info.pos(), slots));
        Storage.save(mc.level.registryAccess());

        if (Plan.has(info.key()) && mc.player != null) {
            int[] p = Plan.progress();
            if (before[0] != before[1] && p[0] == p[1])
                mc.player.displayClientMessage(Component.literal("Sort Planner: sorting complete!"), true);
        }
    }

    private static Info identify(AbstractContainerScreen<?> screen, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (pos == null || mc.level == null) return null;

        AbstractContainerMenu menu = screen.getMenu();
        int size;
        if (menu instanceof ChestMenu cm) size = cm.getRowCount() * 9;
        else if (menu instanceof ShulkerBoxMenu) size = 27;
        else return null;

        BlockState state = mc.level.getBlockState(pos);
        Block block = state.getBlock();
        String dim = mc.level.dimension().toString();
        String type;
        BlockPos keyPos = pos;

        if (block instanceof EnderChestBlock) type = "Ender Chest";
        else if (block instanceof ShulkerBoxBlock) type = "Shulker Box";
        else if (block instanceof BarrelBlock) type = "Barrel";
        else if (block instanceof ChestBlock) {
            boolean trapped = block instanceof TrappedChestBlock;
            if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
                if (other.asLong() < keyPos.asLong()) keyPos = other;
                type = trapped ? "Large Trapped Chest" : "Large Chest";
            } else {
                type = trapped ? "Trapped Chest" : "Chest";
            }
        } else return null;

        String key = (block instanceof EnderChestBlock) ? "ender" : dim + "|" + keyPos.asLong();
        return new Info(key, type, dim, keyPos, size);
    }
}