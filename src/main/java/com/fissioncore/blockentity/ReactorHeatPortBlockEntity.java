package com.fissioncore.blockentity;

import com.fissioncore.menu.HeatPortMenu;
import com.fissioncore.multiblock.IHeatNode;
import com.fissioncore.multiblock.IStatusProvider;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.multiblock.ThermalNetwork;
import com.fissioncore.registry.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Thermal proxy of the formed reactor with its own GUI ({@link HeatPortMenu}): while linked to a formed controller and
 * its valve is OPEN, its temperature and capacity ARE the controller core's, so heat pipes touching the port exchange
 * heat with the reactor through the normal {@link ThermalNetwork} diffusion. Closing the valve shuts this port only.
 */
public class ReactorHeatPortBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider, MenuProvider, IHaveGoggleInformation {
    public static final int DATA_COUNT = 5;

    private BlockPos controllerPos;
    private boolean valveOpen = true;
    private double flowAccumulator;
    private double lastFlow;          // HU/s leaving through THIS port
    private int clientMask;           // client mirror of the connected sides
    private boolean clientLinked;
    private double clientTemperature;
    private int syncHash;
    private boolean flowing;          // server: primary water circulates through this port right now
    private boolean clientFlowing;
    private int clientCoolant;
    private int lastLoopPipes;

    /** Water for the primary loop through this port: Create pipes / pumps / buckets fill the reactor's coolant tank. */
    private final net.neoforged.neoforge.fluids.capability.IFluidHandler coolantInput = new net.neoforged.neoforge.fluids.capability.IFluidHandler() {
        @Override public int getTanks() { return 1; }
        @Override public net.neoforged.neoforge.fluids.FluidStack getFluidInTank(int tank) {
            ReactorBlockEntity r = getController();
            return r != null ? r.getCoolantInput().getFluidInTank(0) : net.neoforged.neoforge.fluids.FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) { return ReactorPhysics.COOLANT_CAPACITY; }
        @Override public boolean isFluidValid(int tank, net.neoforged.neoforge.fluids.FluidStack stack) { return stack.is(net.minecraft.tags.FluidTags.WATER); }
        @Override public int fill(net.neoforged.neoforge.fluids.FluidStack resource, FluidAction action) {
            ReactorBlockEntity r = getController();
            return r != null ? r.getCoolantInput().fill(resource, action) : 0;
        }
        @Override public net.neoforged.neoforge.fluids.FluidStack drain(net.neoforged.neoforge.fluids.FluidStack resource, FluidAction action) { return net.neoforged.neoforge.fluids.FluidStack.EMPTY; }
        @Override public net.neoforged.neoforge.fluids.FluidStack drain(int maxDrain, FluidAction action) { return net.neoforged.neoforge.fluids.FluidStack.EMPTY; }
    };

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> (int) Math.max(-32000, Math.min(32000, Math.round(getTemperature())));
                case 1 -> (int) Math.max(-32000, Math.min(32000, Math.round(lastFlow)));
                case 2 -> connectedMask();
                case 3 -> getController() != null ? 1 : 0;
                case 4 -> valveOpen ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public ReactorHeatPortBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REACTOR_HEAT_PORT.get(), pos, state);
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        ReactorBlockEntity reactor = getController();
        boolean flow = reactor != null && valveOpen && reactor.isCirculating();
        if (flow) {
            // hot primary water / steam leaves the core through this port and is stamped along the pipe loop
            ThermalNetwork.diffuse(level, worldPosition, this);
            com.fissioncore.multiblock.CoolantLoop.Scan scan = com.fissioncore.multiblock.CoolantLoop.sweep(level, worldPosition,
                    level.getGameTime() + ReactorPhysics.LOOP_HOLD_TICKS);
            reactor.reportLoop(scan);
            lastLoopPipes = scan.pipes();
            flowing = true;
        } else if (flowing) {
            haltFlow();
        }
        lastFlow = flowAccumulator;
        flowAccumulator = 0.0;
        int hash = java.util.Objects.hash((int) getTemperature(), (int) lastFlow, connectedMask(), getController() != null, valveOpen,
                flowing, reactor != null ? reactor.getCoolantMb() / 100 : -1);
        if (hash != syncHash) {
            syncHash = hash;
            BlockState s = getBlockState();
            level.sendBlockUpdated(worldPosition, s, s, 2);
        }
    }

    /** Reactor stopped / SCRAM / dry / valve closed: no circulation; clears flow and steam of the whole pipe loop at once. */
    public void haltFlow() {
        if (level == null || level.isClientSide) return;
        com.fissioncore.multiblock.CoolantLoop.sweep(level, worldPosition, 0L);
        flowing = false;
        lastLoopPipes = 0;
        BlockState s = getBlockState();
        level.sendBlockUpdated(worldPosition, s, s, 2);
    }

    public boolean isFlowing() {
        return level != null && level.isClientSide ? clientFlowing : flowing;
    }

    public net.neoforged.neoforge.fluids.capability.IFluidHandler getCoolantInput() {
        return coolantInput;
    }

    /** Called by the controller every time it validates a formed structure that contains this port. */
    public void link(BlockPos controller) {
        if (!controller.equals(controllerPos)) {
            controllerPos = controller.immutable();
            setChanged();
        }
    }

    /** The linked controller, only if it is loaded, formed and still lists this port in its structure. */
    public ReactorBlockEntity getController() {
        if (level == null || controllerPos == null || !level.isLoaded(controllerPos)) return null;
        if (level.getBlockEntity(controllerPos) instanceof ReactorBlockEntity reactor
                && reactor.isFormed() && reactor.hasHeatPort(worldPosition)) {
            return reactor;
        }
        return null;
    }

    public BlockPos getControllerPos() {
        return controllerPos;
    }

    public boolean isValveOpen() {
        return valveOpen;
    }

    public void toggleValve(Player player) {
        valveOpen = !valveOpen;
        setChanged();
        if (!valveOpen) haltFlow();
        if (level != null) {
            level.playSound(null, worldPosition, valveOpen ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE,
                    SoundSource.BLOCKS, 0.8F, 0.8F);
            BlockState s = getBlockState();
            level.sendBlockUpdated(worldPosition, s, s, 3);
            level.updateNeighborsAt(worldPosition, s.getBlock());
        }
        player.displayClientMessage(Component.translatable(valveOpen ? "fissioncore.message.valve_open"
                : "fissioncore.message.valve_closed").withStyle(valveOpen ? ChatFormatting.GREEN : ChatFormatting.GOLD), true);
    }

    /** Bit per {@link Direction#get3DDataValue()}: neighbouring heat pipes / heat devices (not the reactor itself). */
    public int connectedMask() {
        if (level == null) return 0;
        if (level.isClientSide) return clientMask;
        int mask = 0;
        for (Direction d : Direction.values()) {
            BlockPos p = worldPosition.relative(d);
            if (!level.isLoaded(p)) continue;
            BlockEntity be = level.getBlockEntity(p);
            if (be instanceof IHeatNode node && !(be instanceof ReactorHeatPortBlockEntity) && !(be instanceof ReactorBlockEntity)
                    && node.canConnectHeat(d.getOpposite())) {
                mask |= 1 << d.get3DDataValue();
            }
        }
        return mask;
    }

    public ContainerData getData() {
        return data;
    }

    public double getLastFlow() {
        return lastFlow;
    }

    @Override
    public double getTemperature() {
        if (level != null && level.isClientSide) return clientTemperature;
        ReactorBlockEntity r = getController();
        return r != null ? r.getTemperature() : ReactorPhysics.AMBIENT_TEMPERATURE;
    }

    @Override
    public void setTemperature(double temperature) {
        ReactorBlockEntity r = getController();
        if (r != null) r.setTemperature(temperature);
    }

    @Override
    public double getThermalCapacity() {
        ReactorBlockEntity r = getController();
        return r != null ? r.getThermalCapacity() : 1.0;
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return valveOpen && getController() != null;
    }

    /** Heat only leaves the core with circulating primary water (running reactor, water, open valve). */
    @Override
    public boolean acceptsHeatFlow() {
        ReactorBlockEntity r = getController();
        return r != null && valveOpen && r.isCirculating();
    }

    @Override
    public void onHeatTransferred(double heat) {
        if (heat < 0) flowAccumulator -= heat;
        ReactorBlockEntity r = getController();
        if (r != null) r.onPortHeatTransferred(heat);
    }

    @Override
    public Component getStatusLine() {
        ReactorBlockEntity r = getController();
        if (r == null) return Component.translatable("fissioncore.status.heat_port_unlinked").withStyle(ChatFormatting.RED);
        return Component.translatable("fissioncore.status.heat_port", ReactorPhysics.fmtT(r.getTemperature()),
                ReactorPhysics.fmt(lastFlow), controllerPos.getX(), controllerPos.getY(), controllerPos.getZ())
                .withStyle(ChatFormatting.GOLD);
    }

    // ---------------------------------------------------------------- GUI

    @Override
    public Component getDisplayName() {
        return Component.translatable("fissioncore.gui.heat_port.title");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new HeatPortMenu(id, inventory, this);
    }

    // ---------------------------------------------------------------- goggles (client, synced)

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        String pad = "    ";
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.heat_port").withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.temperature",
                ReactorPhysics.fmtT(getTemperature()))).withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.throughput",
                ReactorPhysics.fmt(lastFlow))).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal(pad).append(Component.translatable(valveOpen ? "fissioncore.goggles.valve_open"
                : "fissioncore.goggles.valve_closed")).withStyle(valveOpen ? ChatFormatting.GREEN : ChatFormatting.RED));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.coolant", clientCoolant,
                ReactorPhysics.COOLANT_CAPACITY, clientCoolant * 100 / ReactorPhysics.COOLANT_CAPACITY))
                .withStyle(clientCoolant <= 0 ? ChatFormatting.RED : ChatFormatting.BLUE));
        tooltip.add(Component.literal(pad).append(Component.translatable(clientFlowing ? "fissioncore.goggles.circulation_on"
                : "fissioncore.goggles.circulation_off")).withStyle(clientFlowing ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        tooltip.add(Component.literal(pad).append(Component.translatable(clientLinked ? "fissioncore.goggles.port_linked"
                : "fissioncore.goggles.port_unlinked")).withStyle(clientLinked ? ChatFormatting.GRAY : ChatFormatting.RED));
        return true;
    }

    // ---------------------------------------------------------------- NBT / sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (controllerPos != null) tag.put("Controller", NbtUtils.writeBlockPos(controllerPos));
        tag.putBoolean("ValveOpen", valveOpen);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        controllerPos = NbtUtils.readBlockPos(tag, "Controller").orElse(null);
        valveOpen = !tag.contains("ValveOpen") || tag.getBoolean("ValveOpen");
        if (tag.contains("Temp")) clientTemperature = tag.getDouble("Temp");
        if (tag.contains("Flow")) lastFlow = tag.getDouble("Flow");
        if (tag.contains("Mask")) clientMask = tag.getInt("Mask");
        if (tag.contains("Linked")) clientLinked = tag.getBoolean("Linked");
        clientFlowing = tag.getBoolean("Flowing");
        clientCoolant = tag.getInt("CoolantMb");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (controllerPos != null) tag.put("Controller", NbtUtils.writeBlockPos(controllerPos));
        tag.putBoolean("ValveOpen", valveOpen);
        tag.putDouble("Temp", getTemperature());
        tag.putDouble("Flow", lastFlow);
        tag.putInt("Mask", connectedMask());
        tag.putBoolean("Flowing", flowing);
        ReactorBlockEntity linked = getController();
        tag.putInt("CoolantMb", linked != null ? linked.getCoolantMb() : 0);
        tag.putBoolean("Linked", getController() != null);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
