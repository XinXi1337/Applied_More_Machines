package com.appliedmoremachines;

import appeng.api.config.PowerUnit;
import com.appliedmoremachines.hammer.HammerRecipes;
import com.appliedmoremachines.hammer.HammerWork;
import com.appliedmoremachines.sieve.SieveWork;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;

public final class HammerBlockEntity extends SieveBlockEntity {
    public static final String ID = "ae_hammer";
    private final HammerWork hammer = new HammerWork();

    public HammerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AE_HAMMER.get(), ModBlocks.AE_HAMMER.get(), pos, state, true);
    }
    @Override protected int workProgress() { return hammer.progress(); }
    @Override protected int workDuration() { return hammer.duration(); }
    @Override protected CompoundTag saveWork(HolderLookup.Provider lookup) { return hammer.save(lookup); }
    @Override protected void loadWork(CompoundTag tag, HolderLookup.Provider lookup) { hammer.load(tag, lookup); }
    @Override protected boolean acceptsMaterial(ItemStack stack) { return HammerRecipes.get(level).accepts(stack); }
    @Override public List<ItemStack> availableChoices() { return HammerRecipes.get(level).choices(); }
    @Override protected boolean process(ServerLevel world, ItemStack tool, int speed, int overclock) {
        int efficiency = tool.is(Items.MACE) ? 5 : enchant(tool, Enchantments.EFFICIENCY);
        return hammer.tick(this, INPUTS, HammerRecipes.get(world), tool, SieveWork.duration(speed, overclock, efficiency),
                PowerUnit.FE.convertTo(PowerUnit.AE, FEE_FE), () -> lootContext(world));
    }
}