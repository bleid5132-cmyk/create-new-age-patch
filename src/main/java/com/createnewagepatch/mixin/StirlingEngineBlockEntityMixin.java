package com.createnewagepatch.mixin;

import com.createnewagepatch.IStirlingHeatControl;
import com.createnewagepatch.StirlingHeat;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import java.util.List;
import java.util.Locale;
import net.createmod.catnip.animation.LerpedFloat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.heat.HeatBlockEntity;
import org.antarcticgardens.cna.content.heat.stirling.StirlingEngineBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds a per-engine target heat (100..6000 T, default 100 T) to the Create: New Age Stirling Engine.
 *
 * Vanilla CNA tick (once per second, after averaging heat with neighbours):
 *   heat > 100 -> consume 100 T, speed 32 RPM (full tier)
 *   heat > 50  -> consume 50 T,  speed 16 RPM (low tier)
 *   otherwise  -> speed 0
 *
 * v1.0.x: the thresholds become T and T/2, speed scales 32..256 RPM and the stress capacity is 25 x T.
 *
 * v1.2.1: smooth ramp instead of tier cliffs. Once per second the engine computes the heat it can use,
 * desired = clamp(heat / T, 0, 1), and moves a smoothed factor towards it by at most 0.125 per second.
 * It consumes T x factor heat (never more than available) and produces RPM = fullRpm(T) x factor and
 * SU = 25 x T x factor, so a heat deficit lowers RPM and SU linearly and gradually instead of dropping
 * from e.g. 75000 SU straight to ~150 SU. At heat >= T the factor is 1 and the output is exactly as before.
 */
@Mixin(value = StirlingEngineBlockEntity.class, remap = false)
public abstract class StirlingEngineBlockEntityMixin extends GeneratingKineticBlockEntity implements IStirlingHeatControl {

    @Shadow
    public float speed;

    @Shadow
    LerpedFloat visualSpeed;

    @Shadow
    float angle;

    @Shadow
    public abstract float getHeat();

    @Shadow
    public abstract void setHeat(float amount);

    @Unique
    private int cnap$targetHeat = StirlingHeat.MIN;

    /** Smoothed output factor, 0..1. */
    @Unique
    private float cnap$effectiveFactor = 0.0F;

    /** Factor that was last applied to the kinetic network (capacity depends on it). */
    @Unique
    private float cnap$appliedFactor = -1.0F;

    @Unique
    private boolean cnap$factorInit = false;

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
        int oldTarget = cnap$targetHeat;
        cnap$targetHeat = clamped;
        setChanged();
        if (level != null && !level.isClientSide) {
            // Keep the current output factor, rescaled to the new setting's full RPM (keep the sign).
            StirlingEngineBlockEntity self = (StirlingEngineBlockEntity) (Object) this;
            float current = self.speed;
            if (current != 0.0F) {
                float factor = Math.min(1.0F, Math.abs(current) / StirlingHeat.fullRpm(oldTarget));
                if (cnap$effectiveFactor > 0.0F) factor = cnap$effectiveFactor;
                self.speed = Math.signum(current) * StirlingHeat.smoothRpm(clamped, factor);
            }
            cnap$appliedFactor = -1.0F;
            // Propagates the new speed through the kinetic network and refreshes the stress capacity.
            updateGeneratedRotation();
            sendData();
        }
    }

    // ---- smooth tick (replaces the vanilla tier logic, keeps super.tick, heat averaging, sync and client animation) ----

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false)
    private void cnap$smoothTick(CallbackInfo ci) {
        ci.cancel();
        super.tick();
        if (level == null) return;
        StirlingEngineBlockEntity self = (StirlingEngineBlockEntity) (Object) this;
        if (!cnap$factorInit) {
            // Engines from older versions / freshly loaded: start from the speed they were saved with.
            cnap$factorInit = true;
            if (cnap$effectiveFactor <= 0.0F && speed != 0.0F) {
                cnap$effectiveFactor = Math.min(1.0F, Math.abs(speed) / StirlingHeat.fullRpm(cnap$targetHeat));
            }
        }
        if (level.getGameTime() % 20L == 0L) {
            HeatBlockEntity.transferAround(self);
            float heat = Math.max(0.0F, getHeat());
            float desired = Math.min(1.0F, heat / cnap$targetHeat);
            float step = StirlingHeat.FACTOR_STEP_PER_SECOND;
            float next = cnap$effectiveFactor;
            if (desired > next) next = Math.min(desired, next + step);
            else if (desired < next) next = Math.max(desired, next - step);
            if (next < 0.005F && desired <= 0.0F) next = 0.0F;
            if (next > 0.995F && desired >= 1.0F) next = 1.0F;
            cnap$effectiveFactor = next;

            if (next > 0.0F) {
                float consume = Math.min(heat, cnap$targetHeat * next);
                if (consume > 0.0F) setHeat(heat - consume);
                float sign = speed < 0.0F ? -1.0F : 1.0F;
                float rpm = sign * StirlingHeat.smoothRpm(cnap$targetHeat, next);
                if (speed != rpm || Math.abs(cnap$appliedFactor - next) >= 0.01F) {
                    speed = rpm;
                    cnap$appliedFactor = next;
                    updateGeneratedRotation();
                }
                HeatBlockEntity.handleOverheat(self);
            } else if (speed != 0.0F || cnap$appliedFactor != 0.0F) {
                speed = 0.0F;
                cnap$appliedFactor = 0.0F;
                updateGeneratedRotation();
            }
        }

        if (!level.isClientSide) {
            HeatBlockEntity.trySync(self);
        } else {
            float targetSpeed = getSpeed();
            visualSpeed.updateChaseTarget(targetSpeed);
            visualSpeed.tickChaser();
            angle = angle + visualSpeed.getValue() * 3.0F / 10.0F;
            angle %= 360.0F;
        }
    }

    // ---- output scaling ----

    @Inject(method = "calculateAddedStressCapacity", at = @At("RETURN"), cancellable = true, remap = false)
    private void cnap$scaleStressCapacity(CallbackInfoReturnable<Float> cir) {
        // Base capacity per RPM; Create multiplies it by the generated speed.
        // factor x fullStress / rpm  =>  capacity x |speed| == 25 x T x factor.
        float factor = cnap$effectiveFactor;
        float rpm = Math.abs(speed);
        float scaled;
        if (speed == 0.0F || factor <= 0.0F || rpm < 0.01F) {
            scaled = StirlingHeat.stressPerRpm(cnap$targetHeat);
        } else {
            scaled = Math.min(1.0F, factor) * StirlingHeat.fullStress(cnap$targetHeat) / rpm;
        }
        this.lastCapacityProvided = scaled;
        cir.setReturnValue(scaled);
    }

    // ---- goggle tiers ----

    @Inject(method = "getHeatTiers", at = @At("HEAD"), cancellable = true, remap = false)
    private void cnap$scaledTiers(CallbackInfoReturnable<float[]> cir) {
        cir.setReturnValue(new float[]{(float) cnap$targetHeat});
    }

    @Inject(method = "getTierHeat", at = @At("HEAD"), cancellable = true, remap = false)
    private void cnap$scaledTierHeat(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(speed == 0.0F ? 0.0F : cnap$targetHeat * Math.max(0.0F, Math.min(1.0F, cnap$effectiveFactor)));
    }

    @Inject(method = "addToGoggleTooltip", at = @At("RETURN"), remap = false)
    private void cnap$goggleLine(List<Component> tooltip, boolean sneaking, CallbackInfoReturnable<Boolean> cir) {
        tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.target_heat",
                cnap$targetHeat, String.format(Locale.ROOT, "%.1f", StirlingHeat.multiplier(cnap$targetHeat)),
                StirlingHeat.fullRpm(cnap$targetHeat), Math.round(StirlingHeat.fullStress(cnap$targetHeat))))
                .withStyle(ChatFormatting.GOLD));
        float f = Math.max(0.0F, Math.min(1.0F, cnap$effectiveFactor));
        if (f < 0.999F && speed != 0.0F) {
            tooltip.add(Component.literal("    ").append(Component.translatable("createnewagepatch.goggles.smooth_output",
                    Math.round(f * 100.0F), Math.round(Math.abs(speed)),
                    Math.round(StirlingHeat.fullStress(cnap$targetHeat) * f)))
                    .withStyle(f > 0.0F ? ChatFormatting.YELLOW : ChatFormatting.RED));
        }
    }

    // ---- persistence + sync ----

    @Inject(method = "write", at = @At("TAIL"), remap = false)
    private void cnap$write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        tag.putInt(StirlingHeat.NBT_KEY, cnap$targetHeat);
        tag.putFloat(StirlingHeat.FACTOR_NBT_KEY, cnap$effectiveFactor);
    }

    @Inject(method = "read", at = @At("TAIL"), remap = false)
    private void cnap$read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        cnap$targetHeat = tag.contains(StirlingHeat.NBT_KEY) ? StirlingHeat.clamp(tag.getInt(StirlingHeat.NBT_KEY)) : StirlingHeat.MIN;
        if (tag.contains(StirlingHeat.FACTOR_NBT_KEY)) {
            cnap$effectiveFactor = Math.max(0.0F, Math.min(1.0F, tag.getFloat(StirlingHeat.FACTOR_NBT_KEY)));
            cnap$factorInit = true;
        }
    }
}
