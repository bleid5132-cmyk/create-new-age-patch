package com.createnewagepatch.mixin;

import com.createnewagepatch.pylon.PylonRegistry;
import com.simibubi.create.content.kinetics.crafter.MechanicalCrafterBlockEntity;
import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * v1.2.16: the Mechanical Crafter assembly that produces the Neodymium Magnet takes 60 seconds (1200 ticks)
 * of running time. Create starts the CRAFTING phase with countDown = 2000 and subtracts
 * clamp(|speed|, 4, 250) every tick, so the normal phase lasts well under a few seconds.
 *
 * While the crafter is in CRAFTING and its result is the Neodymium Magnet, a per-block-entity tick counter
 * runs (only while the crafter has rotational speed). Until 1200 ticks have elapsed, countDown is kept well
 * above zero before Create decrements it, so the phase cannot finish; once 1200 ticks are reached, countDown
 * is set to 0 so Create finishes the phase on that tick (it finishes when countDown drops below 0).
 * Every other Mechanical Crafter recipe is untouched. Any unexpected reflection failure disables the
 * slowdown instead of crashing.
 */
@Mixin(value = MechanicalCrafterBlockEntity.class, remap = false)
public abstract class MechanicalCrafterBlockEntityMixin extends MechanicalCrafterBlockEntity {

    @Shadow protected int countDown;
    @Shadow protected RecipeGridHandler.GroupedItems groupedItems;

    @Unique private int cnap$neoCraftTicks;

    protected MechanicalCrafterBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void cnap$slowNeodymiumMagnetCrafting(CallbackInfo ci) {
        try {
            if (!"CRAFTING".equals(cnap$phaseName()) || !cnap$isNeodymiumMagnetResult()) {
                cnap$neoCraftTicks = 0;
                return;
            }
            if (getSpeed() != 0) {
                cnap$neoCraftTicks++;
            }
            if (cnap$neoCraftTicks < 1200) {
                // Max decrement per tick is 250; keep a safe margin so countDown stays > 0.
                if (countDown <= 300) {
                    countDown = 2000;
                }
            } else if (getSpeed() != 0) {
                countDown = 0;
            }
        } catch (Throwable t) {
            cnap$neoCraftTicks = 0;
        }
    }

    @Unique
    private String cnap$phaseName() {
        // 'phase' is protected, so a subclass mixin can read it; its enum type is package-private,
        // therefore only Object/Enum members are used.
        Object ph = this.phase;
        return ph == null ? "" : ph.toString();
    }

    @Unique
    private boolean cnap$isNeodymiumMagnetResult() {
        if (!(groupedItems instanceof GroupedItemsAccessor accessor)) {
            return false;
        }
        Map<Pair<Integer, Integer>, ItemStack> grid = accessor.cnap$getGrid();
        if (grid == null) {
            return false;
        }
        for (ItemStack stack : grid.values()) {
            if (stack != null && !stack.isEmpty() && stack.is(PylonRegistry.NEODYMIUM_MAGNET_ITEM.get())) {
                return true;
            }
        }
        return false;
    }
}
