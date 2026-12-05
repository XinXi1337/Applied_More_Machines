package com.appliedmoremachines.integration;

import appeng.helpers.patternprovider.PatternContainer;
import com.appliedmoremachines.FactoryPatternBlockEntity;
import com.appliedmoremachines.MultiblockDisplayBlockEntity;
import com.appliedmoremachines.ReactorPatternBlockEntity;
import java.lang.reflect.Constructor;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class EaepPatternHost {
    public static boolean isAssembly(PatternContainer container) {
        return container instanceof FactoryPatternBlockEntity || container instanceof ReactorPatternBlockEntity
                || container instanceof MultiblockDisplayBlockEntity display && display.role() == MultiblockDisplayBlockEntity.Role.PATTERN;
    }

    public static Object locator(PatternContainer container) {
        if (!isAssembly(container) || !(container instanceof BlockEntity host) || host.getLevel() == null
                || host.isRemoved() || !container.isVisibleInTerminal() || Locator.FACTORY == null) return null;
        try {
            return Locator.FACTORY.newInstance(host.getBlockPos().asLong(), "", host.getLevel().dimension().location().toString());
        } catch (ReflectiveOperationException ex) { return null; }
    }

    private static final class Locator {
        private static final Constructor<?> FACTORY = resolve();
        private static Constructor<?> resolve() {
            try {
                var ctor = Class.forName("com.extendedae_plus.util.uploadPattern.ProviderUploadUtil$HostLocator")
                        .getDeclaredConstructor(long.class, String.class, String.class);
                return ctor.trySetAccessible() ? ctor : null;
            } catch (ReflectiveOperationException | LinkageError ex) { return null; }
        }
    }
    private EaepPatternHost() {}
}