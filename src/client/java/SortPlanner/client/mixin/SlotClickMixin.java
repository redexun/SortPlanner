package SortPlanner.client.mixin;

import SortPlanner.client.AutoFill;
import SortPlanner.client.Marker;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class SlotClickMixin {
    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void sortplanner$smartShiftClick(Slot slot, int slotId, MouseButtonEvent mouseEvent, ContainerInput type, CallbackInfo ci) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        if (slot != null && Marker.click(self, slot)) { ci.cancel(); return; }
        if (type == ContainerInput.QUICK_MOVE && slot != null && AutoFill.redirectShiftClick(self, slot)) {
            ci.cancel();
        }
    }
}