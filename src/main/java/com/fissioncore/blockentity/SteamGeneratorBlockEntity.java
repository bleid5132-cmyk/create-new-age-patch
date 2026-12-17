package com.fissioncore.blockentity;

import com.fissioncore.block.SteamGeneratorBlock;
import com.fissioncore.multiblock.IHeatNode;
import com.fissioncore.multiblock.IStatusProvider;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.multiblock.SteamGeneratorMultiblock;
import com.fissioncore.multiblock.ThermalNetwork;
import com.fissioncore.registry.ModBlockEntities;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Controller of the 3x3xH multiblock steam generator (two-loop PWR heat exchanger).
 * <ul>
 *   <li>Primary side: heat pipes flanged onto the controller or any casing bring the reactor's hot primary water /
 *       steam; the vessel is one heat node (capacity grows with H) and condenses the primary steam back to water.</li>
 *   <li>Secondary side: its own water tank (8000 mB per tube level), filled by Create pipes / pumps / buckets, and by
 *       adjacent water source blocks and water radiators (condensate return).</li>
 *   <li>Boils secondary water into steam ONLY while formed AND a running reactor circulates >= 100 ˚T primary water
 *       through it. Reactor off / SCRAM / valve closed: zero steam, turbines stop.</li>
 *   <li>Turbines next to the controller or any casing draw the steam.</li>
 * </ul>
 */
public class SteamGeneratorBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider, IHaveGoggleInformation {
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE;
    private double steam;
    private double waterDebt;
    private double lastSteamProduced;
    private long primaryUntil;
    private SteamGeneratorMultiblock.Result structure;
    private final Set<BlockPos> casingSet = new HashSet<>();
    private int makeupSources, makeupRadiators;
    private int syncHash;
    // client mirror
    private boolean clientFormed, clientFlow;
    private int clientHeight, clientPipes, clientWater, clientTank, clientCapacity;
    private Component clientMessage = Component.empty();

    private final FluidTank tank = new FluidTank(ReactorPhysics.WATER_TANK_CAPACITY, fs -> fs.is(FluidTags.WATER)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };

    public SteamGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.STEAM_GENERATOR.get(), pos, state);
    }

    public IFluidHandler getFluidHandler() {
        return tank;
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        revalidate();
        ThermalNetwork.diffuse(level, worldPosition, this);
        if (isFormed()) makeupWater();
        boil();
        setChanged();
        int hash = java.util.Objects.hash(isFormed(), hasPrimaryFlow(), (int) temperature, tank.getFluidAmount() / 50,
                (int) steam / 50, (int) lastSteamProduced, structure == null ? 0 : structure.message().getString().hashCode());
        if (hash != syncHash) {
            syncHash = hash;
            BlockState s = getBlockState();
            level.sendBlockUpdated(worldPosition, s, s, 2);
        }
    }

    /** Re-scans the 3x3xH vessel and links its casings. */
    public SteamGeneratorMultiblock.Result revalidate() {
        if (level == null || level.isClientSide) return structure;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof SteamGeneratorBlock)) return structure;
        structure = SteamGeneratorMultiblock.validate(level, worldPosition, state.getValue(SteamGeneratorBlock.FACING));
        casingSet.clear();
        if (structure.valid) {
            casingSet.addAll(structure.casings);
            for (BlockPos p : structure.casings) {
                if (level.getBlockEntity(p) instanceof SteamGeneratorCasingBlockEntity casing) casing.link(worldPosition);
            }
            tank.setCapacity(Math.max(ReactorPhysics.WATER_TANK_CAPACITY, ReactorPhysics.SG_WATER_PER_LEVEL * structure.levels()));
        } else {
            tank.setCapacity(ReactorPhysics.WATER_TANK_CAPACITY);
        }
        return structure;
    }

    public boolean isFormed() {
        if (level != null && level.isClientSide) return clientFormed;
        return structure != null && structure.valid;
    }

    public boolean ownsCasing(BlockPos pos) {
        if (level != null && level.isClientSide) return clientFormed;
        return isFormed() && casingSet.contains(pos);
    }

    private int levels() {
        return isFormed() ? Math.max(1, structure.levels()) : 1;
    }

    /** Heat exchange bonus of the central column: +25 % per heat pipe tube, +10 % per water block. */
    public double efficiency() {
        if (!isFormed()) return 0.0;
        return 1.0 + ReactorPhysics.SG_PIPE_BONUS * structure.pipes + ReactorPhysics.SG_WATER_BONUS * structure.water;
    }

    /** Stamped by {@link com.fissioncore.multiblock.CoolantLoop}: a running reactor pushes primary water through us. */
    public void setPrimaryFlow(long until) {
        primaryUntil = until;
    }

    public boolean hasPrimaryFlow() {
        if (level != null && level.isClientSide) return clientFlow;
        return level != null && level.getGameTime() < primaryUntil;
    }

    /** Secondary make-up water: adjacent water source blocks (+25 mB/s) and water radiators (condensate, +50 mB/s). */
    private void makeupWater() {
        Set<BlockPos> shell = new HashSet<>(casingSet);
        shell.add(worldPosition);
        int sources = 0, radiators = 0;
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos p : shell) {
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (shell.contains(n) || !seen.add(n) || !level.isLoaded(n)) continue;
                if (structure.min != null && n.getX() > structure.min.getX() && n.getX() < structure.max.getX()
                        && n.getZ() > structure.min.getZ() && n.getZ() < structure.max.getZ()
                        && n.getY() > structure.min.getY() && n.getY() < structure.max.getY()) continue; // the inner column
                BlockState s = level.getBlockState(n);
                if (s.getFluidState().is(FluidTags.WATER) && s.getFluidState().isSource()) sources++;
                else if (level.getBlockEntity(n) instanceof WaterRadiatorBlockEntity) radiators++;
            }
        }
        makeupSources = sources;
        makeupRadiators = radiators;
        int add = sources * ReactorPhysics.SG_SOURCE_MAKEUP + (lastSteamProduced > 0 ? radiators * ReactorPhysics.SG_RADIATOR_CONDENSATE : 0);
        if (add > 0) tank.fill(new FluidStack(Fluids.WATER, add), IFluidHandler.FluidAction.EXECUTE);
    }

    private void boil() {
        lastSteamProduced = 0;
        // two-loop rule: steam only from a formed vessel with hot primary water circulating from a RUNNING reactor
        if (!isFormed() || !hasPrimaryFlow() || temperature < ReactorPhysics.BOILING_POINT) return;
        int lv = levels();
        double available = (temperature - ReactorPhysics.BOILING_POINT) * getThermalCapacity();
        double byWater = (tank.getFluidAmount() - waterDebt) / ReactorPhysics.WATER_PER_STEAM / ReactorPhysics.STEAM_PER_HEAT;
        double bySpace = (ReactorPhysics.STEAM_BUFFER_CAPACITY * lv - steam) / ReactorPhysics.STEAM_PER_HEAT;
        double maxHeat = ReactorPhysics.STEAM_GENERATOR_MAX_HEAT * lv * efficiency();
        double heat = Math.min(Math.min(available, maxHeat), Math.min(byWater, bySpace));
        if (heat <= 0) return;
        setTemperature(temperature - heat / getThermalCapacity());
        double produced = heat * ReactorPhysics.STEAM_PER_HEAT;
        steam += produced;
        lastSteamProduced = produced;
        waterDebt += produced * ReactorPhysics.WATER_PER_STEAM;
        int drain = (int) waterDebt;
        if (drain > 0) {
            tank.drain(drain, IFluidHandler.FluidAction.EXECUTE);
            waterDebt -= drain;
        }
        if (level instanceof ServerLevel server && level.random.nextInt(3) == 0 && structure.max != null) {
            server.sendParticles(ParticleTypes.CLOUD, structure.max.getX() - 0.5, structure.max.getY() + 1.1, structure.max.getZ() - 0.5,
                    2, 0.3, 0.05, 0.3, 0.01);
        }
    }

    /** Called by turbines once per thermal tick. */
    public double extractSteam(double max) {
        if (!isFormed()) return 0.0;
        double taken = Math.max(0, Math.min(max, steam));
        steam -= taken;
        if (taken > 0) setChanged();
        return taken;
    }

    public double getSteam() {
        return steam;
    }

    @Override
    public double getTemperature() {
        return temperature;
    }

    @Override
    public void setTemperature(double temperature) {
        this.temperature = Math.max(ReactorPhysics.AMBIENT_TEMPERATURE, temperature);
    }

    @Override
    public double getThermalCapacity() {
        return ReactorPhysics.STEAM_GENERATOR_CAPACITY * levels();
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return true;
    }

    @Override
    public Component getStatusLine() {
        if (!isFormed()) {
            return Component.translatable("fissioncore.steam_generator.not_formed").withStyle(ChatFormatting.RED)
                    .append(" ").append((structure != null ? structure.message() : Component.empty()).copy().withStyle(ChatFormatting.GOLD));
        }
        return Component.translatable("fissioncore.status.steam_generator", ReactorPhysics.fmt(temperature),
                tank.getFluidAmount(), tank.getCapacity(), ReactorPhysics.fmt(steam), ReactorPhysics.fmt(lastSteamProduced))
                .withStyle(ChatFormatting.GOLD);
    }

    // ---------------------------------------------------------------- goggles (client, synced)

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        String pad = "    ";
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.steam_generator").withStyle(ChatFormatting.WHITE)));
        if (!clientFormed) {
            tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.steam_generator.not_formed")).withStyle(ChatFormatting.RED));
            tooltip.add(Component.literal(pad).append(clientMessage.copy()).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.steam_generator.howto_1")).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.steam_generator.howto_2")).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.steam_generator.howto_3")).withStyle(ChatFormatting.GRAY));
            return true;
        }
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.sg_size", clientHeight,
                clientPipes, clientWater)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.temperature",
                ReactorPhysics.fmt(temperature))).withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.literal(pad).append(Component.translatable(clientFlow ? "fissioncore.goggles.primary_on"
                : "fissioncore.goggles.primary_off")).withStyle(clientFlow ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.sg_water", clientTank,
                clientCapacity)).withStyle(clientTank > 0 ? ChatFormatting.BLUE : ChatFormatting.RED));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.sg_steam",
                ReactorPhysics.fmt(steam), ReactorPhysics.fmt(lastSteamProduced))).withStyle(ChatFormatting.WHITE));
        return true;
    }

    // ---------------------------------------------------------------- NBT / sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Temperature", temperature);
        tag.putDouble("Steam", steam);
        tag.putDouble("WaterDebt", waterDebt);
        tag.putInt("TankCapacity", tank.getCapacity());
        tag.put("Tank", tank.writeToNBT(registries, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : ReactorPhysics.AMBIENT_TEMPERATURE;
        steam = tag.getDouble("Steam");
        waterDebt = tag.getDouble("WaterDebt");
        if (tag.contains("TankCapacity")) tank.setCapacity(Math.max(ReactorPhysics.WATER_TANK_CAPACITY, tag.getInt("TankCapacity")));
        tank.readFromNBT(registries, tag.getCompound("Tank"));
        if (tag.contains("Formed")) {
            clientFormed = tag.getBoolean("Formed");
            clientFlow = tag.getBoolean("Flow");
            clientHeight = tag.getInt("Height");
            clientPipes = tag.getInt("Pipes");
            clientWater = tag.getInt("WaterBlocks");
            clientTank = tag.getInt("TankMb");
            clientCapacity = tag.getInt("TankCap");
            lastSteamProduced = tag.getDouble("Produced");
            if (tag.contains("Message")) {
                Component c = Component.Serializer.fromJson(tag.getString("Message"), registries);
                clientMessage = c != null ? c : Component.empty();
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("Temperature", temperature);
        tag.putDouble("Steam", steam);
        tag.putBoolean("Formed", isFormed());
        tag.putBoolean("Flow", hasPrimaryFlow());
        tag.putInt("Height", structure != null ? structure.height() : 0);
        tag.putInt("Pipes", structure != null ? structure.pipes : 0);
        tag.putInt("WaterBlocks", structure != null ? structure.water : 0);
        tag.putInt("TankMb", tank.getFluidAmount());
        tag.putInt("TankCap", tank.getCapacity());
        tag.putDouble("Produced", lastSteamProduced);
        if (structure != null) tag.putString("Message", Component.Serializer.toJson(structure.message(), registries));
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
