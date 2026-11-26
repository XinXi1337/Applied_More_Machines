package com.appliedmoremachines.integration;

import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import dev.shadowsoffire.apotheosis.affix.salvaging.SalvagingMenu;
import dev.shadowsoffire.apotheosis.affix.salvaging.SalvagingRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class SalvagingRecipes {
    private SalvagingRecipes() {}

    public record Plan(double fee, List<ItemStack> fixed, List<SalvagingRecipe.OutputData> nativeOutputs) {
        public List<ItemStack> results(Level level, ItemStack input, boolean maximum) {
            if (!fixed.isEmpty()) return fixed.stream().map(ItemStack::copy).toList();
            var result = new ArrayList<ItemStack>();
            for (var output : nativeOutputs) {
                int count = maximum ? SalvagingMenu.getSalvageCounts(output, input)[1]
                        : SalvagingMenu.getSalvageCount(output, input, level.getRandom());
                if (count > 0) result.add(output.stack().copyWithCount(count));
            }
            return result;
        }
    }

    public static Plan find(Level level, ItemStack stack) {
        if (level == null || stack.isEmpty()) return null;
        var rules = MachineProcessingRecipes.forMachine(level, "salvaging");
        var key = AEItemKey.of(stack);
        for (var holder : rules.additions()) {
            var rule = holder.value();
            if (rule.inputs().getFirst().what().equals(key)) return new Plan(rule.energy() < 0 ? 64 : rule.energy(),
                    rule.outputs().stream().map(MachineProcessingRecipe::item).toList(), List.of());
        }
        var matches = SalvagingMenu.findMatch(level, stack).stream().filter(h -> rules.allows(h.id())).toList();
        if (matches.isEmpty()) return null;
        return new Plan(matches.stream().mapToDouble(h -> rules.energy(h.id(), 64)).max().orElse(64), List.of(),
                matches.stream().flatMap(h -> h.value().getOutputs().stream()).toList());
    }
}
