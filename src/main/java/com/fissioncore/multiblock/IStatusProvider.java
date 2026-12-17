package com.fissioncore.multiblock;

import net.minecraft.network.chat.Component;

/** Block entities that can print a one-line live status for the Thermal Wrench. */
public interface IStatusProvider {
    Component getStatusLine();
}
