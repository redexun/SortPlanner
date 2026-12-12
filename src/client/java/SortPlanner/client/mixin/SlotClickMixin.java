package SortPlanner.client.mixin;

import SortPlanner.client.AutoFill;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class SlotClickMixin {
    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void sortplanner$smartShiftClick(Slot slot, int slotId, int button, ClickType type, CallbackInfo ci) {
        if (type == ClickType.QUICK_MOVE && slot != null
                && AutoFill.redirectShiftClick((AbstractContainerScreen<?>) (Object) this, slot)) {
            ci.cancel();
        }
    }
}