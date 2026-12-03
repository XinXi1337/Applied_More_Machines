package com.appliedmoremachines.genebank;

import cy.jdkdigital.productivebees.ProductiveBees;
import cy.jdkdigital.productivebees.capabilities.attributes.BeeAttributesHandler;
import cy.jdkdigital.productivebees.common.item.BeeCage;
import cy.jdkdigital.productivebees.init.ModDataComponents;
import cy.jdkdigital.productivebees.setup.BeeReloadListener;
import cy.jdkdigital.productivebees.util.GeneAttribute;
import cy.jdkdigital.productivebees.util.GeneGroup;
import cy.jdkdigital.productivebees.util.GeneValue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Only reached through the Productive Bees gated machine. */
public final class ProductiveGeneBank {
    private static final String ATTACHMENTS = "neoforge:attachments";
    private static final String NAMESPACE = "productivebees";
    private static final String CONFIGURABLE = "productivebees:configurable_bee";
    public static final String EGG_MARK = "ae2mm_gene_bank";
    private static final ResourceLocation TREAT = ResourceLocation.parse("productivebees:honey_treat");
    private static final GeneAttribute[] ATTRIBUTES = {GeneAttribute.PRODUCTIVITY, GeneAttribute.WEATHER_TOLERANCE,
            GeneAttribute.BEHAVIOR, GeneAttribute.TEMPER, GeneAttribute.ENDURANCE};
    private static final GeneValue[][] VALUES = {
            {GeneValue.PRODUCTIVITY_NORMAL,GeneValue.PRODUCTIVITY_MEDIUM,GeneValue.PRODUCTIVITY_HIGH,GeneValue.PRODUCTIVITY_VERY_HIGH},
            {GeneValue.WEATHER_TOLERANCE_NONE,GeneValue.WEATHER_TOLERANCE_RAIN,GeneValue.WEATHER_TOLERANCE_ANY},
            {GeneValue.BEHAVIOR_DIURNAL,GeneValue.BEHAVIOR_NOCTURNAL,GeneValue.BEHAVIOR_METATURNAL},
            {GeneValue.TEMPER_AGGRESSIVE,GeneValue.TEMPER_HOSTILE,GeneValue.TEMPER_NORMAL,GeneValue.TEMPER_PASSIVE},
            {GeneValue.ENDURANCE_WEAK,GeneValue.ENDURANCE_NORMAL,GeneValue.ENDURANCE_MEDIUM,GeneValue.ENDURANCE_STRONG}
    };

    private static String attachmentKey() {
        var id = NeoForgeRegistries.ATTACHMENT_TYPES.getKey(ProductiveBees.ATTRIBUTE_HANDLER.get());
        return id == null ? null : id.toString();
    }

    private static boolean recognizedBee(String entity, CompoundTag data, boolean cage) {
        var id = ResourceLocation.tryParse(entity);
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return false;
        if (entity.equals("minecraft:bee")) return cage;
        if (!NAMESPACE.equals(id.getNamespace())) return false;
        if (entity.equals(CONFIGURABLE)) {
            var species = ResourceLocation.tryParse(data.getString("type"));
            return species != null && BeeReloadListener.INSTANCE.getData(species) != null;
        }
        return cage ? data.getBoolean("isProductiveBee") : true;
    }

    public static boolean extractionInput(ItemStack stack) {
        if (!stack.is(Items.BEE_SPAWN_EGG)) return false;
        var data = stack.get(DataComponents.ENTITY_DATA);
        if (data == null) return true;
        var tag = data.copyTag();
        return !tag.contains("id") || tag.getString("id").equals("minecraft:bee");
    }

    public static boolean modificationInput(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId.equals(TREAT)) return true;
        if (!NAMESPACE.equals(itemId.getNamespace())) return false;
        if (stack.getItem() instanceof BeeCage && BeeCage.isFilled(stack)) {
            var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            return recognizedBee(data.getString("entity"), data, true);
        }
        if (!(stack.getItem() instanceof SpawnEggItem egg) || !itemId.getPath().startsWith("spawn_egg_")) return false;
        var data = stack.getOrDefault(DataComponents.ENTITY_DATA, CustomData.EMPTY).copyTag();
        var type = egg.getType(stack);
        if (type == null) return false;
        var intended = egg.getType(stack.getItem().getDefaultInstance());
        return type == intended && recognizedBee(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString(), data, false);
    }

    public static long[] extract(ItemStack stack, int count, HolderLookup.Provider lookup) {
        var result = new long[GeneBankTraits.COUNT];
        var data = stack.getOrDefault(DataComponents.ENTITY_DATA, CustomData.EMPTY).copyTag();
        var attachments = data.getCompound(ATTACHMENTS);
        var key = attachmentKey();
        for (int copy = 0; copy < count; copy++) {
            // This is also the handler Productive Bees creates when a plain vanilla bee joins the world.
            var nativeGenes = new BeeAttributesHandler();
            if (key != null && attachments.contains(key, Tag.TAG_COMPOUND)) nativeGenes.deserializeNBT(lookup, attachments.getCompound(key));
            for (int i = 0; i < result.length; i++) {
                var value = nativeGenes.getAttributeValue(ATTRIBUTES[i]);
                for (int rank = 0; rank < VALUES[i].length; rank++) {
                    if (VALUES[i][rank] == value) { result[i] += GeneBankTraits.at(i).cost(rank); break; }
                }
            }
        }
        return result;
    }

    public static ItemStack modify(ItemStack input, int[] profile, HolderLookup.Provider lookup) {
        if (!modificationInput(input)) return ItemStack.EMPTY;
        var output = input.copyWithCount(1);
        if (TREAT.equals(BuiltInRegistries.ITEM.getKey(input.getItem()))) {
            var genes = new ArrayList<GeneGroup>();
            for (int i = 0; i < ATTRIBUTES.length; i++)
                genes.add(new GeneGroup(ATTRIBUTES[i], VALUES[i][profile[i]].getSerializedName(), 100));
            output.set(ModDataComponents.GENE_GROUP_LIST, List.copyOf(genes));
        } else {
            var key = attachmentKey();
            if (key == null) return ItemStack.EMPTY;
            boolean cage = input.getItem() instanceof BeeCage;
            var component = cage ? DataComponents.CUSTOM_DATA : DataComponents.ENTITY_DATA;
            var data = output.getOrDefault(component, CustomData.EMPTY).copyTag();
            if (!cage && input.getItem() instanceof SpawnEggItem egg) data.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(egg.getType(input)).toString());
            var attachments = data.getCompound(ATTACHMENTS);
            var nativeGenes = new BeeAttributesHandler();
            for (int i = 0; i < ATTRIBUTES.length; i++) nativeGenes.setAttributeValue(ATTRIBUTES[i], VALUES[i][profile[i]]);
            attachments.put(key, nativeGenes.serializeNBT(lookup));
            data.put(ATTACHMENTS, attachments);
            output.set(component, CustomData.of(data));
            if (!cage) CustomData.update(DataComponents.CUSTOM_DATA, output, marker -> marker.putBoolean(EGG_MARK, true));
        }
        return output;
    }

    public static void restoreOffspringGenes(ItemStack egg, Bee offspring) {
        if (!modificationInput(egg) || !(egg.getItem() instanceof SpawnEggItem item) || item.getType(egg) != offspring.getType()) return;
        var id = attachmentKey();
        var data = egg.getOrDefault(DataComponents.ENTITY_DATA, CustomData.EMPTY).copyTag().getCompound(ATTACHMENTS);
        if (id == null || !data.contains(id, Tag.TAG_COMPOUND)) return;
        var genes = new BeeAttributesHandler();
        genes.deserializeNBT(offspring.registryAccess(), data.getCompound(id));
        offspring.setData(ProductiveBees.ATTRIBUTE_HANDLER, genes);
    }

    private ProductiveGeneBank() {}
}
