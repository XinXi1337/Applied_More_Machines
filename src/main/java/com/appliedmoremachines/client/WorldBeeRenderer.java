package com.appliedmoremachines.client;

import com.appliedmoremachines.WorldInteractionBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import cy.jdkdigital.productivebees.common.crafting.ingredient.BeeIngredientFactory;
import cy.jdkdigital.productivebees.util.BeeCreator;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.item.ItemStack;

final class WorldBeeRenderer {
    private record Model(ItemStack egg,Bee bee) {}
    private static final WeakHashMap<WorldInteractionBlockEntity,Model> CACHE=new WeakHashMap<>();
    static void draw(WorldInteractionBlockEntity machine,PoseStack pose,MultiBufferSource buffers,int light,float tick){
        var cached=CACHE.get(machine);var egg=machine.beeEgg();
        if(cached==null || !ItemStack.isSameItemSameComponents(cached.egg(),egg)){
            Bee bee=null;
            for(var ingredient:BeeIngredientFactory.getOrCreateList().values()){
                if(ingredient!=null && ItemStack.isSameItemSameComponents(BeeCreator.getSpawnEgg(ingredient.getBeeType()),egg) && ingredient.getCachedEntity(machine.getLevel()) instanceof Bee model){bee=model;break;}
            }
            cached=new Model(egg.copy(),bee);CACHE.put(machine,cached);
        }
        if(cached.bee()!=null){pose.translate(.5,.42,.5);pose.scale(.55f,.55f,.55f);Minecraft.getInstance().getEntityRenderDispatcher().render(cached.bee(),0,0,0,0,tick,pose,buffers,light);}
    }
}
