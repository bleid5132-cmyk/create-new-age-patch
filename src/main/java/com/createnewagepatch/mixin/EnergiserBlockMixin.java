package com.createnewagepatch.mixin;

import org.antarcticgardens.cna.content.energising.EnergiserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * v1.2.8: 8x throughput for the Create: New Age Reinforced Energiser ("Укреплённый электризатор", tier 3).
 *
 * Vanilla CNA 1.2.0 (from bytecode):
 *   EnergiserBlock.getStrength(tier) = (int) (4^tier * energiserSpeedMultiplier)  -> 4 / 16 / 64
 *   EnergiserBehaviour.eSpeed()      = getStrength(be.tier) * (long) abs(speed * 0.1)
 * eSpeed() is the only per-tick rate: tick() extracts min(eSpeed, needed - charged) from the buffer into the
 * recipe progress, and itemHeld() moves up to eSpeed() FE from the buffer into a held energy item (capacitor mode).
 * The goggle tooltip shows be.lastCharged, i.e. the amount actually moved that tick.
 *
 * getStrength(int) is called only from eSpeed() and from the item hover tooltip, so multiplying the tier-3
 * result by 8 boosts consumption and charging/recipe progress together by 8x, keeps the goggles accurate
 * (they report the real moved amount) and makes the Reinforced Energiser item tooltip show 512 instead of 64.
 * Tiers 1 and 2 are untouched. The energiser buffer (SimpleEnergyStorage) has maxInsert = Long.MAX_VALUE,
 * so there is no input cap below the boosted rate.
 */
@Mixin(value = EnergiserBlock.class, remap = false)
public abstract class EnergiserBlockMixin {

    private static final int CNAP_REINFORCED_TIER = 3;
    private static final int CNAP_REINFORCED_BOOST = 8;

    @Inject(method = "getStrength(I)I", at = @At("RETURN"), cancellable = true)
    private static void cnap$boostReinforcedEnergiser(int tier, CallbackInfoReturnable<Integer> cir) {
        if (tier == CNAP_REINFORCED_TIER) {
            cir.setReturnValue(cir.getReturnValue() * CNAP_REINFORCED_BOOST);
        }
    }
}
