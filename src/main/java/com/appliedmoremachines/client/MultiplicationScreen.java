package com.appliedmoremachines.client;

import appeng.client.gui.Icon;
import com.appliedmoremachines.mixin.UpgradeSlotPositionAccess;
import com.appliedmoremachines.production.MultiplicationSlot;
import java.util.*;
import java.util.function.Function;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class MultiplicationScreen {
    private MultiplicationScreen() {}
    private static boolean sidebarSlot(Slot slot) { return slot.x == 180; }
    public static int panelHeight(net.minecraft.world.inventory.AbstractContainerMenu menu, int padding) {
        int count = 0;
        for (Slot slot : menu.slots) if (sidebarSlot(slot) && slot.isActive()) count++;
        return count == 0 ? 0 : count * 18 + padding;
    }
    public static void drawSlots(GuiGraphics graphics, net.minecraft.world.inventory.AbstractContainerMenu menu,
            int left, int top, int firstY) {
        drawSlots(graphics, menu.slots, left, top, firstY);
    }
    public static void drawSlots(GuiGraphics graphics, List<Slot> slots, int left, int top, int firstY) {
        int y = firstY;
        for (Slot slot : slots) {
            if (!sidebarSlot(slot) || !slot.isActive()) continue;
            ((UpgradeSlotPositionAccess) slot).ae2mm$setY(y);
            if (!(slot instanceof MultiplicationSlot)) {
                Icon.SLOT_BACKGROUND.getBlitter().dest(left + slot.x - 1, top + y - 1).blit(graphics);
                if (!slot.hasItem()) Icon.BACKGROUND_UPGRADE.getBlitter().dest(left + slot.x, top + y).blit(graphics);
            }
            y += 18;
        }
    }
    public static void background(GuiGraphics graphics, Slot slot) {
        int x = slot.x, y = slot.y;
        Icon.SLOT_BACKGROUND.getBlitter().dest(x - 1, y - 1).blit(graphics);
        if (!slot.hasItem()) Icon.BACKGROUND_UPGRADE.getBlitter().dest(x, y).blit(graphics);
    }
    public static boolean tooltip(GuiGraphics graphics, Font font, Slot hovered, ItemStack carried,
            int x, int y, Function<ItemStack, List<Component>> itemTooltip) {
        if (!(hovered instanceof MultiplicationSlot) || !hovered.isActive() || !carried.isEmpty()) return false;
        List<Component> lines = new ArrayList<>();
        if (hovered.hasItem()) { lines.addAll(itemTooltip.apply(hovered.getItem())); lines.add(Component.empty()); }
        lines.add(Component.translatable("gui.ae2mm.available_upgrades"));
        lines.add(Component.translatable("gui.ae2mm.upgrade_limit",
                Component.translatable("item.data_energistics.multiplication_card"), 1).withStyle(net.minecraft.ChatFormatting.GRAY));
        graphics.renderComponentTooltip(font, lines, x, y);
        return true;
    }
}
