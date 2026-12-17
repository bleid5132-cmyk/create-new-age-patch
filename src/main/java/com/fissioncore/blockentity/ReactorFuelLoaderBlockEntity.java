package com.fissioncore.blockentity;

import com.fissioncore.block.ReactorFuelLoaderBlock;
import com.fissioncore.multiblock.ReactorFuel;
import com.fissioncore.registry.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;

/**
 * Inventory of a {@code fissioncore:fuel_loader}: 4 slots of Create: New Age fuel. Automation gets an insert-only view
 * ({@link #getAutomationHandler()}); the reactor controller takes fuel item by item with {@link #takeOneFuel()}.
 * The inventory is synced to clients for the Engineer's Goggles.
 */
public class ReactorFuelLoaderBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    public static final int SLOTS = 4;

    private final ItemStackHandler inventory = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return ReactorFuel.isFuel(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            contentsChanged();
        }
    };

    /** Hoppers, Create funnels / chutes / belts, item pipes: fuel in, nothing out. */
    private final IItemHandler automation = new IItemHandler() {
        @Override
        public int getSlots() {
            return inventory.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return inventory.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return inventory.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return inventory.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return inventory.isItemValid(slot, stack);
        }
    };

    public ReactorFuelLoaderBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FUEL_LOADER.get(), pos, state);
    }

    public IItemHandler getAutomationHandler() {
        return automation;
    }

    private void contentsChanged() {
        setChanged();
        if (level == null || level.isClientSide) return;
        BlockState state = getBlockState();
        boolean loaded = totalItems() > 0;
        if (state.hasProperty(ReactorFuelLoaderBlock.LOADED) && state.getValue(ReactorFuelLoaderBlock.LOADED) != loaded) {
            state = state.setValue(ReactorFuelLoaderBlock.LOADED, loaded);
            level.setBlock(worldPosition, state, 3);
        }
        level.sendBlockUpdated(worldPosition, state, state, 2);
        level.updateNeighbourForOutputSignal(worldPosition, state.getBlock());
    }

    /** Inserts as much of {@code stack} as fits; returns the rest. */
    public ItemStack insert(ItemStack stack) {
        ItemStack rest = stack;
        for (int i = 0; i < SLOTS && !rest.isEmpty(); i++) rest = inventory.insertItem(i, rest, false);
        return rest;
    }

    /** Removes the last non-empty stack (manual unloading). */
    public ItemStack extractStack() {
        for (int i = SLOTS - 1; i >= 0; i--) {
            ItemStack s = inventory.getStackInSlot(i);
            if (!s.isEmpty()) return inventory.extractItem(i, s.getCount(), false);
        }
        return ItemStack.EMPTY;
    }

    /** Takes one fuel item for the controller; returns its worth in rod ticks (0 when empty). */
    public int takeOneFuel() {
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = inventory.getStackInSlot(i);
            int value = ReactorFuel.fuelValue(s);
            if (value <= 0) continue;
            inventory.extractItem(i, 1, false);
            return value;
        }
        return 0;
    }

    public int totalItems() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) n += inventory.getStackInSlot(i).getCount();
        return n;
    }

    public long totalFuelTicks() {
        long t = 0;
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = inventory.getStackInSlot(i);
            t += (long) ReactorFuel.fuelValue(s) * s.getCount();
        }
        return t;
    }

    public int comparatorLevel() {
        int items = totalItems();
        if (items <= 0) return 0;
        return 1 + (int) Math.floor(14.0 * items / (SLOTS * 64.0));
    }

    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = inventory.getStackInSlot(i);
            if (s.isEmpty()) continue;
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, s.copy());
            inventory.setStackInSlot(i, ItemStack.EMPTY);
        }
    }

    // ---------------------------------------------------------------- goggles (client, synced inventory)

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        String pad = "    ";
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.fuel_loader").withStyle(ChatFormatting.WHITE)));
        int items = totalItems();
        long ticks = totalFuelTicks();
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.loader_items", items,
                SLOTS * 64)).withStyle(items > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.loader_ticks", ticks,
                ticks / 1200)).withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = inventory.getStackInSlot(i);
            if (s.isEmpty()) continue;
            tooltip.add(Component.literal(pad + " ").append(Component.translatable("fissioncore.goggles.loader_entry",
                    s.getCount(), s.getHoverName())).withStyle(ChatFormatting.GRAY));
        }
        return true;
    }

    // ---------------------------------------------------------------- NBT / sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Inventory")) inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
