package com.fissioncore.blockentity;

import com.fissioncore.block.ReactorBlock;
import com.fissioncore.menu.ReactorMenu;
import com.fissioncore.multiblock.IHeatNode;
import com.fissioncore.multiblock.IStatusProvider;
import com.fissioncore.multiblock.ReactorFuel;
import com.fissioncore.multiblock.ReactorMultiblockValidator;
import com.fissioncore.multiblock.ReactorMultiblockValidator.ValidationResult;
import com.fissioncore.multiblock.ReactorPhysics;
import com.fissioncore.multiblock.ThermalNetwork;
import com.fissioncore.registry.ModBlockEntities;
import com.fissioncore.registry.ModBlocks;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlockEntity;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlockEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Controller of the 3x3xH reactor built around Create: New Age Reactor Rods ({@code create_new_age:reactor_rod}).
 *
 * <p><b>Why reactors used to blow up:</b> a Create: New Age rod adds {@code nuclearReactorRodHeat} (30) heat EVERY tick
 * while it has fuel and explodes on its own above {@code 16000 x overheatingMultiplier}. The old controller only
 * drained rods once per second and only rods of a <i>valid</i> structure — rods in an incomplete or broken shell were
 * never drained and exploded after ~27 s, and there was no way to stop the burn except breaking blocks.</p>
 *
 * <p>Now, every server tick, the controller scans the rod column behind it (valid structure or not) and:</p>
 * <ul>
 *   <li>always clamps the CNA rod heat to 0, so the CNA explosion can never trigger;</li>
 *   <li>when STOPPED / SCRAMmed / not formed: withdraws the rods' fuel into its own buffer (fuel is conserved, the rods
 *       go dark, nothing heats the core), so the core cools down through the heat ports and passive losses;</li>
 *   <li>when RUNNING: returns buffered fuel and feeds fuel from the GUI slot into the rods, and turns the captured rod
 *       heat into core heat scaled by (100 % - control rods) and temperature feedback.</li>
 * </ul>
 * Auto-SCRAM at 650 °C stops the reactor (running = false, rods 100 %). Meltdown only after 30 s above 1200 °C while
 * running; the timer resets as soon as the core drops below 1200 °C or the reactor is stopped.
 */
public class ReactorBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider, MenuProvider, IHaveGoggleInformation {
    public static final int MAX_RODS = ReactorMultiblockValidator.MAX_HEIGHT - 2;
    /** ContainerData: 0..23 scalar telemetry, then per-rod temperatures and per-rod Y levels (bottom to top). */
    public static final int ROD_TEMP_BASE = 24;
    public static final int ROD_Y_BASE = ROD_TEMP_BASE + MAX_RODS;
    public static final int DATA_COUNT = ROD_Y_BASE + MAX_RODS;

    private int controlRodInsertion = 100; // %, starts fully inserted (safe)
    private boolean running;               // derived every tick (see updateRunning), starts STOPPED
    private boolean manualStart;           // START button: runs even without redstone
    private boolean manualStopped;         // STOP button while redstone is high: stays off until the next rising edge
    private boolean lastRedstonePowered;
    private boolean redstonePowered;
    private BlockPos litMin, litMax;       // shell box whose glass is currently lit
    private int[] glowRodYs = new int[0];  // client: Y of burning rods (Cherenkov glow)
    private BlockPos glowColumn;           // client: x/z of the rod column
    private boolean scram;
    private boolean autoScram = true;
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE;
    private double rodTemperature = ReactorPhysics.AMBIENT_TEMPERATURE;
    private int meltdownTimer;
    private int redstone;
    private double lastHeatGenerated;
    private double heatOutAccumulator;
    private double lastHeatOut;
    private double capturedCnaHeat; // CNA rod heat drained since the last thermal tick
    private double portOutAccumulator;
    private double lastPortOut;      // HU/s leaving through the floor heat port(s)
    private double peakTemperature = ReactorPhysics.AMBIENT_TEMPERATURE; // session peak (not saved)
    private int acceptorItems;       // fuel items waiting in the roof fuel acceptor(s)
    private long acceptorFuel;       // their worth in rod ticks
    private List<BlockPos> orderedRods = List.of(); // bottom -> top
    private final double[] rodTemps = new double[MAX_RODS];
    private final double[] rodHeatAcc = new double[MAX_RODS];
    private final int[] rodLevels = new int[MAX_RODS];
    private int lastComparator;
    private int rodBlocks;           // rods of the last formed structure (persisted: thermal capacity)
    private int lastWorkingRods;
    private long storedFuel;         // CNA fuel ticks withdrawn from the rods / taken from the slot
    private long rodFuel;            // fuel ticks currently inside the rods (last scan)
    private int syncTimer;
    private int lastSyncHash;

    // client-side mirror of the structure state (from the update tag)
    private boolean clientFormed;
    private int clientRods;
    private int clientHeight;

    private ValidationResult structure;
    private List<BlockPos> columnRods = List.of();

    private final ItemStackHandler fuelSlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return ReactorFuel.isFuel(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> clamp(Math.round(temperature));
                case 1 -> clamp(Math.round(rodTemperature));
                case 2 -> clamp(Math.round(lastHeatGenerated));
                case 3 -> running ? 1 : 0;
                case 4 -> scram ? 1 : 0;
                case 5 -> autoScram ? 1 : 0;
                case 6 -> controlRodInsertion;
                case 7 -> isFormed() ? 1 : 0;
                case 8 -> lastWorkingRods;
                case 9 -> getRodCount();
                case 10 -> getFuelMinutes();
                case 11 -> getHeight();
                case 12 -> clamp(Math.round(lastHeatOut));
                case 13 -> meltdownTimer;
                case 14 -> (int) Math.round(getEffectiveInsertion() * 100);
                case 15 -> clamp(Math.round(lastPortOut));
                case 16 -> clamp(acceptorItems);
                case 17 -> (int) Math.min(32000, acceptorFuel / Math.max(1, getRodCount()) / 1200);
                case 18 -> clamp(Math.round(peakTemperature));
                case 19 -> (int) Math.round(warnThreshold());
                case 20 -> Math.min(orderedRods.size(), MAX_RODS);
                case 21 -> modeId();
                case 22 -> redstonePowered ? 1 : 0;
                default -> {
                    if (index >= ROD_TEMP_BASE && index < ROD_Y_BASE) {
                        int i = index - ROD_TEMP_BASE;
                        yield i < orderedRods.size() ? clamp(Math.round(rodTemps[i])) : 0;
                    }
                    if (index >= ROD_Y_BASE && index < DATA_COUNT) {
                        int i = index - ROD_Y_BASE;
                        yield i < orderedRods.size() ? rodLevels[i] : 0;
                    }
                    yield 0;
                }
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

    public ReactorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REACTOR.get(), pos, state);
    }

    private static int clamp(long v) {
        return (int) Math.max(-32000, Math.min(32000, v));
    }

    // ---------------------------------------------------------------- ticking

    public void serverTick() {
        if (level == null || level.isClientSide) return;
        if (structure == null) revalidate();
        updateRunning();
        rodTick();
        if (ThermalNetwork.isThermalTick(level)) thermalTick();
        if (++syncTimer >= 10) {
            syncTimer = 0;
            int hash = java.util.Objects.hash((int) temperature, (int) rodTemperature, (int) lastHeatGenerated, running, scram,
                    autoScram, isFormed(), controlRodInsertion, lastWorkingRods, getRodCount(), getHeight(), meltdownTimer, manualStart, isActivelyGenerating());
            if (hash != lastSyncHash) {
                lastSyncHash = hash;
                BlockState s = getBlockState();
                level.sendBlockUpdated(worldPosition, s, s, 3);
            }
        }
    }

    /** Redstone + manual override: running = !SCRAM && formed && (manualStart || (redstone && !manualStopped)). */
    private void updateRunning() {
        redstonePowered = level.hasNeighborSignal(worldPosition);
        if (redstonePowered && !lastRedstonePowered) manualStopped = false; // rising edge re-arms auto mode
        lastRedstonePowered = redstonePowered;
        boolean now = !scram && isFormed() && (manualStart || (redstonePowered && !manualStopped));
        if (now != running) {
            running = now;
            if (!now) {
                capturedCnaHeat = 0.0;
                meltdownTimer = 0;
                lastHeatGenerated = 0.0;
                applyActiveState(false);
            }
            setChanged();
        }
    }

    /** 0 stopped, 1 manual, 2 auto (redstone), 3 SCRAM. */
    public int modeId() {
        if (scram) return 3;
        if (running) return manualStart ? 1 : 2;
        return 0;
    }

    public boolean isActivelyGenerating() {
        return running && !scram && lastHeatGenerated > 0.0;
    }

    /** ACTIVE controller state + lit reactor glass (block light) follow active generation. */
    private void applyActiveState(boolean active) {
        BlockState state = getBlockState();
        if (state.getBlock() instanceof ReactorBlock && state.getValue(ReactorBlock.ACTIVE) != active) {
            level.setBlock(worldPosition, state.setValue(ReactorBlock.ACTIVE, active), 3);
        }
        if (active && isFormed()) {
            if (litMin != null && (!litMin.equals(structure.min) || !litMax.equals(structure.max))) lightGlass(litMin, litMax, false);
            litMin = structure.min;
            litMax = structure.max;
            lightGlass(litMin, litMax, true);
        } else if (litMin != null) {
            lightGlass(litMin, litMax, false);
            litMin = litMax = null;
        }
    }

    private void lightGlass(BlockPos min, BlockPos max, boolean lit) {
        for (BlockPos p : BlockPos.betweenClosed(min, max)) {
            if (!level.isLoaded(p)) continue;
            BlockState gs = level.getBlockState(p);
            if (gs.getBlock() instanceof com.fissioncore.block.ReactorGlassBlock && gs.getValue(com.fissioncore.block.ReactorGlassBlock.LIT) != lit) {
                level.setBlock(p.immutable(), gs.setValue(com.fissioncore.block.ReactorGlassBlock.LIT, lit), 2);
            }
        }
    }

    private boolean producing() {
        return running && !scram && isFormed();
    }

    /** Every tick: clamp CNA rod heat (no CNA explosion ever) and hold or release fuel. */
    private void rodTick() {
        boolean produce = producing();
        long inRods = 0;
        int working = 0;
        for (int i = 0; i < orderedRods.size(); i++) {
            ReactorRodBlockEntity rod = rodAt(orderedRods.get(i));
            if (rod == null) continue;
            if (rod.heat > 0.0F) {
                if (produce) {
                    capturedCnaHeat += rod.heat;
                    if (i < MAX_RODS) rodHeatAcc[i] += rod.heat;
                }
                rod.heat = 0.0F;
                rod.setChanged();
            }
            if (!produce && rod.fuel > 0) { // stopped: pull the fuel out so the rod stops burning
                storedFuel += rod.fuel;
                rod.fuel = 0;
                rod.setChanged();
            }
            inRods += rod.fuel;
            BlockState rs = rod.getBlockState();
            if (rod.fuel > 0 || (rs.hasProperty(ReactorRodBlock.ACTIVE) && rs.getValue(ReactorRodBlock.ACTIVE))) working++;
        }
        rodFuel = inRods;
        lastWorkingRods = produce ? working : 0;
    }

    /** Running: top up rods below 1 min of fuel from the buffer, then from the GUI fuel slot. */
    private void feedRods() {
        for (BlockPos p : structure.fuelRods) {
            ReactorRodBlockEntity rod = rodAt(p);
            if (rod == null || rod.fuel >= ReactorFuel.FEED_THRESHOLD) continue;
            int want = ReactorFuel.FEED_TARGET - rod.fuel;
            if (storedFuel < want) pullFromSlot();
            int give = (int) Math.min(want, storedFuel);
            if (give <= 0) continue;
            rod.fuel = Math.min(ReactorFuel.ROD_FUEL_CAP, rod.fuel + give);
            storedFuel -= give;
            rod.setChanged();
        }
    }

    private void pullFromSlot() {
        ItemStack stack = fuelSlot.getStackInSlot(0);
        int value = ReactorFuel.fuelValue(stack);
        if (value <= 0) return;
        fuelSlot.extractItem(0, 1, false);
        storedFuel += value;
        setChanged();
    }

    private void thermalTick() {
        ValidationResult s = revalidate();
        boolean formed = s != null && s.valid;
        if (!formed && running) updateRunning(); // broken shell: stop and hold the fuel
        if (formed && producing()) feedRods();

        double insertion = getEffectiveInsertion();
        double heat = producing() ? capturedCnaHeat * ReactorPhysics.CNA_HEAT_TO_HU * ReactorPhysics.powerFraction(insertion, temperature) : 0.0;
        capturedCnaHeat = 0.0;
        lastHeatGenerated = heat;
        addHeat(heat);

        removeHeat(ReactorPhysics.REACTOR_PASSIVE_LOSS * (temperature - ReactorPhysics.AMBIENT_TEMPERATURE));
        ThermalNetwork.diffuse(level, worldPosition, this);
        lastHeatOut = heatOutAccumulator;
        heatOutAccumulator = 0;

        lastPortOut = portOutAccumulator;
        portOutAccumulator = 0;

        // individual rod cladding temperatures: core + the heat flux of that rod
        double fraction = producing() ? ReactorPhysics.CNA_HEAT_TO_HU * ReactorPhysics.powerFraction(insertion, temperature) : 0.0;
        double max = orderedRods.isEmpty() ? temperature : ReactorPhysics.AMBIENT_TEMPERATURE;
        for (int i = 0; i < Math.min(orderedRods.size(), MAX_RODS); i++) {
            double target = temperature + rodHeatAcc[i] * fraction * ReactorPhysics.ROD_TEMP_PER_HU;
            rodTemps[i] += (target - rodTemps[i]) * 0.5;
            rodHeatAcc[i] = 0.0;
            max = Math.max(max, rodTemps[i]);
        }
        rodTemperature = max;
        peakTemperature = Math.max(peakTemperature, Math.max(temperature, rodTemperature));
        scanAcceptors(s);

        // safety
        if (autoScram && running && temperature >= ReactorPhysics.AUTO_SCRAM) {
            tripScram();
        }
        if (running && temperature >= ReactorPhysics.MELTDOWN) {
            meltdownTimer++;
            if (meltdownTimer >= ReactorPhysics.MELTDOWN_SECONDS) {
                meltdown();
                return;
            }
        } else {
            meltdownTimer = 0;
        }

        applyActiveState(producing() && heat > 0.5);
        int comparator = getComparatorLevel();
        if (comparator != lastComparator) {
            lastComparator = comparator;
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        setChanged();
    }

    private void tripScram() {
        scram = true;
        running = false;
        manualStart = false;
        lastHeatGenerated = 0.0;
        if (level != null) applyActiveState(false);
        controlRodInsertion = 100;
        capturedCnaHeat = 0.0;
        level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.0F, 0.5F);
        setChanged();
    }

    /** Safe meltdown: every Create: New Age Reactor Rod becomes corium (with its fuel), the base survives. */
    private void meltdown() {
        level.playSound(null, worldPosition, SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.BLOCKS, 2.0F, 0.6F);
        BlockState corium = ModBlocks.CORIUM.get().defaultBlockState();
        List<BlockPos> rods = isFormed() ? structure.fuelRods : columnRods;
        for (BlockPos p : rods) {
            if (level.isLoaded(p) && level.getBlockState(p).getBlock() instanceof ReactorRodBlock) {
                level.removeBlockEntity(p);
                level.setBlock(p, corium, 3);
            }
        }
        meltdownTimer = 0;
        running = false;
        manualStart = false;
        scram = true;
        storedFuel = 0;
        lastHeatGenerated = 0.0;
        setChanged();
        applyActiveState(false);
        revalidate();
    }

    // ---------------------------------------------------------------- multiblock

    /** Re-scans the multiblock now, links the floor heat ports and remembers the rod column behind the controller. */
    public ValidationResult revalidate() {
        if (level == null || level.isClientSide) return structure;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof ReactorBlock)) return structure;
        Direction facing = state.getValue(ReactorBlock.FACING);
        ValidationResult result = ReactorMultiblockValidator.validate(level, worldPosition, facing);
        structure = result;
        if (result.valid) {
            if (rodBlocks != result.fuelRods.size()) {
                rodBlocks = result.fuelRods.size();
                setChanged();
            }
            columnRods = result.fuelRods;
            for (BlockPos port : result.heatPorts) {
                if (level.getBlockEntity(port) instanceof ReactorHeatPortBlockEntity hp) hp.link(worldPosition);
            }
        } else {
            columnRods = scanColumn(worldPosition.relative(facing.getOpposite()));
        }
        updateOrderedRods(result);
        return result;
    }

    private void updateOrderedRods(ValidationResult result) {
        List<BlockPos> rods = new ArrayList<>(result.valid ? result.fuelRods : columnRods);
        rods.sort(java.util.Comparator.comparingInt(BlockPos::getY));
        if (rods.equals(orderedRods)) return;
        int floorY = result.valid ? result.min.getY() : (rods.isEmpty() ? 0 : rods.get(0).getY() - 1);
        orderedRods = List.copyOf(rods);
        for (int i = 0; i < MAX_RODS; i++) {
            rodTemps[i] = temperature;
            rodHeatAcc[i] = 0.0;
            rodLevels[i] = i < rods.size() ? rods.get(i).getY() - floorY : 0;
        }
    }

    /** Fuel waiting in the Create: New Age fuel acceptor(s) of the roof (their public {@code container}). */
    private void scanAcceptors(ValidationResult s) {
        int items = 0;
        long fuel = 0;
        if (s != null && s.valid) {
            for (BlockPos p : s.fuelAcceptors) {
                if (!level.isLoaded(p)) continue;
                if (level.getBlockEntity(p) instanceof ReactorFuelAcceptorBlockEntity acceptor && acceptor.container != null) {
                    for (int i = 0; i < acceptor.container.getContainerSize(); i++) {
                        ItemStack st = acceptor.container.getItem(i);
                        if (st.isEmpty()) continue;
                        items += st.getCount();
                        fuel += (long) ReactorFuel.fuelValue(st) * st.getCount();
                    }
                }
            }
        }
        acceptorItems = items;
        acceptorFuel = fuel;
    }

    /** Overheat warning level: 80 % of the auto-SCRAM threshold (of the meltdown threshold if auto-SCRAM is off). */
    public double warnThreshold() {
        return 0.8 * (autoScram ? ReactorPhysics.AUTO_SCRAM : ReactorPhysics.MELTDOWN);
    }

    /** Called by a floor heat port when heat leaves through it. */
    public void onPortHeatTransferred(double heat) {
        onHeatTransferred(heat);
        if (heat < 0) portOutAccumulator -= heat;
    }

    /** Rods in the column behind the controller even if the shell is incomplete (they must never run unattended). */
    private List<BlockPos> scanColumn(BlockPos center) {
        List<BlockPos> rods = new ArrayList<>();
        for (int dir = -1; dir <= 1; dir += 2) {
            for (int i = (dir > 0 ? 0 : 1); i <= ReactorMultiblockValidator.MAX_HEIGHT; i++) {
                BlockPos p = center.above(dir * i);
                if (!level.isLoaded(p)) break;
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof ReactorRodBlock) rods.add(p);
                else if (!s.isAir()) break;
            }
        }
        return rods;
    }

    private ReactorRodBlockEntity rodAt(BlockPos pos) {
        if (level == null || !level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof ReactorRodBlockEntity rod ? rod : null;
    }

    /** Controller removed: give the withheld fuel back to the rods, drop the rest as items with the slot content. */
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (BlockPos p : isFormed() ? structure.fuelRods : columnRods) {
            ReactorRodBlockEntity rod = rodAt(p);
            if (rod == null || storedFuel <= 0) continue;
            int give = (int) Math.min(ReactorFuel.ROD_FUEL_CAP - rod.fuel, storedFuel);
            if (give > 0) {
                rod.fuel += give;
                storedFuel -= give;
                rod.setChanged();
            }
        }
        while (storedFuel >= ReactorFuel.NUCLEAR_FUEL_VALUE) {
            storedFuel -= ReactorFuel.NUCLEAR_FUEL_VALUE;
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                    ReactorFuel.nuclearFuelStack());
        }
        storedFuel = 0;
        ItemStack slot = fuelSlot.getStackInSlot(0);
        if (!slot.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, slot.copy());
            fuelSlot.setStackInSlot(0, ItemStack.EMPTY);
        }
        structure = null;
        columnRods = List.of();
    }

    public boolean isFormed() {
        if (level != null && level.isClientSide) return clientFormed;
        return structure != null && structure.valid;
    }

    public ValidationResult getStructure() {
        return structure;
    }

    public boolean hasHeatPort(BlockPos pos) {
        return structure != null && structure.valid && structure.heatPortSet.contains(pos);
    }

    public int getRodCount() {
        if (level != null && level.isClientSide) return clientRods;
        return isFormed() ? structure.fuelRods.size() : columnRods.size();
    }

    public int getHeight() {
        if (level != null && level.isClientSide) return clientHeight;
        return isFormed() ? structure.height() : 0;
    }

    /** Minutes of full-power operation left (rods + buffer + slot). */
    public int getFuelMinutes() {
        long slot = (long) ReactorFuel.fuelValue(fuelSlot.getStackInSlot(0)) * fuelSlot.getStackInSlot(0).getCount();
        long total = rodFuel + storedFuel + slot;
        int rods = Math.max(1, getRodCount());
        return (int) Math.min(32000, total / rods / 20 / 60);
    }

    /** Re-validates and reports the structure in chat (used by the heat port / control rod item feedback). */
    public void reportTo(Player player) {
        ValidationResult r = revalidate();
        if (r == null) return;
        if (r.valid) {
            player.displayClientMessage(r.message().copy().withStyle(ChatFormatting.GREEN), false);
        } else {
            player.displayClientMessage(Component.translatable("fissioncore.message.not_formed").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                    .append(" ").append(r.message().copy().withStyle(ChatFormatting.RED)), false);
        }
    }

    // ---------------------------------------------------------------- controls (GUI packets, items, wrench)

    public static final int ACTION_START = 0;
    public static final int ACTION_SCRAM = 1;
    public static final int ACTION_AUTO_SCRAM = 2;
    public static final int ACTION_RODS = 3; // value = delta %
    public static final int ACTION_STOP = 4;

    public void handleAction(Player player, int action, int value) {
        switch (action) {
            case ACTION_START -> start(player);
            case ACTION_STOP -> stop(player);
            case ACTION_SCRAM -> {
                tripScram();
                player.displayClientMessage(Component.translatable("fissioncore.message.scram_tripped").withStyle(ChatFormatting.RED), true);
            }
            case ACTION_AUTO_SCRAM -> toggleAutoScram(player);
            case ACTION_RODS -> adjustControlRods(Math.max(-100, Math.min(100, value)));
            default -> { }
        }
        BlockState s = getBlockState();
        if (level != null) level.sendBlockUpdated(worldPosition, s, s, 3);
    }

    public void start(Player player) {
        ValidationResult r = revalidate();
        if (r == null || !r.valid) {
            if (r != null) player.displayClientMessage(Component.translatable("fissioncore.message.not_formed")
                    .withStyle(ChatFormatting.RED).append(" ").append(r.message()), false);
            return;
        }
        if (scram && temperature >= ReactorPhysics.AUTO_SCRAM) {
            player.displayClientMessage(Component.translatable("fissioncore.message.scram_too_hot",
                    ReactorPhysics.fmt(ReactorPhysics.AUTO_SCRAM)).withStyle(ChatFormatting.GOLD), true);
            return;
        }
        scram = false;
        manualStart = true;
        manualStopped = false;
        if (controlRodInsertion >= 100) controlRodInsertion = 0; // actually produce power right away
        updateRunning();
        player.displayClientMessage(Component.translatable("fissioncore.message.started").withStyle(ChatFormatting.GREEN), true);
        setChanged();
    }

    public void stop(Player player) {
        manualStart = false;
        manualStopped = redstonePowered; // STOP always wins, even with redstone still high
        updateRunning();
        capturedCnaHeat = 0.0;
        meltdownTimer = 0;
        player.displayClientMessage(Component.translatable("fissioncore.message.stopped").withStyle(ChatFormatting.YELLOW), true);
        setChanged();
    }

    public void adjustControlRods(int delta) {
        controlRodInsertion = Math.max(0, Math.min(100, controlRodInsertion + delta));
        setChanged();
    }

    public void toggleAutoScram(Player player) {
        autoScram = !autoScram;
        player.displayClientMessage(Component.translatable(autoScram ? "fissioncore.message.auto_scram_on"
                : "fissioncore.message.auto_scram_off").withStyle(autoScram ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        setChanged();
    }

    // ---------------------------------------------------------------- getters

    public ItemStackHandler getFuelSlot() {
        return fuelSlot;
    }

    public ContainerData getData() {
        return data;
    }

    public int getActiveRods() {
        return lastWorkingRods;
    }

    public double getEffectiveInsertion() {
        return ReactorPhysics.controlInsertion(controlRodInsertion, 0, scram); // redstone now starts/stops the reactor
    }

    public int getControlRodInsertion() {
        return controlRodInsertion;
    }

    public boolean isScram() {
        return scram;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isAutoScram() {
        return autoScram;
    }

    public int[] getGlowRodYs() {
        return glowRodYs;
    }

    public BlockPos getGlowColumn() {
        return glowColumn;
    }

    public double getRodTemperature() {
        return rodTemperature;
    }

    public double getHeatGenerated() {
        return lastHeatGenerated;
    }

    public int getComparatorLevel() {
        return ReactorPhysics.comparatorLevel(temperature);
    }

    public static ChatFormatting tempColor(double t) {
        return t >= ReactorPhysics.CRITICAL ? ChatFormatting.RED : t >= ReactorPhysics.AUTO_SCRAM ? ChatFormatting.GOLD : ChatFormatting.GREEN;
    }

    public String stateKey() {
        if (meltdownTimer > 0) return "fissioncore.state.meltdown";
        if (scram) return "fissioncore.state.scram";
        if (!isFormed()) return "fissioncore.state.invalid";
        if (running) return manualStart ? "fissioncore.state.manual" : "fissioncore.state.auto";
        return "fissioncore.state.stopped";
    }

    @Override
    public Component getStatusLine() {
        ReactorPhysics.Zone zone = ReactorPhysics.zone(temperature);
        ChatFormatting color = tempColor(temperature);
        MutableComponent line = Component.translatable("fissioncore.status.reactor",
                ReactorPhysics.fmt(temperature), getActiveRods(), getRodCount(),
                ReactorPhysics.fmt(getEffectiveInsertion() * 100), ReactorPhysics.fmt(lastHeatGenerated),
                ReactorPhysics.fmt(lastHeatOut)).withStyle(color);
        line.append(" ").append(Component.translatable(zone.key()).withStyle(color, ChatFormatting.BOLD));
        line.append(" ").append(Component.translatable(stateKey()).withStyle(ChatFormatting.WHITE));
        if (!autoScram) line.append(" ").append(Component.translatable("fissioncore.status.auto_scram_off").withStyle(ChatFormatting.DARK_RED));
        if (meltdownTimer > 0) line.append(" ").append(Component.translatable("fissioncore.status.meltdown_timer",
                ReactorPhysics.MELTDOWN_SECONDS - meltdownTimer).withStyle(ChatFormatting.DARK_RED));
        return line;
    }

    // ---------------------------------------------------------------- Create goggles

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        String pad = "    ";
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.reactor").withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.state",
                Component.translatable(stateKey()))).withStyle(running ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.rod_count",
                getRodCount())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.rod_temp",
                ReactorPhysics.fmt(rodTemperature))).withStyle(tempColor(rodTemperature)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.core_temp",
                ReactorPhysics.fmt(temperature))).withStyle(tempColor(temperature)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.power",
                ReactorPhysics.fmt(lastHeatGenerated))).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.control_rods",
                controlRodInsertion)).withStyle(ChatFormatting.AQUA));
        return true;
    }

    // ---------------------------------------------------------------- menu

    @Override
    public Component getDisplayName() {
        return Component.translatable("fissioncore.gui.reactor.title");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new ReactorMenu(id, inventory, this);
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

    // ---------------------------------------------------------------- NBT + client sync

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeShared(tag);
        tag.putInt("MeltdownTimer", meltdownTimer);
        tag.putInt("RodBlocks", rodBlocks);
        tag.putLong("StoredFuel", storedFuel);
        tag.putBoolean("ManualStopped", manualStopped);
        tag.putBoolean("LastRedstone", lastRedstonePowered);
        tag.put("FuelSlot", fuelSlot.serializeNBT(registries));
    }

    private void writeShared(CompoundTag tag) {
        tag.putInt("ControlRods", controlRodInsertion);
        tag.putBoolean("Running", running);
        tag.putBoolean("Scram", scram);
        tag.putBoolean("AutoScram", autoScram);
        tag.putDouble("Temperature", temperature);
        tag.putDouble("RodTemperature", rodTemperature);
        tag.putDouble("HeatGenerated", lastHeatGenerated);
        tag.putBoolean("Formed", isFormed());
        tag.putInt("Rods", getRodCount());
        tag.putInt("Height", getHeight());
        tag.putBoolean("ManualStart", manualStart);
        tag.putDouble("HeatGenerated", lastHeatGenerated);
        // Cherenkov glow: Y of every rod that is burning while the reactor generates
        if (level != null && !level.isClientSide && isActivelyGenerating()) {
            List<Integer> ys = new ArrayList<>();
            for (BlockPos p : orderedRods) {
                ReactorRodBlockEntity rod = rodAt(p);
                if (rod != null && rod.fuel > 0) ys.add(p.getY());
            }
            tag.putIntArray("GlowRods", ys.stream().mapToInt(Integer::intValue).toArray());
            if (!orderedRods.isEmpty()) tag.putLong("GlowColumn", orderedRods.get(0).asLong());
        } else {
            tag.putIntArray("GlowRods", new int[0]);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        controlRodInsertion = tag.contains("ControlRods") ? tag.getInt("ControlRods") : 100;
        running = tag.getBoolean("Running");
        scram = tag.getBoolean("Scram");
        autoScram = !tag.contains("AutoScram") || tag.getBoolean("AutoScram");
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : ReactorPhysics.AMBIENT_TEMPERATURE;
        rodTemperature = tag.contains("RodTemperature") ? tag.getDouble("RodTemperature") : temperature;
        lastHeatGenerated = tag.getDouble("HeatGenerated");
        clientFormed = tag.getBoolean("Formed");
        clientRods = tag.getInt("Rods");
        clientHeight = tag.getInt("Height");
        manualStart = tag.getBoolean("ManualStart");
        if (tag.contains("ManualStopped")) manualStopped = tag.getBoolean("ManualStopped");
        if (tag.contains("LastRedstone")) lastRedstonePowered = tag.getBoolean("LastRedstone");
        glowRodYs = tag.getIntArray("GlowRods");
        glowColumn = tag.contains("GlowColumn") ? BlockPos.of(tag.getLong("GlowColumn")) : null;
        if (tag.contains("MeltdownTimer")) meltdownTimer = tag.getInt("MeltdownTimer");
        if (tag.contains("RodBlocks")) rodBlocks = tag.getInt("RodBlocks");
        if (tag.contains("StoredFuel")) storedFuel = tag.getLong("StoredFuel");
        if (tag.contains("FuelSlot")) fuelSlot.deserializeNBT(registries, tag.getCompound("FuelSlot"));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writeShared(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
