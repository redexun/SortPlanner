package SortPlanner.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ScanData {
    public record ContainerRecord(String type, String dimension, BlockPos pos, List<ItemStack> slots) {}

    /** Key = dimension|position (or "ender"). Keeps the order containers were first opened. */
    public static final Map<String, ContainerRecord> CONTAINERS = new LinkedHashMap<>();
    public static boolean scanning = false;

    private ScanData() {}
}