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

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import java.util.ArrayList;
import java.util.List;

/**
 * Controller of the 3x3xH reactor built around Create: New Age Reactor Rods ({@code create_new_age:reactor_rod}).
 *
 * <h2>Units: Create: New Age ˚T, 1 to 1 with the Engineer's Goggles</h2>
 * Every rod temperature shown anywhere (GUI gauges, per-rod rows, CRT, goggles, peak, thresholds) is the live
 * {@code ReactorRodBlockEntity.heat} value — exactly the number CNA's goggles show (26.0K ˚T = 26000 ˚T).
 * Thresholds follow CNA: a rod loses heat above 16000 x overheatingMultiplier and explodes above
 * {@code maxHeat()} = 26000 x overheatingMultiplier.
 *
 * <h2>Heat flow (every game tick, rod heat is never snapped to 0)</h2>
 * <ul>
 *   <li>Running: a fuelled CNA rod adds {@code ReactorRodHeat} (30) ˚T/tick by itself; control rods absorb
 *       insertion x that amount.</li>
 *   <li>Every rod hotter than the core gives 2 % of the difference per tick to the core (1 ˚T = 1/3 HU); the core
 *       sends it on through the floor heat ports, heat pipes, generators and radiators.</li>
 *   <li>STOP / SCRAM / redstone off / broken shell: the fuel is withdrawn (kept in the controller), so nothing heats
 *       the rods any more, and they cool down smoothly: 1.2 %/tick (min 3 ˚T) passive + the core heat exchanger.</li>
 *   <li>Safety: auto-SCRAM at 20000 ˚T; any rod heat above 25000 ˚T is vented, so CNA's 26000 ˚T explosion never
 *       triggers. 30 s at the vent cap while running (auto-SCRAM off) = controlled meltdown to corium.</li>
 *   <li>Corium (FissionCore or Create: New Age corium / solid corium) in the rod column is detected, shown as CORIUM
 *       and never counted as an active rod.</li>
 * </ul>
 */
public class ReactorBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider, MenuProvider, IHaveGoggleInformation {
    /** Max column tiers (rods / corium) listed. */
    public static final int MAX_RODS = ReactorMultiblockValidator.MAX_HEIGHT - 2;
    public static final int TIER_EMPTY = 0, TIER_ROD = 1, TIER_CORIUM = 2;
    /** ContainerData: 0..27 scalar telemetry, then per-tier temperature, Y level and state (bottom to top). */
    public static final int ROD_TEMP_BASE = 28;
    public static final int ROD_Y_BASE = ROD_TEMP_BASE + MAX_RODS;
    public static final int ROD_STATE_BASE = ROD_Y_BASE + MAX_RODS;
    public static final int DATA_COUNT = ROD_STATE_BASE + MAX_RODS;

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
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE; // core heat exchanger, ˚T
    private double rodTemperature;          // hottest live CNA rod, ˚T
    private int meltdownTimer;
    private double lastHeatGenerated;       // HU/s from the rods into the core
    private double heatToCoreAccumulator;
    private double heatOutAccumulator;
    private double lastHeatOut;
    private double portOutAccumulator;
    private double lastPortOut;      // HU/s leaving through the floor heat port(s)
    private double ventedThisSecond; // ˚T vented by the safety cap since the last thermal tick
    private boolean ventedLastSecond;
    private double peakTemperature;  // session peak of the hottest rod, ˚T (not saved)
    private int acceptorItems;       // fuel items waiting in the roof fuel acceptor(s)
    private long acceptorFuel;       // their worth in rod ticks
    /** Non-empty tiers of the rod column, bottom to top, with their state (rod / corium). */
    private List<BlockPos> tiers = List.of();
    private final int[] tierStates = new int[MAX_RODS];
    private final double[] rodTemps = new double[MAX_RODS];
    private final int[] rodLevels = new int[MAX_RODS];
    private int coriumCount;
    private int liveRods;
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
    private double clientMultiplier = 1.0;

    private ValidationResult structure;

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
            double m = multiplier();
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
                case 19 -> clamp(Math.round(warnThreshold()));
                case 20 -> Math.min(tiers.size(), MAX_RODS);
                case 21 -> modeId();
                case 22 -> redstonePowered ? 1 : 0;
                case 23 -> coriumCount;
                case 24 -> clamp(Math.round(ReactorPhysics.ROD_AUTO_SCRAM * m));
                case 25 -> clamp(Math.round(ReactorPhysics.ROD_CRITICAL * m));
                case 26 -> clamp(Math.round(ReactorPhysics.CNA_ROD_MAX_HEAT * m));
                case 27 -> clamp(Math.round(ReactorPhysics.ROD_VENT_CAP * m));
                default -> {
                    if (index >= ROD_TEMP_BASE && index < ROD_Y_BASE) {
                        int i = index - ROD_TEMP_BASE;
                        yield i < tiers.size() ? clamp(Math.round(rodTemps[i])) : 0;
                    }
                    if (index >= ROD_Y_BASE && index < ROD_STATE_BASE) {
                        int i = index - ROD_Y_BASE;
                        yield i < tiers.size() ? rodLevels[i] : 0;
                    }
                    if (index >= ROD_STATE_BASE && index < DATA_COUNT) {
                        int i = index - ROD_STATE_BASE;
                        yield i < tiers.size() ? tierStates[i] : 0;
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

    /** ContainerData is synced as a short. */
    private static int clamp(long v) {
        return (int) Math.max(-32000, Math.min(32000, v));
    }

    /** CNA overheating multiplier (server config; mirrored to clients through the update tag). */
    public double multiplier() {
        if (level != null && level.isClientSide) return clientMultiplier;
        return ReactorPhysics.cnaOverheatMultiplier();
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
                    autoScram, isFormed(), controlRodInsertion, lastWorkingRods, getRodCount(), getHeight(), meltdownTimer,
                    manualStart, isActivelyGenerating(), coriumCount);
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
        boolean now = !scram && isFormed() && liveRods > 0 && (manualStart || (redstonePowered && !manualStopped));
        if (now != running) {
            running = now;
            if (!now) {
                meltdownTimer = 0;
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
        return running && !scram && lastWorkingRods > 0;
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

    /**
     * Every tick, for every live CNA rod of the column: control-rod absorption, rod -> core heat exchange, passive
     * loss or smooth cooldown, safety vent below the CNA explosion; withdraws the fuel when not producing.
     * The live rod heat stays the source of truth (what the goggles show) and is never set to 0.
     */
    private void rodTick() {
        boolean produce = producing();
        double m = ReactorPhysics.cnaOverheatMultiplier();
        double ventCap = ReactorPhysics.ROD_VENT_CAP * m;
        double gen = ReactorPhysics.cnaRodHeatPerTick();
        double insertion = getEffectiveInsertion();
        double toCore = 0.0;
        long inRods = 0;
        int working = 0, rods = 0, corium = 0;
        double max = 0.0;
        boolean changedTiers = false;
        for (int i = 0; i < tiers.size() && i < MAX_RODS; i++) {
            if (tierStates[i] == TIER_CORIUM) {
                corium++;
                rodTemps[i] = 0.0;
                continue;
            }
            if (tierStates[i] == TIER_EMPTY) { // picked up again by the next revalidate()
                rodTemps[i] = 0.0;
                continue;
            }
            BlockPos pos = tiers.get(i);
            ReactorRodBlockEntity rod = rodAt(pos);
            if (rod == null) {
                if (level.isLoaded(pos)) { // the rod burnt to corium / was removed since the last scan
                    tierStates[i] = ReactorMultiblockValidator.isCorium(level.getBlockState(pos)) ? TIER_CORIUM : TIER_EMPTY;
                    if (tierStates[i] == TIER_CORIUM) corium++;
                    changedTiers = true;
                }
                rodTemps[i] = 0.0;
                continue;
            }
            rods++;
            double h = rod.heat;
            if (produce && rod.fuel > 0) h -= insertion * gen;        // control rods absorb neutrons
            if (h > temperature) {                                     // heat exchanger: rod -> core
                double q = ReactorPhysics.ROD_TO_CORE_TRANSFER * (h - temperature);
                h -= q;
                toCore += q * ReactorPhysics.ROD_HU_PER_T;
            }
            if (produce) h -= h * ReactorPhysics.ROD_PASSIVE_RUNNING;
            else h -= Math.max(ReactorPhysics.ROD_COOLDOWN_MIN, h * ReactorPhysics.ROD_COOLDOWN_RATE); // smooth cooldown
            if (h > ventCap) {                                         // safety vent: never reach 26000 x m
                ventedThisSecond += h - ventCap;
                h = ventCap;
            }
            h = Math.max(0.0, h);
            if ((float) h != rod.heat) {
                rod.heat = (float) h;
                rod.setChanged();
            }
            if (!produce && rod.fuel > 0) { // stopped: pull the fuel out so the rod stops heating
                storedFuel += rod.fuel;
                rod.fuel = 0;
                rod.setChanged();
            }
            inRods += rod.fuel;
            if (produce && rod.fuel > 0) working++;
            rodTemps[i] = h;
            max = Math.max(max, h);
        }
        if (toCore > 0) {
            temperature += toCore / getThermalCapacity();
            heatToCoreAccumulator += toCore;
        }
        rodFuel = inRods;
        lastWorkingRods = produce ? working : 0;
        rodTemperature = max;
        peakTemperature = Math.max(peakTemperature, max);
        if (changedTiers || corium != coriumCount || rods != liveRods) {
            coriumCount = corium;
            liveRods = rods;
            setChanged();
        }
        if (autoScram && running && max >= ReactorPhysics.ROD_AUTO_SCRAM * m) {
            tripScram();
        }
    }

    /** Running: top up rods below 1 min of fuel from the buffer, then from the GUI fuel slot. */
    private void feedRods() {
        for (int i = 0; i < tiers.size() && i < MAX_RODS; i++) {
            if (tierStates[i] != TIER_ROD) continue;
            ReactorRodBlockEntity rod = rodAt(tiers.get(i));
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

        lastHeatGenerated = heatToCoreAccumulator;
        heatToCoreAccumulator = 0.0;

        removeHeat(ReactorPhysics.REACTOR_PASSIVE_LOSS * (temperature - ReactorPhysics.AMBIENT_TEMPERATURE));
        ThermalNetwork.diffuse(level, worldPosition, this);
        lastHeatOut = heatOutAccumulator;
        heatOutAccumulator = 0;
        lastPortOut = portOutAccumulator;
        portOutAccumulator = 0;
        scanAcceptors(s);

        // safety vent: visible steam + meltdown timer while the rods sit at the vent cap
        ventedLastSecond = ventedThisSecond > 0.0;
        if (ventedLastSecond && level instanceof ServerLevel server) {
            BlockPos top = formed ? new BlockPos(worldPosition.getX(), s.max.getY(), worldPosition.getZ()) : worldPosition;
            server.sendParticles(ParticleTypes.LARGE_SMOKE, top.getX() + 0.5, top.getY() + 1.1, top.getZ() + 0.5, 6, 0.4, 0.2, 0.4, 0.02);
            server.sendParticles(ParticleTypes.CLOUD, top.getX() + 0.5, top.getY() + 1.1, top.getZ() + 0.5, 4, 0.4, 0.2, 0.4, 0.02);
        }
        ventedThisSecond = 0.0;
        if (running && ventedLastSecond) {
            meltdownTimer++;
            if (meltdownTimer >= ReactorPhysics.MELTDOWN_SECONDS) {
                meltdown();
                return;
            }
        } else {
            meltdownTimer = 0;
        }

        applyActiveState(producing() && lastWorkingRods > 0);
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
        if (level != null) applyActiveState(false);
        controlRodInsertion = 100;
        if (level != null) level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.0F, 0.5F);
        setChanged();
    }

    /** Controlled meltdown: every live rod becomes FissionCore corium (with its fuel); the shell survives. */
    private void meltdown() {
        level.playSound(null, worldPosition, SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.BLOCKS, 2.0F, 0.6F);
        BlockState corium = ModBlocks.CORIUM.get().defaultBlockState();
        for (int i = 0; i < tiers.size() && i < MAX_RODS; i++) {
            BlockPos p = tiers.get(i);
            if (level.isLoaded(p) && level.getBlockState(p).getBlock() instanceof ReactorRodBlock) {
                level.removeBlockEntity(p);
                level.setBlock(p, corium, 3);
                tierStates[i] = TIER_CORIUM;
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
        List<BlockPos> column;
        if (result.valid) {
            if (rodBlocks != result.fuelRods.size()) {
                rodBlocks = result.fuelRods.size();
                setChanged();
            }
            column = new ArrayList<>(result.fuelRods);
            column.addAll(result.corium);
            for (BlockPos port : result.heatPorts) {
                if (level.getBlockEntity(port) instanceof ReactorHeatPortBlockEntity hp) hp.link(worldPosition);
            }
        } else {
            column = scanColumn(worldPosition.relative(facing.getOpposite()));
        }
        updateTiers(result, column);
        return result;
    }

    /** Rebuilds the bottom-to-top list of rod / corium tiers (keeps live temperatures of unchanged rods). */
    private void updateTiers(ValidationResult result, List<BlockPos> column) {
        List<BlockPos> sorted = new ArrayList<>(column);
        sorted.sort(java.util.Comparator.comparingInt(BlockPos::getY));
        if (sorted.size() > MAX_RODS) sorted = sorted.subList(0, MAX_RODS);
        int floorY = result.valid ? result.min.getY() : (sorted.isEmpty() ? 0 : sorted.get(0).getY() - 1);
        int rods = 0, corium = 0;
        int[] states = new int[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            BlockState bs = level.getBlockState(sorted.get(i));
            states[i] = bs.getBlock() instanceof ReactorRodBlock ? TIER_ROD : ReactorMultiblockValidator.isCorium(bs) ? TIER_CORIUM : TIER_EMPTY;
            if (states[i] == TIER_ROD) rods++;
            if (states[i] == TIER_CORIUM) corium++;
        }
        boolean same = sorted.equals(tiers);
        for (int i = 0; same && i < states.length; i++) same = states[i] == tierStates[i];
        coriumCount = corium;
        liveRods = rods;
        if (same) return;
        tiers = List.copyOf(sorted);
        for (int i = 0; i < MAX_RODS; i++) {
            tierStates[i] = i < states.length ? states[i] : TIER_EMPTY;
            rodLevels[i] = i < sorted.size() ? sorted.get(i).getY() - floorY : 0;
            if (i >= sorted.size() || states[i] != TIER_ROD) rodTemps[i] = 0.0;
        }
        setChanged();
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

    /** Overheat warning (blink): CNA's own overheating zone, 16000 ˚T x overheatingMultiplier. */
    public double warnThreshold() {
        return ReactorPhysics.ROD_WARN * multiplier();
    }

    /** Called by a floor heat port when heat leaves through it. */
    public void onPortHeatTransferred(double heat) {
        onHeatTransferred(heat);
        if (heat < 0) portOutAccumulator -= heat;
    }

    /** Rods and corium in the column behind the controller even if the shell is incomplete (rods never run unattended). */
    private List<BlockPos> scanColumn(BlockPos center) {
        List<BlockPos> found = new ArrayList<>();
        for (int dir = -1; dir <= 1; dir += 2) {
            for (int i = (dir > 0 ? 0 : 1); i <= ReactorMultiblockValidator.MAX_HEIGHT; i++) {
                BlockPos p = center.above(dir * i);
                if (!level.isLoaded(p)) break;
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof ReactorRodBlock || ReactorMultiblockValidator.isCorium(s)) found.add(p);
                else if (!s.isAir()) break;
            }
        }
        return found;
    }

    private ReactorRodBlockEntity rodAt(BlockPos pos) {
        if (level == null || !level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof ReactorRodBlockEntity rod ? rod : null;
    }

    /** Controller removed: give the withheld fuel back to the rods, drop the rest as items with the slot content. */
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (BlockPos p : tiers) {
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
        tiers = List.of();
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

    /** Live Create: New Age rods in the column (corium is never counted). */
    public int getRodCount() {
        if (level != null && level.isClientSide) return clientRods;
        return liveRods;
    }

    public int getCoriumCount() {
        return coriumCount;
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

    /** Re-validates and reports the structure in chat (used by the control rod item feedback). */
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
        if (liveRods == 0) {
            player.displayClientMessage(Component.translatable("fissioncore.message.no_live_rods", coriumCount)
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        double restart = 0.9 * ReactorPhysics.ROD_AUTO_SCRAM * multiplier();
        if (scram && rodTemperature >= restart) {
            player.displayClientMessage(Component.translatable("fissioncore.message.scram_too_hot",
                    ReactorPhysics.fmtT(restart)).withStyle(ChatFormatting.GOLD), true);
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

    /** STOP: the fuel is withdrawn, rods cool down smoothly (their heat is NOT reset). */
    public void stop(Player player) {
        manualStart = false;
        manualStopped = redstonePowered; // STOP always wins, even with redstone still high
        updateRunning();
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
        return ReactorPhysics.controlInsertion(controlRodInsertion, 0, scram); // redstone starts/stops the reactor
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

    /** Hottest live CNA rod, ˚T (= goggles). */
    public double getRodTemperature() {
        return rodTemperature;
    }

    public double getHeatGenerated() {
        return lastHeatGenerated;
    }

    public int getComparatorLevel() {
        double f = rodTemperature / (ReactorPhysics.CNA_ROD_MAX_HEAT * multiplier());
        return (int) Math.max(0, Math.min(15, Math.round(f * 15)));
    }

    /** Colour of a rod temperature (˚T) for chat / goggles, same thresholds as the GUI. */
    public ChatFormatting tempColor(double t) {
        double m = multiplier();
        if (t >= ReactorPhysics.ROD_CRITICAL * m) return ChatFormatting.RED;
        if (t >= ReactorPhysics.ROD_WARN * m) return ChatFormatting.GOLD;
        if (t >= 0.65 * ReactorPhysics.CNA_ROD_MAX_HEAT * m) return ChatFormatting.YELLOW;
        return ChatFormatting.GREEN;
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
        ReactorPhysics.Zone zone = ReactorPhysics.rodZone(rodTemperature, multiplier());
        ChatFormatting color = tempColor(rodTemperature);
        MutableComponent line = Component.translatable("fissioncore.status.reactor",
                ReactorPhysics.fmtT(rodTemperature), ReactorPhysics.fmtT(temperature), getActiveRods(), getRodCount(),
                ReactorPhysics.fmt(getEffectiveInsertion() * 100), ReactorPhysics.fmt(lastHeatGenerated),
                ReactorPhysics.fmt(lastHeatOut)).withStyle(color);
        line.append(" ").append(Component.translatable(zone.key()).withStyle(color, ChatFormatting.BOLD));
        line.append(" ").append(Component.translatable(stateKey()).withStyle(ChatFormatting.WHITE));
        if (coriumCount > 0) line.append(" ").append(Component.translatable("fissioncore.status.corium", coriumCount)
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        if (!autoScram) line.append(" ").append(Component.translatable("fissioncore.status.auto_scram_off").withStyle(ChatFormatting.DARK_RED));
        if (meltdownTimer > 0) line.append(" ").append(Component.translatable("fissioncore.status.meltdown_timer",
                ReactorPhysics.MELTDOWN_SECONDS - meltdownTimer).withStyle(ChatFormatting.DARK_RED));
        return line;
    }

    // ---------------------------------------------------------------- Create goggles (client side, synced values)

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        String pad = "    ";
        double m = multiplier();
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.reactor").withStyle(ChatFormatting.WHITE)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.state",
                Component.translatable(stateKey()))).withStyle(running ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.rod_count",
                getRodCount())).withStyle(ChatFormatting.GRAY));
        if (coriumCount > 0) {
            tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.corium",
                    coriumCount)).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        }
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.rod_temp",
                ReactorPhysics.fmtT(rodTemperature), ReactorPhysics.fmtT(ReactorPhysics.CNA_ROD_MAX_HEAT * m)))
                .withStyle(tempColor(rodTemperature)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.core_temp",
                ReactorPhysics.fmtT(temperature))).withStyle(ChatFormatting.AQUA));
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

    // ---------------------------------------------------------------- IHeatNode (core heat exchanger)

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
        tag.putInt("Corium", coriumCount);
        tag.putInt("Height", getHeight());
        tag.putBoolean("ManualStart", manualStart);
        tag.putInt("ActiveRods", lastWorkingRods);
        tag.putInt("MeltdownTimer", meltdownTimer);
        tag.putDouble("Multiplier", multiplier());
        // Cherenkov glow: Y of every rod that is burning while the reactor generates
        if (level != null && !level.isClientSide && isActivelyGenerating()) {
            List<Integer> ys = new ArrayList<>();
            for (int i = 0; i < tiers.size() && i < MAX_RODS; i++) {
                if (tierStates[i] != TIER_ROD) continue;
                ReactorRodBlockEntity rod = rodAt(tiers.get(i));
                if (rod != null && rod.fuel > 0) ys.add(tiers.get(i).getY());
            }
            tag.putIntArray("GlowRods", ys.stream().mapToInt(Integer::intValue).toArray());
            if (!tiers.isEmpty()) tag.putLong("GlowColumn", tiers.get(0).asLong());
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
        rodTemperature = tag.getDouble("RodTemperature");
        lastHeatGenerated = tag.getDouble("HeatGenerated");
        clientFormed = tag.getBoolean("Formed");
        clientRods = tag.getInt("Rods");
        coriumCount = tag.getInt("Corium");
        clientHeight = tag.getInt("Height");
        if (tag.contains("ActiveRods")) lastWorkingRods = tag.getInt("ActiveRods");
        if (tag.contains("Multiplier")) clientMultiplier = tag.getDouble("Multiplier");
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
