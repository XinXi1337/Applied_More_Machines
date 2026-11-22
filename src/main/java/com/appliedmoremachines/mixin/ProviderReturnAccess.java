package com.appliedmoremachines.mixin;

import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.GenericStack;
import appeng.helpers.patternprovider.PatternProviderLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = PatternProviderLogic.class, remap = false)
public interface ProviderReturnAccess {
    @Accessor("mainNode") IManagedGridNode amm$returnNode();
    @Accessor("actionSource") IActionSource amm$returnSource();
    @Invoker("onStackReturnedToNetwork") void amm$returned(GenericStack stack);

}
