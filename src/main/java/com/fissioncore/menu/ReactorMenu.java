package com.fissioncore.menu;

import com.fissioncore.blockentity.ReactorBlockEntity;
import com.fissioncore.multiblock.ReactorFuel;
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
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Reactor controller container: 1 CNA fuel slot + player inventory, live reactor values via {@link ContainerData}. */
public class ReactorMenu extends AbstractContainerMenu {
    public static final int FUEL_X = 153, FUEL_Y = 21;
    public static final int INV_Y = 158, HOTBAR_Y = 216;

    public final BlockPos pos;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Client constructor (opened through {@code IMenuTypeExtension}). */
    public ReactorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return ReactorFuel.isFuel(stack);
            }
        }, new SimpleContainerData(ReactorBlockEntity.DATA_COUNT));
    }

    /** Server constructor. */
    public ReactorMenu(int id, Inventory inventory, ReactorBlockEntity be) {
        this(id, inventory, be.getBlockPos(), be.getFuelSlot(), be.getData());
    }

    private ReactorMenu(int id, Inventory inventory, BlockPos pos, IItemHandler fuel, ContainerData data) {
        super(ModMenus.REACTOR.get(), id);
        this.pos = pos;
        this.data = data;
        this.access = ContainerLevelAccess.create(inventory.player.level(), pos);
        addSlot(new SlotItemHandler(fuel, 0, FUEL_X, FUEL_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8 + col * 18, HOTBAR_Y));
        addDataSlots(data);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.REACTOR.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, 37, true)) return ItemStack.EMPTY;
        } else if (ReactorFuel.isFuel(stack)) {
            if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        } else if (index < 28) {
            if (!moveItemStackTo(stack, 28, 37, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 1, 28, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    public int coreTemp() { return data.get(0); }
    public int rodTemp() { return data.get(1); }
    public int heat() { return data.get(2); }
    public boolean running() { return data.get(3) != 0; }
    public boolean scram() { return data.get(4) != 0; }
    public boolean autoScram() { return data.get(5) != 0; }
    public int controlRods() { return data.get(6); }
    public boolean formed() { return data.get(7) != 0; }
    public int activeRods() { return data.get(8); }
    public int rods() { return data.get(9); }
    public int fuelMinutes() { return data.get(10); }
    public int height() { return data.get(11); }
    public int heatOut() { return data.get(12); }
    public int meltdownTimer() { return data.get(13); }
    public int effectiveInsertion() { return data.get(14); }
    public int portOut() { return data.get(15); }
    public int acceptorItems() { return data.get(16); }
    public int acceptorMinutes() { return data.get(17); }
    public int peakTemp() { return data.get(18); }
    public int warnThreshold() { return data.get(19); }
    public int rodEntries() { return Math.max(0, Math.min(ReactorBlockEntity.MAX_RODS, data.get(20))); }
    public int mode() { return data.get(21); }
    public boolean redstone() { return data.get(22) != 0; }
    public int rodTempAt(int i) { return data.get(ReactorBlockEntity.ROD_TEMP_BASE + i); }
    public int rodLevelAt(int i) { return data.get(ReactorBlockEntity.ROD_Y_BASE + i); }
    /** {@link ReactorBlockEntity#TIER_ROD} / {@link ReactorBlockEntity#TIER_CORIUM} / empty. */
    public int tierStateAt(int i) { return data.get(ReactorBlockEntity.ROD_STATE_BASE + i); }
    public int coriumCount() { return data.get(23); }
    public int autoScramT() { return data.get(24); }
    public int criticalT() { return data.get(25); }
    public int explosionT() { return Math.max(1, data.get(26)); }
    public int ventCapT() { return data.get(27); }
}
