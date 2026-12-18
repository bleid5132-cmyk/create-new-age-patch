package com.createnewagepatch.mixin;

import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** Exposes the package-private grid of Create's crafter GroupedItems without reflection. */
@Mixin(value = RecipeGridHandler.GroupedItems.class, remap = false)
public interface GroupedItemsAccessor {
    @Accessor("grid")
    Map<Pair<Integer, Integer>, ItemStack> cnap$getGrid();
}
