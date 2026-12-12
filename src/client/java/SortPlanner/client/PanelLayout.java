package SortPlanner.client;

import SortPlanner.client.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** Where the mirror panel and its buttons go, adapted to GUI scale and window size. */
public record PanelLayout(int x, int y, float scale, int w, int h, int buttonsY) {
    public static final int BASE_W = 9 * 18 + 8;
    public static final int BUTTONS_H = 90;

    public static PanelLayout compute(AbstractContainerScreen<?> screen, int slots) {
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
        int left = acc.sortplanner$leftPos();
        int right = left + acc.sortplanner$imageWidth();
        int baseH = ((slots + 8) / 9) * 18 + 22;

        int spaceL = left - 6, spaceR = screen.width - right - 6;
        boolean onLeft = spaceL >= BASE_W || spaceL >= spaceR;
        int space = onLeft ? spaceL : spaceR;

        float s = Math.min(1f, space / (float) BASE_W);
        s = Math.min(s, (screen.height - 4 - BUTTONS_H) / (float) baseH);
        s = Math.max(0.4f, s);

        int w = Math.round(BASE_W * s), h = Math.round(baseH * s);
        int x = onLeft ? left - w - 4 : right + 4;
        x = Math.max(2, Math.min(x, screen.width - w - 2));
        int y = Math.max(2, Math.min(acc.sortplanner$topPos(), screen.height - 2 - BUTTONS_H - h));
        return new PanelLayout(x, y, s, w, h, y + h + 4);
    }
}