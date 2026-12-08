package com.appliedmoremachines.mixin;

import dev.latvian.mods.kubejs.recipe.NamespaceFunction;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Scriptable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.recipe.NamespaceFunction", remap = false)
abstract class KubeUpgradeNamespaceMixin {
    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private void ae2mm$upgrade(Context context, String name, Scriptable start, CallbackInfoReturnable<Object> cir) {
        if (!name.equals("upgrade") || !((NamespaceFunction) (Object) this).getMod().equals("ae2mm")) return;
        var function = ((NamespaceFunction) (Object) this).get(context, "upgrade_disable", start);
        if (function == null) return;
        Scriptable group = context.newObject(start);
        group.put(context, "disable", group, function);
        cir.setReturnValue(group);
    }
}
