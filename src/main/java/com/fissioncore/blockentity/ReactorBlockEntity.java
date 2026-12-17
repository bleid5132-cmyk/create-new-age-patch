package com.fissioncore.blockentity;

import com.fissioncore.block.ReactorBlock;
import com.fissioncore.multiblock.IHeatNode;
import com.fissioncore.multiblock.IStatusProvider;
import com.fissioncore.multiblock.ReactorMultiblockValidator;
import com.fissioncore.multiblock.ReactorMultiblockValidator.ValidationResult;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.multiblock.ThermalNetwork;
import com.fissioncore.registry.ModBlockEntities;
import com.fissioncore.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

import java.util.List;

/**
 * Controller of the 3x3xH reactor built around Create: New Age Reactor Rods ({@code create_new_age:reactor_rod}).
 * Fuel comes exclusively from Create: New Age: {@code create_new_age:nuclear_fuel} put into the
 * {@code create_new_age:reactor_fuel_acceptor} in the roof, which fuels the rod column below it.
 * Every thermal tick (1 s) the controller:
 * <ol>
 *   <li>re-validates the structure ({@link ReactorMultiblockValidator});</li>
 *   <li>drains the heat the Create: New Age rods produced ({@link ReactorRodBlockEntity#getHeat()}), so they never
 *       reach their own overheat explosion, converts it (600 CNA heat/s -> 200 HU/s per rod) and applies control rods,
 *       SCRAM and temperature feedback;</li>
 *   <li>diffuses core heat into heat pipes at the floor Heat Port(s) and next to the controller.</li>
 * </ol>
 * Auto-SCRAM at 650 °C; after 30 s above 1200 °C every Reactor Rod turns into corium (no explosion).
 */
public class ReactorBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider {
    private int controlRodInsertion = 100; // %, starts fully inserted (safe)
    private boolean scram;
    private boolean autoScram = true;
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE;
    private int meltdownTimer;
    private int redstone;
    private double lastHeatGenerated;
    private double heatOutAccumulator;
    private double lastHeatOut;
    private int lastComparator;
    private int rodBlocks; // rods of the last formed structure (persisted: thermal capacity)
    private int lastWorkingRods;

    private ValidationResult structure;
    private List<BlockPos> lastKnownRods = List.of();

    public ReactorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REACTOR.get(), pos, state);
    }

    public void serverTick() {
        if (level == null || !ThermalNetwork.isThermalTick(level)) return;
        thermalTick();
    }

    // ---------------------------------------------------------------- multiblock

    /** Re-scans the multiblock now and links the floor heat ports. */
    public ValidationResult revalidate() {
        if (level == null || level.isClientSide) return structure;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof ReactorBlock)) return structure;
        ValidationResult result = ReactorMultiblockValidator.validate(level, worldPosition, state.getValue(ReactorBlock.FACING));
        structure = result;
        if (result.valid) {
            if (rodBlocks != result.fuelRods.size()) {
                rodBlocks = result.fuelRods.size();
                setChanged();
            }
            lastKnownRods = result.fuelRods;
            for (BlockPos port : result.heatPorts) {
                if (level.getBlockEntity(port) instanceof ReactorHeatPortBlockEntity hp) hp.link(worldPosition);
            }
        }
        return result;
    }

    private ReactorRodBlockEntity rodAt(BlockPos pos) {
        if (level == null || !level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof ReactorRodBlockEntity rod ? rod : null;
    }

    /** Controller removed: forget the structure (the Create: New Age rods keep their own state). */
    public void shutdownStructure() {
        structure = null;
        lastKnownRods = List.of();
    }

    public boolean isFormed() {
        return structure != null && structure.valid;
    }

    public ValidationResult getStructure() {
        return structure;
    }

    public boolean hasHeatPort(BlockPos pos) {
        return isFormed() && structure.heatPortSet.contains(pos);
    }

    /** Re-validates and reports the structure (chat) + live status (action bar). */
    public void reportTo(Player player) {
        ValidationResult r = revalidate();
        if (r == null) return;
        if (r.valid) {
            player.displayClientMessage(r.message().copy().withStyle(ChatFormatting.GREEN), false);
        } else {
            player.displayClientMessage(Component.translatable("fissioncore.message.not_formed").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(" ").append(r.message().copy().withStyle(ChatFormatting.RED)), false);
        }
        player.displayClientMessage(getStatusLine(), true);
    }

    // ---------------------------------------------------------------- simulation

    private void thermalTick() {
        redstone = level.getBestNeighborSignal(worldPosition);
        ValidationResult s = revalidate();
        boolean formed = s != null && s.valid;
        double insertion = getEffectiveInsertion();

        // Drain the heat the Create: New Age rods produced (also while unformed, so they never explode on their own).
        double captured = 0.0;
        int working = 0;
        for (BlockPos p : formed ? s.fuelRods : lastKnownRods) {
            ReactorRodBlockEntity rod = rodAt(p);
            if (rod == null) continue;
            BlockState rs = rod.getBlockState();
            if (rod.fuel > 0 || (rs.hasProperty(ReactorRodBlock.ACTIVE) && rs.getValue(ReactorRodBlock.ACTIVE))) working++;
            float h = rod.getHeat();
            if (h <= 0) continue;
            rod.setHeat(0.0F);
            rod.setChanged();
            if (formed) captured += h * ReactorPhysics.CNA_HEAT_TO_HU;
        }
        lastWorkingRods = formed ? working : 0;
        // control rods absorb the inserted fraction of the captured heat; temperature feedback applies
        double heat = formed ? captured * ReactorPhysics.powerFraction(insertion, temperature) : 0.0;
        lastHeatGenerated = heat;
        addHeat(heat);

        removeHeat(ReactorPhysics.REACTOR_PASSIVE_LOSS * (temperature - ReactorPhysics.AMBIENT_TEMPERATURE));
        ThermalNetwork.diffuse(level, worldPosition, this);
        lastHeatOut = heatOutAccumulator;
        heatOutAccumulator = 0;

        // safety
        if (autoScram && !scram && temperature >= ReactorPhysics.OVERHEAT) {
            scram = true;
            level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.0F, 0.5F);
        }
        if (temperature >= ReactorPhysics.MELTDOWN) {
            meltdownTimer++;
            if (meltdownTimer >= ReactorPhysics.MELTDOWN_SECONDS) {
                meltdown();
                return;
            }
        } else if (meltdownTimer > 0) {
            meltdownTimer--;
        }

        boolean running = formed && heat > 1.0;
        BlockState state = getBlockState();
        if (state.getValue(ReactorBlock.ACTIVE) != running) {
            level.setBlock(worldPosition, state.setValue(ReactorBlock.ACTIVE, running), 3);
        }
        int comparator = getComparatorLevel();
        if (comparator != lastComparator) {
            lastComparator = comparator;
            level.updateNeighbourForOutputSignal(worldPosition, state.getBlock());
        }
        setChanged();
    }

    /** Safe meltdown: every Create: New Age Reactor Rod becomes corium (with its fuel), the base survives. */
    private void meltdown() {
        level.playSound(null, worldPosition, SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.BLOCKS, 2.0F, 0.6F);
        BlockState corium = ModBlocks.CORIUM.get().defaultBlockState();
        boolean any = false;
        for (BlockPos p : lastKnownRods) {
            if (level.isLoaded(p) && level.getBlockState(p).getBlock() instanceof ReactorRodBlock) {
                level.removeBlockEntity(p);
                level.setBlock(p, corium, 3);
                any = true;
            }
        }
        meltdownTimer = 0;
        scram = true;
        lastKnownRods = List.of();
        setChanged();
        if (!any) { // no known rods (structure never formed after a reload): the controller itself melts
            level.setBlock(worldPosition, corium, 3);
            return;
        }
        BlockState state = getBlockState();
        if (state.getValue(ReactorBlock.ACTIVE)) level.setBlock(worldPosition, state.setValue(ReactorBlock.ACTIVE, false), 3);
        revalidate();
    }

    // ---------------------------------------------------------------- interaction

    public void adjustControlRods(int delta) {
        controlRodInsertion = Math.max(0, Math.min(100, controlRodInsertion + delta));
        setChanged();
    }

    public void toggleScram(Player player) {
        if (!scram) {
            scram = true;
            player.displayClientMessage(Component.translatable("fissioncore.message.scram_tripped").withStyle(ChatFormatting.RED), true);
        } else if (temperature < ReactorPhysics.OVERHEAT) {
            scram = false;
            player.displayClientMessage(Component.translatable("fissioncore.message.scram_reset").withStyle(ChatFormatting.GREEN), true);
        } else {
            player.displayClientMessage(Component.translatable("fissioncore.message.scram_too_hot",
                    ReactorPhysics.fmt(ReactorPhysics.OVERHEAT)).withStyle(ChatFormatting.GOLD), true);
        }
        setChanged();
    }

    public void toggleAutoScram(Player player) {
        autoScram = !autoScram;
        player.displayClientMessage(Component.translatable(autoScram ? "fissioncore.message.auto_scram_on"
                : "fissioncore.message.auto_scram_off").withStyle(autoScram ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        setChanged();
    }

    // ---------------------------------------------------------------- getters

    /** Create: New Age Reactor Rods of the formed structure that were burning fuel during the last thermal tick. */
    public int getActiveRods() {
        return lastWorkingRods;
    }

    public double getEffectiveInsertion() {
        return ReactorPhysics.controlInsertion(controlRodInsertion, redstone, scram);
    }

    public int getControlRodInsertion() {
        return controlRodInsertion;
    }

    public boolean isScram() {
        return scram;
    }

    public int getComparatorLevel() {
        return ReactorPhysics.comparatorLevel(temperature);
    }

    @Override
    public Component getStatusLine() {
        ReactorPhysics.Zone zone = ReactorPhysics.zone(temperature);
        ChatFormatting color = switch (zone) {
            case COLD -> ChatFormatting.AQUA;
            case NORMAL -> ChatFormatting.GREEN;
            case OVERHEAT -> ChatFormatting.GOLD;
            case CRITICAL -> ChatFormatting.RED;
            case MELTDOWN -> ChatFormatting.DARK_RED;
        };
        MutableComponent line = Component.translatable("fissioncore.status.reactor",
                ReactorPhysics.fmt(temperature), getActiveRods(), isFormed() ? structure.fuelRods.size() : 0,
                ReactorPhysics.fmt(getEffectiveInsertion() * 100), ReactorPhysics.fmt(lastHeatGenerated),
                ReactorPhysics.fmt(lastHeatOut)).withStyle(color);
        line.append(" ").append(Component.translatable(zone.key()).withStyle(color, ChatFormatting.BOLD));
        if (!isFormed()) line.append(" ").append(Component.translatable("fissioncore.status.not_formed").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        if (scram) line.append(" ").append(Component.translatable("fissioncore.status.scram").withStyle(ChatFormatting.RED));
        if (!autoScram) line.append(" ").append(Component.translatable("fissioncore.status.auto_scram_off").withStyle(ChatFormatting.DARK_RED));
        if (meltdownTimer > 0) line.append(" ").append(Component.translatable("fissioncore.status.meltdown_timer",
                ReactorPhysics.MELTDOWN_SECONDS - meltdownTimer).withStyle(ChatFormatting.DARK_RED));
        return line;
    }

    // ---------------------------------------------------------------- IHeatNode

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
        return ReactorPhysics.reactorCapacity(rodBlocks);
    }

    @Override
    public boolean canConnectHeat(Direction side) {
        return true;
    }

    @Override
    public void onHeatTransferred(double heat) {
        if (heat < 0) heatOutAccumulator -= heat;
    }

    // ---------------------------------------------------------------- NBT

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("ControlRods", controlRodInsertion);
        tag.putBoolean("Scram", scram);
        tag.putBoolean("AutoScram", autoScram);
        tag.putDouble("Temperature", temperature);
        tag.putInt("MeltdownTimer", meltdownTimer);
        tag.putInt("RodBlocks", rodBlocks);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        controlRodInsertion = tag.contains("ControlRods") ? tag.getInt("ControlRods") : 100;
        scram = tag.getBoolean("Scram");
        autoScram = !tag.contains("AutoScram") || tag.getBoolean("AutoScram");
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : ReactorPhysics.AMBIENT_TEMPERATURE;
        meltdownTimer = tag.getInt("MeltdownTimer");
        rodBlocks = tag.getInt("RodBlocks");
    }
}
