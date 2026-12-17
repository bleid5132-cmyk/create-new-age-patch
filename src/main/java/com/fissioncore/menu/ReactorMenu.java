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

/** Reactor controller container: player inventory only (fuel goes into the fuel loader, v0.3.3), live reactor values via {@link ContainerData}. */
public class ReactorMenu extends AbstractContainerMenu {
    public static final int INV_Y = 158, HOTBAR_Y = 216;

    public final BlockPos pos;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Client constructor (opened through {@code IMenuTypeExtension}). */
    public ReactorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), new SimpleContainerData(ReactorBlockEntity.DATA_COUNT * 2));
    }

    /** Server constructor. */
    public ReactorMenu(int id, Inventory inventory, ReactorBlockEntity be) {
        this(id, inventory, be.getBlockPos(), be.getData());
    }

    private ReactorMenu(int id, Inventory inventory, BlockPos pos, ContainerData data) {
        super(ModMenus.REACTOR.get(), id);
        this.pos = pos;
        this.data = data;
        this.access = ContainerLevelAccess.create(inventory.player.level(), pos);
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
        if (index < 27) {
            if (!moveItemStackTo(stack, 27, 36, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, 27, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    /** Logical value i = two 16-bit ContainerData halves (full 32-bit int, never truncated). */
    private int v(int i) {
        return (data.get(2 * i + 1) << 16) | (data.get(2 * i) & 0xFFFF);
    }

    /** Core = mean heat of the live rods, ˚T. */
    public int coreTemp() { return v(0); }
    /** Primary coolant water, mB. */
    public int coolant() { return v(29); }
    /** Steam pressure, atm (0..5000). */
    public int pressure() { return v(32); }
    public boolean circulating() { return v(30) != 0; }
    /** Primary water vented as steam (net of condensation), mB/s. */
    public int coolantLoss() { return v(31); }
    /** Heat exchanger (thermal network side), ˚T. */
    public int exchangerTemp() { return v(28); }
    public int rodTemp() { return v(1); }
    public int heat() { return v(2); }
    public boolean running() { return v(3) != 0; }
    public boolean scram() { return v(4) != 0; }
    public boolean autoScram() { return v(5) != 0; }
    public int controlRods() { return v(6); }
    public boolean formed() { return v(7) != 0; }
    public int activeRods() { return v(8); }
    public int rods() { return v(9); }
    public int fuelMinutes() { return v(10); }
    public int height() { return v(11); }
    public int heatOut() { return v(12); }
    public int meltdownTimer() { return v(13); }
    public int effectiveInsertion() { return v(14); }
    public int portOut() { return v(15); }
    public int acceptorItems() { return v(16); }
    public int acceptorMinutes() { return v(17); }
    public int peakTemp() { return v(18); }
    public int warnThreshold() { return v(19); }
    public int rodEntries() { return Math.max(0, Math.min(ReactorBlockEntity.MAX_LISTED, v(20))); }
    public int mode() { return v(21); }
    public boolean redstone() { return v(22) != 0; }
    public int rodTempAt(int i) { return v(ReactorBlockEntity.ROD_TEMP_BASE + i); }
    public int rodLevelAt(int i) { return v(ReactorBlockEntity.ROD_Y_BASE + i); }
    /** {@link ReactorBlockEntity#TIER_ROD} / {@link ReactorBlockEntity#TIER_CORIUM} / empty. */
    public int tierStateAt(int i) { return v(ReactorBlockEntity.ROD_STATE_BASE + i); }
    public int coriumCount() { return v(23); }
    public int autoScramT() { return v(24); }
    public int criticalT() { return v(25); }
    public int explosionT() { return Math.max(1, v(26)); }
    public int ventCapT() { return v(27); }
}
