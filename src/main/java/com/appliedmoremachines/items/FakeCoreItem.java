package com.appliedmoremachines.items;

import com.appliedmoremachines.adaptive.FakeTier;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

/** Borrowed appearance exists only on the client, the tier remains authoritative. */
public final class FakeCoreItem extends Item {
    private final FakeTier tier;
    public FakeCoreItem(FakeTier tier) { super(new Item.Properties()); this.tier = tier; }
    public FakeTier tier() { return tier; }
    @Override public Component getName(ItemStack stack) { return super.getName(stack).copy().withStyle(tier.color); }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        if (tier == FakeTier.REAL) lines.add(Component.translatable("tooltip.ae2mm.ae_real").withStyle(ChatFormatting.GRAY));
    }
    public static boolean isCore(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof FakeCoreItem;
    }
}
