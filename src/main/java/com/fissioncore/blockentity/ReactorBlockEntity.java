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
import com.fissioncore.multiblock.CoolantLoop;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import com.fissioncore.block.FissionReactorRodBlock;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import java.util.ArrayList;
import java.util.List;

/**
 * Controller of the 3x3xH reactor built around FissionCore's own reactor rods ({@code fissioncore:reactor_rod}).
 * Every rod temperature is read straight from {@link FissionReactorRodBlockEntity#getHeat()} - the value the goggles
 * on that rod print - and synced to the GUI as full 32-bit ints (two 16-bit ContainerData halves).
 *
 * <h2>Units: Create: New Age ˚T, 1 to 1 with the Engineer's Goggles</h2>
 * Every rod temperature shown anywhere (GUI gauges, per-rod rows, CRT, controller goggles, peak) is the live
 * {@link FissionReactorRodBlockEntity#getHeat()} of a {@code fissioncore:reactor_rod} - exactly what the Create goggles
 * print on that rod ("18800 / 26000 ˚T"). No scaling, no extra cache, full 32-bit sync.
 *
 * <h2>Heat flow (every game tick, rod heat is never snapped to 0)</h2>
 * <ul>
 *   <li>Running with fuel: each rod burns 1 fuel tick and gains 30 x (1 - insertion) ˚T; above 16000 ˚T it sheds 10 ˚T.</li>
 *   <li>Every rod hotter than the heat exchanger gives 0.25 % of the difference per tick to it (1 ˚T = 1/3 HU); the
 *       exchanger sends it on through the heat ports (roof, side walls or floor), heat pipes, generators and radiators.</li>
 *   <li>STOP / SCRAM / redstone off / no fuel / broken shell: no fission, rods cool down smoothly
 *       (1.2 %/tick, min 3 ˚T, + the exchanger). Fuel stays in the rods.</li>
 *   <li>Core = mean heat of the live rods (˚T); the exchanger temperature is shown separately.</li>
 *   <li>Safety: auto-SCRAM at 20000 ˚T. A rod held at 26000 ˚T for 20 s melts into corium (no explosion).</li>
 *   <li>Corium (FissionCore or Create: New Age corium / solid corium) in the rod column is detected, shown as CORIUM
 *       and never counted as an active rod.</li>
 * </ul>
 */
public class ReactorBlockEntity extends BlockEntity implements IHeatNode, IStatusProvider, MenuProvider, IHaveGoggleInformation {
    /** Max column tiers (rods / corium) listed. */
    /** Rods handled by the controller: 2 x 2 core, 4 per tier. */
    public static final int MAX_RODS = ReactorMultiblockValidator.RODS_PER_TIER * (ReactorMultiblockValidator.MAX_HEIGHT - 2);
    /** Rods listed in the GUI (synced as 32-bit values): the lowest 64 = 16 tiers of the 2 x 2 core. */
    public static final int MAX_LISTED = 64;
    public static final int TIER_EMPTY = 0, TIER_ROD = 1, TIER_CORIUM = 2;
    /** Logical ContainerData: 0..28 scalar telemetry, then per-tier temperature, Y level and state (bottom to top).
     *  Every logical value is sent as two 16-bit halves (physical slots 2i / 2i+1) so nothing is ever truncated. */
    public static final int ROD_TEMP_BASE = 33; // 29 coolant mB, 30 circulating, 31 vented mB/s, 32 pressure atm
    public static final int ROD_Y_BASE = ROD_TEMP_BASE + MAX_LISTED;
    public static final int ROD_STATE_BASE = ROD_Y_BASE + MAX_LISTED;
    public static final int DATA_COUNT = ROD_STATE_BASE + MAX_LISTED;

    private int controlRodInsertion = 100; // %, starts fully inserted (safe)
    private boolean running;               // derived every tick (see updateRunning), starts STOPPED
    private boolean manualStart;           // START button: runs even without redstone
    private boolean manualStopped;         // STOP button while redstone is high: stays off until the next rising edge
    private boolean lastRedstonePowered;
    private boolean redstonePowered;
    private BlockPos litMin, litMax;       // shell box whose glass is currently lit
    private long[] glowRods = new long[0];  // client: positions of burning rods (Cherenkov glow)
    private boolean scram;
    private boolean autoScram = true;
    private double temperature = ReactorPhysics.AMBIENT_TEMPERATURE; // core heat exchanger, ˚T
    private double rodTemperature;          // hottest live rod, ˚T (= its goggles)
    private double coreAverage;             // core = mean heat of the live rods, ˚T
    private int maxMeltdownTicks;           // longest time any rod has been sitting at 26000 ˚T
    private int meltdownTimer;
    private double lastHeatGenerated;       // HU/s from the rods into the core
    private double heatToCoreAccumulator;
    private double heatOutAccumulator;
    private double lastHeatOut;
    private double portOutAccumulator;
    private double lastPortOut;      // HU/s leaving through the heat port(s)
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
    private long storedFuel;         // fuel ticks buffered from the slot / roof acceptor (and old saves)
    private long rodFuel;            // fuel ticks currently inside the rods (last scan)
    private int syncTimer;
    private ItemStack legacyFuel = ItemStack.EMPTY;
    private int lastSyncHash;

    // ---- primary water coolant loop (PWR)
    private final FluidTank coolant = new FluidTank(ReactorPhysics.COOLANT_CAPACITY, fs -> fs.is(FluidTags.WATER)) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    /** Create pipes / pumps / buckets: water in, nothing out (the loop never drains through a pipe by accident). */
    private final IFluidHandler coolantInput = new IFluidHandler() {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) { return coolant.getFluid(); }
        @Override public int getTankCapacity(int tank) { return coolant.getCapacity(); }
        @Override public boolean isFluidValid(int tank, FluidStack stack) { return stack.is(FluidTags.WATER); }
        @Override public int fill(FluidStack resource, FluidAction action) { return coolant.fill(resource, action); }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int maxDrain, FluidAction action) { return FluidStack.EMPTY; }
    };
    private boolean circulating;      // running + water in the loop: pumps on, heat leaves through the open ports
    private int clientCoolant;
    private int submergedRods;        // rods currently waterlogged by the coolant (last sync)
    private double coolantDebt;
    private double lastCoolantLoss;   // mB/s vented as steam (net of condensation)
    private double lastCondensed;     // mB/s condensed back by radiators / waterlogged pipes / steam generators
    private int loopVentEnds, loopCondensers, loopPipes, loopGenerators;
    private int loopOpenEnds, loopConsumers;
    private double loopPipeTemp;
    private int lastLoopOpenEnds, lastLoopConsumers;
    private double lastLoopPipeTemp;
    /** Steam pressure of the primary loop, atm (0..5000; 5000 = pressure explosion). */
    private double pressureAtm;
    private boolean pressureRelieved;
    private boolean exploded;
    private int pressureWarnTimer;
    private int lastLoopPipes, lastLoopGenerators;

    // client-side mirror of the structure state (from the update tag)
    private boolean clientFormed;
    private int clientRods;
    private int clientHeight;
    private double clientMultiplier = 1.0;

    private ValidationResult structure;



    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int physical) {
            int v = logical(physical >> 1);
            return (physical & 1) == 0 ? (v & 0xFFFF) : (v >>> 16);
        }

        private int logical(int index) {
            double m = multiplier();
            return switch (index) {
                case 0 -> clamp(Math.round(coreAverage));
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
                case 20 -> Math.min(tiers.size(), MAX_LISTED);
                case 21 -> modeId();
                case 22 -> redstonePowered ? 1 : 0;
                case 23 -> coriumCount;
                case 24 -> clamp(Math.round(ReactorPhysics.ROD_AUTO_SCRAM * m));
                case 25 -> clamp(Math.round(ReactorPhysics.ROD_CRITICAL * m));
                case 26 -> clamp(Math.round(ReactorPhysics.ROD_MAX_HEAT * m));
                case 27 -> clamp(Math.round(ReactorPhysics.ROD_VENT_CAP * m));
                case 28 -> clamp(Math.round(temperature));
                case 29 -> getCoolantMb();
                case 30 -> circulating ? 1 : 0;
                case 31 -> clamp(Math.round(lastCoolantLoss));
                case 32 -> clamp(Math.round(pressureAtm));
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
            return DATA_COUNT * 2;
        }
    };

    public ReactorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REACTOR.get(), pos, state);
    }

    /** Full 32-bit value (ContainerData carries it as two 16-bit halves, see {@link #getData()}). */
    private static int clamp(long v) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, v));
    }

    /** Threshold scale (fixed 1.0 for native rods; mirrored to clients through the update tag). */
    public double multiplier() {
        if (level != null && level.isClientSide) return clientMultiplier;
        return ReactorPhysics.cnaOverheatMultiplier();
    }

    // ---------------------------------------------------------------- ticking

    public void serverTick() {
        if (level == null || level.isClientSide) return;
        if (structure == null) revalidate();
        dropLegacyFuel();
        updateRunning();
        updateCirculation();
        rodTick();
        if (ThermalNetwork.isThermalTick(level)) thermalTick();
        if (++syncTimer >= 10) {
            syncTimer = 0;
            int hash = java.util.Objects.hash((int) temperature, (int) rodTemperature, (int) coreAverage, (int) lastHeatGenerated, running, scram,
                    autoScram, isFormed(), controlRodInsertion, lastWorkingRods, getRodCount(), getHeight(), meltdownTimer,
                    manualStart, isActivelyGenerating(), coriumCount, getCoolantMb() / 100, circulating, submergedRods, (int) (pressureAtm / 20));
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
     * Every tick, for every live FissionCore rod of the column: fission heat (scaled by the control rods) and fuel burn
     * while running, self-loss above 16000 ˚T, rod -> core heat exchanger, smooth cooldown when not fissioning
     * (never snapped to 0), meltdown of a single rod into corium after 20 s at 26000 ˚T.
     * The value written with {@link FissionReactorRodBlockEntity#setHeat} is read back unchanged for the GUI.
     */
    private void rodTick() {
        boolean produce = producing();
        double insertion = getEffectiveInsertion();
        int powerPct = (int) Math.round((1.0 - insertion) * 100.0);
        long now = level.getGameTime();
        double toCore = 0.0, sum = 0.0;
        long inRods = 0;
        int working = 0, rods = 0, corium = 0, maxMelt = 0;
        double max = 0.0;
        boolean changedTiers = false;
        double transfer = coolantTransferFactor();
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
            FissionReactorRodBlockEntity rod = rodAt(pos);
            if (rod == null) {
                if (level.isLoaded(pos)) { // the rod melted / was removed since the last scan
                    tierStates[i] = ReactorMultiblockValidator.isCorium(level.getBlockState(pos)) ? TIER_CORIUM : TIER_EMPTY;
                    if (tierStates[i] == TIER_CORIUM) corium++;
                    changedTiers = true;
                }
                rodTemps[i] = 0.0;
                continue;
            }
            double h = rod.getHeat();
            boolean fission = produce && powerPct > 0 && rod.getFuel() > 0;
            if (fission) {
                rod.burnFuel(1);
                h += ReactorPhysics.ROD_HEAT_PER_TICK * (1.0 - insertion);
            }
            if (h > ReactorPhysics.ROD_WARN) h -= ReactorPhysics.ROD_SELF_LOSS;      // hot rods shed some heat
            if (h > temperature) {                                                  // rod -> primary water -> exchanger
                double q = ReactorPhysics.ROD_TO_CORE_TRANSFER * transfer * (h - temperature);
                h -= q;
                toCore += q * ReactorPhysics.ROD_HU_PER_T;
            }
            if (!fission) h -= rod.passiveCooldown(h); // slow, gradual cooldown (never snapped to 0)
            rod.setHeat(h);                                                         // clamped to 0..26000
            if (rod.getHeat() >= ReactorPhysics.ROD_MAX_HEAT) {
                rod.setMeltdownTicks(rod.getMeltdownTicks() + 1);
                ventedThisSecond += 1.0;
            } else if (rod.getMeltdownTicks() > 0) {
                rod.setMeltdownTicks(rod.getMeltdownTicks() - 2);                   // cooling below 26000 resets it
            }
            if (rod.getMeltdownTicks() >= ReactorPhysics.ROD_MELTDOWN_TICKS) {
                meltRod(i, pos);
                corium++;
                changedTiers = true;
                continue;
            }
            rod.drive(now, fission ? powerPct : 0);
            rods++;
            inRods += rod.getFuel();
            if (fission) working++;
            double t = rod.getHeat();
            rodTemps[i] = t;
            sum += t;
            max = Math.max(max, t);
            maxMelt = Math.max(maxMelt, rod.getMeltdownTicks());
        }
        if (toCore > 0) {
            temperature += toCore / getThermalCapacity();
            heatToCoreAccumulator += toCore;
        }
        rodFuel = inRods;
        lastWorkingRods = produce ? working : 0;
        rodTemperature = max;
        coreAverage = rods > 0 ? sum / rods : 0.0;
        maxMeltdownTicks = maxMelt;
        meltdownTimer = maxMelt > 0 ? Math.min(ReactorPhysics.MELTDOWN_SECONDS - 1, maxMelt / 20) + 1 : 0;
        peakTemperature = Math.max(peakTemperature, max);
        if (changedTiers || corium != coriumCount || rods != liveRods) {
            coriumCount = corium;
            liveRods = rods;
            setChanged();
        }
        if (autoScram && running && max >= ReactorPhysics.ROD_AUTO_SCRAM) {
            tripScram();
        }
    }

    /** One rod sat at 26000 ˚T for 20 s: it (and its fuel) becomes FissionCore corium. No explosion. */
    private void meltRod(int i, BlockPos p) {
        level.removeBlockEntity(p);
        level.setBlock(p, ModBlocks.CORIUM.get().defaultBlockState(), 3);
        tierStates[i] = TIER_CORIUM;
        rodTemps[i] = 0.0;
        level.playSound(null, p, SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.BLOCKS, 2.0F, 0.6F);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LAVA, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.05);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 0.8, p.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0.02);
        }
        setChanged();
    }

    /** Running: top up rods below 1 min of fuel from the buffer, then the GUI fuel slot, then the roof fuel acceptor(s). */
    private void feedRods() {
        for (int i = 0; i < tiers.size() && i < MAX_RODS; i++) {
            if (tierStates[i] != TIER_ROD) continue;
            FissionReactorRodBlockEntity rod = rodAt(tiers.get(i));
            if (rod == null || rod.getFuel() >= ReactorFuel.FEED_THRESHOLD) continue;
            int want = ReactorFuel.FEED_TARGET - rod.getFuel();
            if (storedFuel < want) pullFromAcceptors(); // fuel comes ONLY from the fuel loader(s)
            int give = (int) Math.min(want, storedFuel);
            if (give <= 0) continue;
            storedFuel -= rod.addFuel(give);
        }
    }



    /** Takes one fuel item (nuclear fuel, fuel-tagged item, radioactive thorium) out of a roof FissionCore fuel loader. */
    private boolean pullFromAcceptors() {
        if (structure == null || !structure.valid) return false;
        for (BlockPos p : structure.fuelAcceptors) {
            if (!level.isLoaded(p)) continue;
            if (!(level.getBlockEntity(p) instanceof ReactorFuelLoaderBlockEntity loader)) continue;
            int value = loader.takeOneFuel();
            if (value <= 0) continue;
            storedFuel += value;
            setChanged();
            return true;
        }
        return false;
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
        if (formed) coolantTick();
        scanAcceptors(s);

        // a rod at 26000 ˚T: heavy smoke above the reactor while its meltdown countdown runs
        ventedLastSecond = ventedThisSecond > 0.0;
        if (ventedLastSecond && level instanceof ServerLevel server) {
            BlockPos top = formed ? new BlockPos(worldPosition.getX(), s.max.getY(), worldPosition.getZ()) : worldPosition;
            server.sendParticles(ParticleTypes.LARGE_SMOKE, top.getX() + 0.5, top.getY() + 1.1, top.getZ() + 0.5, 6, 0.4, 0.2, 0.4, 0.02);
            server.sendParticles(ParticleTypes.CLOUD, top.getX() + 0.5, top.getY() + 1.1, top.getZ() + 0.5, 4, 0.4, 0.2, 0.4, 0.02);
        }
        ventedThisSecond = 0.0;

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

    // ---------------------------------------------------------------- multiblock

    /** Re-scans the multiblock now, links the heat ports (roof, side walls, floor) and remembers the rod column behind the controller. */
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
        sorted.sort(java.util.Comparator.<BlockPos>comparingInt(p -> p.getY()).thenComparingInt(p -> p.getZ()).thenComparingInt(p -> p.getX()));
        if (sorted.size() > MAX_RODS) sorted = sorted.subList(0, MAX_RODS);
        int floorY = result.valid ? result.min.getY() : (sorted.isEmpty() ? 0 : sorted.get(0).getY() - 1);
        int rods = 0, corium = 0;
        int[] states = new int[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            BlockState bs = level.getBlockState(sorted.get(i));
            states[i] = bs.getBlock() instanceof FissionReactorRodBlock ? TIER_ROD : ReactorMultiblockValidator.isCorium(bs) ? TIER_CORIUM : TIER_EMPTY;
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

    /** Fuel waiting in the FissionCore fuel loader(s) of the roof. */
    private void scanAcceptors(ValidationResult s) {
        int items = 0;
        long fuel = 0;
        if (s != null && s.valid) {
            for (BlockPos p : s.fuelAcceptors) {
                if (!level.isLoaded(p)) continue;
                if (level.getBlockEntity(p) instanceof ReactorFuelLoaderBlockEntity loader) {
                    items += loader.totalItems();
                    fuel += loader.totalFuelTicks();
                }
            }
        }
        acceptorItems = items;
        acceptorFuel = fuel;
    }

    // ---------------------------------------------------------------- primary water coolant (PWR)

    /** Circulation = reactor producing AND water in the loop. Stopping it clears the flow / steam of every port network at once. */
    private void updateCirculation() {
        boolean now = producing() && getCoolantMb() > 0;
        if (now == circulating) return;
        circulating = now;
        if (!now && structure != null) {
            for (BlockPos port : structure.heatPorts) {
                if (level.isLoaded(port) && level.getBlockEntity(port) instanceof ReactorHeatPortBlockEntity hp) hp.haltFlow();
            }
        }
        setChanged();
        BlockState st = getBlockState();
        level.sendBlockUpdated(worldPosition, st, st, 3);
    }

    /** Rod -> water heat transfer: 10 % dry / no flow, up to 100 % with a well filled circulating loop. */
    public double coolantTransferFactor() {
        if (!circulating) return ReactorPhysics.COOLANT_DRY_TRANSFER;
        double fill = Math.min(1.0, getCoolantMb() / (double) ReactorPhysics.COOLANT_FULL_FLOW);
        return ReactorPhysics.COOLANT_DRY_TRANSFER + (1.0 - ReactorPhysics.COOLANT_DRY_TRANSFER) * fill;
    }

    /**
     * Steam pressure (once per second). Running with water and boiling (>= 100 ˚T): without a steam escape (no circulating
     * port, no pipes, or pipes that end nowhere: no open end, no formed steam generator, no radiator) the pressure climbs
     * with rod power and heat, up to 5000 atm = explosion (power 15 = 5 creepers). With an escape the pressure settles at a
     * safe working level (~200..1500 atm, higher when undersized). Off or cool: bleeds down to 0.
     */
    private void pressureTick() {
        if (exploded) return;
        boolean boiling = producing() && getCoolantMb() > 0 && (rodTemperature >= ReactorPhysics.BOILING_POINT
                || temperature >= ReactorPhysics.BOILING_POINT || lastLoopPipeTemp >= ReactorPhysics.BOILING_POINT);
        if (!boiling) {
            pressureRelieved = true;
            pressureAtm = Math.max(0.0, pressureAtm - ReactorPhysics.PRESSURE_BLEED);
            return;
        }
        int rods = Math.max(1, liveRods);
        double power = Math.max(0.0, Math.min(1.0, lastWorkingRods / (double) rods)) * Math.max(0.05, 1.0 - getEffectiveInsertion());
        double heatK = Math.max(0.25, Math.min(1.5, rodTemperature / 1000.0));
        boolean escape = circulating && lastLoopPipes > 0 && (lastLoopOpenEnds > 0 || lastLoopConsumers > 0);
        pressureRelieved = escape;
        if (!escape) {
            pressureAtm += ReactorPhysics.PRESSURE_RISE_BASE * Math.max(0.15, power) * heatK;
        } else {
            double target = ReactorPhysics.PRESSURE_RELIEVED_FULL * Math.max(0.1, power) * heatK;
            if (lastLoopConsumers == 0) target *= 1.3; // relieved only by open ends
            target = Math.min(3500.0, target);
            pressureAtm += (target - pressureAtm) * 0.2;
        }
        pressureAtm = Math.max(0.0, Math.min(ReactorPhysics.PRESSURE_MAX, pressureAtm));
        if (pressureAtm >= ReactorPhysics.PRESSURE_WARN && level instanceof ServerLevel server) {
            if (++pressureWarnTimer >= 2) {
                pressureWarnTimer = 0;
                level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 1.5F, 0.5F);
            }
            server.sendParticles(ParticleTypes.SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, 4, 0.4, 0.2, 0.4, 0.01);
        }
        if (pressureAtm >= ReactorPhysics.PRESSURE_MAX) explodeFromPressure();
    }

    /** 5000 atm: catastrophic pressure explosion, power 15.0 (5 creepers), centred on the core. */
    private void explodeFromPressure() {
        exploded = true;
        pressureAtm = 0.0;
        running = false;
        manualStart = false;
        circulating = false;
        BlockPos core = worldPosition;
        if (structure != null && structure.valid) {
            core = new BlockPos((structure.min.getX() + structure.max.getX()) / 2, (structure.min.getY() + structure.max.getY()) / 2,
                    (structure.min.getZ() + structure.max.getZ()) / 2);
        } else if (getBlockState().getBlock() instanceof ReactorBlock) {
            core = worldPosition.relative(getBlockState().getValue(ReactorBlock.FACING).getOpposite());
        }
        double x = core.getX() + 0.5, y = core.getY() + 0.5, z = core.getZ() + 0.5;
        structure = null;
        exploded = false; // a controller that survives can pressurise again
        level.explode(null, x, y, z, ReactorPhysics.PRESSURE_EXPLOSION_POWER, true, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
    }

    public int getPressureAtm() {
        return (int) Math.round(pressureAtm);
    }

    /** Called by every circulating heat port once per thermal tick with what its loop sweep found. */
    public void reportLoop(CoolantLoop.Scan scan) {
        loopVentEnds += scan.ventingEnds();
        loopCondensers += scan.condensers() + scan.generators(); // a steam generator condenses primary steam back to water
        loopPipes += scan.pipes();
        loopGenerators += scan.generators();
        loopOpenEnds += scan.openEnds();
        loopConsumers += scan.consumers();
        loopPipeTemp = Math.max(loopPipeTemp, scan.maxPipeTemp());
    }

    /** Steam vented at open pipe ends costs water; radiators / waterlogged pipes / steam generators condense it back. */
    private void coolantTick() {
        if (circulating) {
            // open steaming pipe ends blow steam out: rapid boil-off, faster the hotter the loop
            double hot = Math.max(0.0, Math.min(1.0, (Math.max(loopPipeTemp, temperature) - ReactorPhysics.BOILING_POINT) / 900.0));
            double vent = loopVentEnds * (ReactorPhysics.COOLANT_VENT_LOSS
                    + (ReactorPhysics.COOLANT_VENT_LOSS_HOT - ReactorPhysics.COOLANT_VENT_LOSS) * hot);
            double back = Math.min(vent, ReactorPhysics.COOLANT_CONDENSER_RETURN * loopCondensers);
            lastCoolantLoss = vent - back;
            lastCondensed = back;
            coolantDebt += lastCoolantLoss;
            int drain = (int) coolantDebt;
            if (drain > 0) {
                coolant.drain(drain, IFluidHandler.FluidAction.EXECUTE);
                coolantDebt -= drain;
            }
        } else {
            lastCoolantLoss = 0.0;
            lastCondensed = 0.0;
        }
        lastLoopPipes = loopPipes;
        lastLoopGenerators = loopGenerators;
        lastLoopOpenEnds = loopOpenEnds;
        lastLoopConsumers = loopConsumers;
        lastLoopPipeTemp = loopPipeTemp;
        loopVentEnds = loopCondensers = loopPipes = loopGenerators = loopOpenEnds = loopConsumers = 0;
        loopPipeTemp = 0.0;
        pressureTick();
        syncSubmergedRods();
    }

    /**
     * The rods stand in primary water: while the tank holds water every rod of the formed core is waterlogged (visible
     * through the reactor glass); when it boils dry they fall dry. Water a player pours on a dry rod is taken into the tank,
     * water scooped off a rod with a bucket is taken out of it (no free water either way).
     */
    private void syncSubmergedRods() {
        if (!isFormed()) return;
        int submerged = 0;
        for (int i = 0; i < tiers.size() && i < MAX_RODS; i++) {
            if (tierStates[i] != TIER_ROD) continue;
            BlockPos p = tiers.get(i);
            if (!level.isLoaded(p)) continue;
            BlockState rs = level.getBlockState(p);
            if (!rs.hasProperty(BlockStateProperties.WATERLOGGED)) continue;
            boolean wet = rs.getValue(BlockStateProperties.WATERLOGGED);
            FissionReactorRodBlockEntity rod = rodAt(p);
            boolean managed = rod != null && rod.isCoolantManaged();
            if (getCoolantMb() > 0) {
                if (!wet) {
                    if (managed) coolant.drain(ReactorPhysics.COOLANT_PER_ROD, IFluidHandler.FluidAction.EXECUTE); // scooped off
                    if (getCoolantMb() > 0) {
                        level.setBlock(p, rs.setValue(BlockStateProperties.WATERLOGGED, true), 3);
                        wet = true;
                    }
                } else if (!managed) {
                    coolant.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, ReactorPhysics.COOLANT_PER_ROD),
                            IFluidHandler.FluidAction.EXECUTE);                                  // poured in by hand
                }
            } else if (wet) {
                if (managed) {                                                                   // boiled dry
                    level.setBlock(p, rs.setValue(BlockStateProperties.WATERLOGGED, false), 3);
                    wet = false;
                } else {                                                                         // poured in by hand
                    coolant.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, ReactorPhysics.COOLANT_PER_ROD),
                            IFluidHandler.FluidAction.EXECUTE);
                }
            }
            if (rod != null) rod.setCoolantManaged(wet);
            if (wet) submerged++;
        }
        submergedRods = submerged;
    }

    /** Bucket / manual fill; returns the mB accepted. */
    public int fillCoolant(int mb) {
        int added = coolant.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, mb), IFluidHandler.FluidAction.EXECUTE);
        if (added > 0) {
            setChanged();
            BlockState st = getBlockState();
            level.sendBlockUpdated(worldPosition, st, st, 3);
        }
        return added;
    }

    public IFluidHandler getCoolantInput() {
        return coolantInput;
    }

    public int getCoolantMb() {
        if (level != null && level.isClientSide) return clientCoolant;
        return coolant.getFluidAmount();
    }

    public boolean isCirculating() {
        return circulating;
    }

    public int getSubmergedRods() {
        return submergedRods;
    }

    public double getLastCoolantLoss() {
        return lastCoolantLoss;
    }

    /** Overheat warning (blink): 16000 ˚T. */
    public double warnThreshold() {
        return ReactorPhysics.ROD_WARN * multiplier();
    }

    /** Called by a heat port when heat leaves through it. */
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
                if (s.getBlock() instanceof FissionReactorRodBlock || ReactorMultiblockValidator.isCorium(s)) found.add(p);
                else if (!s.isAir() && !ReactorMultiblockValidator.isWater(s)) break;
            }
        }
        return found;
    }

    private FissionReactorRodBlockEntity rodAt(BlockPos pos) {
        if (level == null || !level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof FissionReactorRodBlockEntity rod ? rod : null;
    }

    /** Controller removed: give the withheld fuel back to the rods, drop the rest as items with the slot content. */
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (BlockPos p : tiers) {
            FissionReactorRodBlockEntity rod = rodAt(p);
            if (rod == null || storedFuel <= 0) continue;
            storedFuel -= rod.addFuel((int) Math.min(Integer.MAX_VALUE, storedFuel));
        }
        while (storedFuel >= ReactorFuel.NUCLEAR_FUEL_VALUE) {
            storedFuel -= ReactorFuel.NUCLEAR_FUEL_VALUE;
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                    ReactorFuel.nuclearFuelStack());
        }
        storedFuel = 0;
        if (!legacyFuel.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, legacyFuel.copy());
            legacyFuel = ItemStack.EMPTY;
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
        long total = rodFuel + storedFuel;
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
        if (getCoolantMb() <= 0) player.displayClientMessage(Component.translatable("fissioncore.message.no_coolant_start")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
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

    /** v0.3.3: the controller has no fuel slot any more; a leftover item from an old save is dropped once. */
    private void dropLegacyFuel() {
        if (legacyFuel.isEmpty() || level == null || level.isClientSide) return;
        Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, legacyFuel.copy());
        legacyFuel = ItemStack.EMPTY;
        setChanged();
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

    /** Client: packed positions of the rods that burn right now. */
    public long[] getGlowRods() {
        return glowRods;
    }



    /** Core = mean heat of the live rods, ˚T. */
    public double getCoreAverage() {
        return coreAverage;
    }

    /** Hottest live rod, ˚T (= its goggles). */
    public double getRodTemperature() {
        return rodTemperature;
    }

    public double getHeatGenerated() {
        return lastHeatGenerated;
    }

    public int getComparatorLevel() {
        double f = rodTemperature / (ReactorPhysics.ROD_MAX_HEAT * multiplier());
        return (int) Math.max(0, Math.min(15, Math.round(f * 15)));
    }

    /** Colour of a rod temperature (˚T) for chat / goggles, same thresholds as the GUI. */
    public ChatFormatting tempColor(double t) {
        double m = multiplier();
        if (t >= ReactorPhysics.ROD_CRITICAL * m) return ChatFormatting.RED;
        if (t >= ReactorPhysics.ROD_WARN * m) return ChatFormatting.GOLD;
        if (t >= 0.65 * ReactorPhysics.ROD_MAX_HEAT * m) return ChatFormatting.YELLOW;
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
                ReactorPhysics.fmtT(rodTemperature), ReactorPhysics.fmtT(coreAverage), getActiveRods(), getRodCount(),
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
                ReactorPhysics.fmtT(rodTemperature), ReactorPhysics.fmtT(ReactorPhysics.ROD_MAX_HEAT * m)))
                .withStyle(tempColor(rodTemperature)));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.core_temp",
                ReactorPhysics.fmtT(coreAverage))).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.exchanger",
                ReactorPhysics.fmtT(temperature))).withStyle(ChatFormatting.DARK_AQUA));
        int cmb = getCoolantMb();
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.coolant", cmb,
                ReactorPhysics.COOLANT_CAPACITY, cmb * 100 / ReactorPhysics.COOLANT_CAPACITY))
                .withStyle(cmb <= 0 ? ChatFormatting.RED : cmb < ReactorPhysics.COOLANT_FULL_FLOW ? ChatFormatting.GOLD : ChatFormatting.BLUE));
        tooltip.add(Component.literal(pad).append(Component.translatable(circulating ? "fissioncore.goggles.circulation_on"
                : "fissioncore.goggles.circulation_off")).withStyle(circulating ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        if (submergedRods > 0) tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.submerged",
                submergedRods, getRodCount())).withStyle(ChatFormatting.DARK_AQUA));
        int patm = getPressureAtm();
        tooltip.add(Component.literal(pad).append(Component.translatable("fissioncore.goggles.pressure", patm,
                (int) ReactorPhysics.PRESSURE_MAX)).withStyle(patm >= ReactorPhysics.PRESSURE_WARN ? ChatFormatting.RED
                : patm >= 2500 ? ChatFormatting.GOLD : ChatFormatting.AQUA));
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
        tag.putDouble("Pressure", pressureAtm);
        tag.putBoolean("ManualStopped", manualStopped);
        tag.putBoolean("LastRedstone", lastRedstonePowered);

        tag.put("Coolant", coolant.writeToNBT(registries, new CompoundTag()));
        tag.putDouble("CoolantDebt", coolantDebt);
    }

    private void writeShared(CompoundTag tag) {
        tag.putInt("ControlRods", controlRodInsertion);
        tag.putBoolean("Running", running);
        tag.putBoolean("Scram", scram);
        tag.putBoolean("AutoScram", autoScram);
        tag.putDouble("Temperature", temperature);
        tag.putDouble("RodTemperature", rodTemperature);
        tag.putDouble("CoreAverage", coreAverage);
        tag.putDouble("HeatGenerated", lastHeatGenerated);
        tag.putBoolean("Formed", isFormed());
        tag.putInt("Rods", getRodCount());
        tag.putInt("Corium", coriumCount);
        tag.putInt("Height", getHeight());
        tag.putBoolean("ManualStart", manualStart);
        tag.putInt("ActiveRods", lastWorkingRods);
        tag.putInt("MeltdownTimer", meltdownTimer);
        tag.putDouble("Multiplier", multiplier());
        tag.putInt("CoolantMb", getCoolantMb());
        tag.putBoolean("Circulating", circulating);
        tag.putInt("Submerged", submergedRods);
        tag.putDouble("Pressure", pressureAtm);
        // Cherenkov glow: position of every rod that is burning while the reactor generates
        List<Long> glow = new ArrayList<>();
        if (level != null && !level.isClientSide && isActivelyGenerating()) {
            for (int i = 0; i < tiers.size() && i < MAX_RODS; i++) {
                if (tierStates[i] != TIER_ROD) continue;
                FissionReactorRodBlockEntity rod = rodAt(tiers.get(i));
                if (rod != null && rod.getPowerPercent() > 0) glow.add(tiers.get(i).asLong());
            }
        }
        tag.putLongArray("GlowRodPositions", glow.stream().mapToLong(Long::longValue).toArray());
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
        coreAverage = tag.getDouble("CoreAverage");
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
        glowRods = tag.getLongArray("GlowRodPositions");
        if (tag.contains("MeltdownTimer")) meltdownTimer = tag.getInt("MeltdownTimer");
        if (tag.contains("RodBlocks")) rodBlocks = tag.getInt("RodBlocks");
        if (tag.contains("StoredFuel")) storedFuel = tag.getLong("StoredFuel");
        if (tag.contains("Pressure")) pressureAtm = tag.getDouble("Pressure");
        if (tag.contains("FuelSlot")) {
            ItemStackHandler legacy = new ItemStackHandler(1);
            legacy.deserializeNBT(registries, tag.getCompound("FuelSlot"));
            legacyFuel = legacy.getStackInSlot(0).copy();
        }
        if (tag.contains("Coolant")) coolant.readFromNBT(registries, tag.getCompound("Coolant"));
        if (tag.contains("CoolantDebt")) coolantDebt = tag.getDouble("CoolantDebt");
        clientCoolant = tag.getInt("CoolantMb");
        circulating = tag.getBoolean("Circulating");
        submergedRods = tag.getInt("Submerged");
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
