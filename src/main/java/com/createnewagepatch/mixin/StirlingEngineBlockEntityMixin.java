package com.createnewagepatch.mixin;

import com.createnewagepatch.IStirlingHeatControl;
import com.createnewagepatch.StirlingHeat;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.heat.stirling.StirlingEngineBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds a per-engine target heat (100..3000 T, default 100 T) to the Create: New Age Stirling Engine.
 *
 * Vanilla CNA tick (once per second, after averaging heat with neighbours):
 *   heat > 100 -> consume 100 T, speed 32 RPM (full tier)
 *   heat > 50  -> consume 50 T,  speed 16 RPM (low tier)
 *   otherwise  -> speed 0
 * Here the "100" becomes the target heat T and the "50" becomes T/2, so T = 100 is exactly vanilla behaviour.
 * Speed stays 16/32 RPM (safe for Create networks); the stress capacity is scaled by T/100 instead.
 */
@Mixin(value = StirlingEngineBlockEntity.class, remap = false)
public abstract class StirlingEngineBlockEntityMixin extends GeneratingKineticBlockEntity implements IStirlingHeatControl {

    @Unique
    private int cnap$targetHeat = StirlingHeat.MIN;

    protected StirlingEngineBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public int cnap$getTargetHeat() {
        return cnap$targetHeat;
    }

    @Override
    public void cnap$setTargetHeat(int value) {
        int clamped = StirlingHeat.clamp(value);
        if (clamped == cnap$targetHeat) return;
        cnap$targetHeat = clamped;
        setChanged();
        if (level != null && !level.isClientSide) {
            // Re-evaluate the network capacity with the new multiplier (speed itself is unchanged).
            updateGeneratedRotation();
            sendData();
        }
    }

    // ---- heat consumption thresholds / amounts in tick() ----

    @ModifyConstant(method = "tick", constant = @Constant(floatValue = 100.0F), remap = false)
    private float cnap$fullTierHeat(float original) {
        return cnap$targetHeat;
    }

    @ModifyConstant(method = "tick", constant = @Constant(floatValue = 50.0F), remap = false)
    private float cnap$lowTierHeat(float original) {
        return cnap$targetHeat / 2.0F;
    }

    // ---- output scaling ----

    @Inject(method = "calculateAddedStressCapacity", at = @At("RETURN"), cancellable = true, remap = false)
    private void cnap$scaleStressCapacity(CallbackInfoReturnable<Float> cir) {
        float scaled = cir.getReturnValueF() * StirlingHeat.multiplier(cnap$targetHeat);
        this.lastCapacityProvided = scaled;
        cir.setReturnValue(scaled);
    }

    // ---- goggle tiers ----

    @Inject(method = "getHeatTiers", at = @At("HEAD"), cancellable = true, remap = false)
    private void cnap$scaledTiers(CallbackInfoReturnable<float[]> cir) {
        cir.setReturnValue(new float[]{cnap$targetHeat / 2.0F, (float) cnap$targetHeat});
    }

    @Inject(method = "getTierHeat", at = @At("HEAD"), cancellable = true, remap = false)
    private void cnap$scaledTierHeat(CallbackInfoReturnable<Float> cir) {
        float speed = ((StirlingEngineBlockEntity) (Object) this).speed;
        cir.setReturnValue(speed / 32.0F * cnap$targetHeat);
    }

    @Inject(method = "addToGoggleTooltip", at = @At("RETURN"), remap = false)
    private void cnap$goggleLine(List<Component> tooltip, boolean sneaking, CallbackInfoReturnable<Boolean> cir) {
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.target_heat",
                cnap$targetHeat, String.format(java.util.Locale.ROOT, "%.1f", StirlingHeat.multiplier(cnap$targetHeat))))
                .withStyle(ChatFormatting.GOLD));
    }

    // ---- persistence + sync ----

    @Inject(method = "write", at = @At("TAIL"), remap = false)
    private void cnap$write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        tag.putInt(StirlingHeat.NBT_KEY, cnap$targetHeat);
    }

    @Inject(method = "read", at = @At("TAIL"), remap = false)
    private void cnap$read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        cnap$targetHeat = tag.contains(StirlingHeat.NBT_KEY) ? StirlingHeat.clamp(tag.getInt(StirlingHeat.NBT_KEY)) : StirlingHeat.MIN;
    }
}
