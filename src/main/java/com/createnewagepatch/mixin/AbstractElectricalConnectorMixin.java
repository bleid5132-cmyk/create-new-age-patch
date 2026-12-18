package com.createnewagepatch.mixin;

import com.createnewagepatch.cable.IWireHideable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.antarcticgardens.cna.content.electricity.connector.AbstractElectricalConnector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a persisted, client-synced {@code wiresHidden} flag to Create: New Age's
 * {@link AbstractElectricalConnector} so standard New Age wires can be hidden via Shift+RMB.
 */
@Mixin(value = AbstractElectricalConnector.class, remap = false)
public abstract class AbstractElectricalConnectorMixin implements IWireHideable {
    @Unique
    private boolean createnewagepatch$wiresHidden = false;

    @Override
    public boolean createnewagepatch$isWiresHidden() {
        return createnewagepatch$wiresHidden;
    }

    @Override
    public void createnewagepatch$setWiresHidden(boolean hidden) {
        this.createnewagepatch$wiresHidden = hidden;
        AbstractElectricalConnector self = (AbstractElectricalConnector) (Object) this;
        self.setChanged();
        self.notifyUpdate();
    }

    @Inject(method = "write", at = @At("TAIL"))
    private void createnewagepatch$writeWiresHidden(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (createnewagepatch$wiresHidden) {
            tag.putBoolean("CnapWiresHidden", true);
        }
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void createnewagepatch$readWiresHidden(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        createnewagepatch$wiresHidden = tag.getBoolean("CnapWiresHidden");
    }
}
