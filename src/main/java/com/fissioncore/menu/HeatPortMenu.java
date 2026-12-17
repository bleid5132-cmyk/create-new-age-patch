package com.fissioncore.menu;

import com.fissioncore.blockentity.ReactorHeatPortBlockEntity;
import com.fissioncore.registry.ModBlocks;
import com.fissioncore.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** Reactor heat port GUI (no slots): live port values via {@link ContainerData}, link coordinates from the open buffer. */
public class HeatPortMenu extends AbstractContainerMenu {
    public final BlockPos pos;
    /** Controller coordinates at the moment the GUI was opened (null = not linked). */
    public final BlockPos controller;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Client constructor. */
    public HeatPortMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), buf.readBoolean() ? buf.readBlockPos() : null,
                new SimpleContainerData(ReactorHeatPortBlockEntity.DATA_COUNT));
    }

    /** Server constructor. */
    public HeatPortMenu(int id, Inventory inventory, ReactorHeatPortBlockEntity be) {
        this(id, inventory, be.getBlockPos(), be.getControllerPos(), be.getData());
    }

    private HeatPortMenu(int id, Inventory inventory, BlockPos pos, BlockPos controller, ContainerData data) {
        super(ModMenus.HEAT_PORT.get(), id);
        this.pos = pos;
        this.controller = controller;
        this.data = data;
        this.access = ContainerLevelAccess.create(inventory.player.level(), pos);
        addDataSlots(data);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.REACTOR_HEAT_PORT.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    public int temperature() { return data.get(0); }
    public int flow() { return data.get(1); }
    public int mask() { return data.get(2); }
    public boolean linked() { return data.get(3) != 0; }
    public boolean valveOpen() { return data.get(4) != 0; }
}
