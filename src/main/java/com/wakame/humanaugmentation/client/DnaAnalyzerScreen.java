package com.wakame.humanaugmentation.client;

import com.wakame.humanaugmentation.dna.DnaAnalyzerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class DnaAnalyzerScreen extends AbstractContainerScreen<DnaAnalyzerMenu> {
    private static final int BORDER = 0xFF28546B;
    private static final int BG = 0xFF0F1724;
    private static final int TEXT = 0xFFE2F4F8;

    public DnaAnalyzerScreen(DnaAnalyzerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 188;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        box(graphics, 0, 0, imageWidth, imageHeight, BORDER);
        box(graphics, 1, 1, imageWidth - 1, imageHeight - 1, BG);
        box(graphics, 7, 17, 169, 90, 0xFF182734);
        for (int i = 0; i < 3; i++) slot(graphics, 28 + i * 52, 48);
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++) slot(graphics, 8 + x * 18, 105 + y * 18);
        for (int x = 0; x < 9; x++) slot(graphics, 8 + x * 18, 163);
        box(graphics, 12, 72, 164, 79, BORDER);
        box(graphics, 13, 73, 163, 78, BG);
        int total = menu.requiredProgress();
        if (total > 0 && menu.progress() > 0) {
            int width = Math.clamp(150 * menu.progress() / total, 0, 150);
            box(graphics, 13, 73, 13 + width, 78, 0xFF36CCB6);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 6, TEXT, false);
        graphics.drawCenteredString(font, Component.translatable("screen.humanaugmentation.dna_" + menu.statusKey()),
                88, 21, TEXT);
        label(graphics, "sample", 36);
        label(graphics, "reagent", 88);
        label(graphics, "output", 140);
        graphics.drawCenteredString(font, menu.energy() + " / 32000 FE", 88, 81, TEXT);
        graphics.drawString(font, playerInventoryTitle, 8, 94, TEXT, false);
    }

    private void label(GuiGraphics graphics, String name, int center) {
        graphics.drawCenteredString(font, Component.translatable("screen.humanaugmentation.dna_slot_" + name),
                center, 36, TEXT);
    }

    private void slot(GuiGraphics graphics, int x, int y) {
        box(graphics, x - 1, y - 1, x + 17, y + 17, BORDER);
        box(graphics, x, y, x + 16, y + 16, 0xFF1F3445);
    }

    private void box(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        graphics.fill(leftPos + x1, topPos + y1, leftPos + x2, topPos + y2, color);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
