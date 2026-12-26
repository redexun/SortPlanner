package SortPlanner.client;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;

/** In-world outlines for planned containers: green = sorted, red = still needs work. */
public final class OutlineRenderer {
    private static final int GREEN = 0xD933FF33;
    private static final int RED = 0xD9FF3333;
    private static final float WIDTH = 3.0f;

    private OutlineRenderer() {}

    public static void init() {
        LevelRenderEvents.BEFORE_GIZMOS.register(ctx -> draw());
    }

    private static void draw() {
        if (!Settings.showOutlines) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || Plan.TARGETS.isEmpty()) return;

        try {
            String dim = mc.level.dimension().toString();
            double range = Settings.outlineRange;
            double rangeSq = range * range;

            for (String key : Plan.TARGETS.keySet()) {
                if (key.equals("ender") || Plan.isTemp(key)) continue;
                ScanData.ContainerRecord r = ScanData.CONTAINERS.get(key);
                if (r == null || !r.dimension().equals(dim)) continue;

                BlockPos p = r.pos();
                if (mc.player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) > rangeSq) continue;

                boolean done = true;
                for (int i = 0; i < r.slots().size(); i++) {
                    if (!Plan.isCorrect(key, i)) { done = false; break; }
                }

                AABB box = new AABB(p).inflate(0.002);
                BlockState st = mc.level.getBlockState(p);
                if (st.getBlock() instanceof ChestBlock && st.hasProperty(ChestBlock.TYPE)
                        && st.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                    BlockPos other = p.relative(ChestBlock.getConnectedDirection(st));
                    box = box.minmax(new AABB(other).inflate(0.002));
                }

                GizmoProperties props = Gizmos.cuboid(box, GizmoStyle.stroke(done ? GREEN : RED, WIDTH));
                if (Settings.outlinesThroughWalls) props.setAlwaysOnTop();
            }
        } catch (RuntimeException e) {
            System.err.println("[SortPlanner] Outlines failed, turning them off: " + e);
            Settings.showOutlines = false;
        }
    }
}