package igentuman.nc.block_entity.fission;

import igentuman.nc.handler.energy.ElectricalAccess;
import igentuman.nc.block_entity.MultiblockControllerBE;
import igentuman.nc.block_entity.OutputLevelSource;
import igentuman.nc.block_entity.RedstoneModeController;
import igentuman.nc.config.Multiblocks;
import igentuman.nc.handler.fluid.FluidStackHandler;
import igentuman.nc.handler.sided.FluidCapabilityHandler;
import igentuman.nc.multiblock.MultiblockHandler;
import igentuman.nc.multiblock.fission.ActiveCoolant;
import igentuman.nc.multiblock.fission.FissionReactorLogic;
import igentuman.nc.multiblock.fission.FissionReactorCache;
import igentuman.nc.setup.NCSounds;
import igentuman.nc.util.BoilingBuffer;
import igentuman.nc.util.HeatBuffer;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.util.NBTField;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/** Controller block entity for the fission reactor; runs the reaction each tick and manages heat, energy/steam, and redstone modes. */
public class FissionReactorControllerBE extends MultiblockControllerBE implements RedstoneModeController, OutputLevelSource {

    private static final int TOGGLE_ARM_TICKS = 200;
    private static final int TOGGLE_IDLE_TICKS = 2000;
    private boolean validatorsReady = false;
    private boolean redstoneActivated = true;
    private double moderationFactor = 1.0;

    @NBTField(syncToClient = true)
    public final HeatBuffer heatBuffer = new HeatBuffer();
    @NBTField(syncToClient = true)
    public final BoilingBuffer boilingBuffer = new BoilingBuffer();
    @NBTField(syncToClient = true) public int energyPerTick;
    @NBTField(syncToClient = true) public int reactivity;
    @NBTField(syncToClient = true) public int steamPerTick;
    @NBTField(syncToClient = true) public int fuelCells;
    @NBTField(syncToClient = true) public int heatSinks;
    @NBTField(syncToClient = true) public int moderators;
    @NBTField(syncToClient = true) public int moderationLevel;
    @NBTField(syncToClient = true) public int irradiatorLines;
    @NBTField(syncToClient = true) public boolean steamMode;
    @NBTField(syncToClient = true) public int toggleTimer = TOGGLE_IDLE_TICKS;
    @NBTField public long aabbMinPacked;
    @NBTField public long aabbMaxPacked;

    public FissionReactorControllerBE(BlockPos pos, BlockState state, String name) {
        super(ModEntries.get(name).blockEntity().get(), pos, state, name);
    }

    public HeatBuffer heatBuffer() {
        return heatBuffer;
    }

    public void updateHeatDisplay(HeatBuffer source) {
        if (heatBuffer.capacity == source.capacity && heatBuffer.currentHeat == source.currentHeat
                && heatBuffer.heatPerTick == source.heatPerTick && heatBuffer.cooldownPerTick == source.cooldownPerTick) {
            return;
        }
        heatBuffer.capacity = source.capacity;
        heatBuffer.currentHeat = source.currentHeat;
        heatBuffer.heatPerTick = source.heatPerTick;
        heatBuffer.cooldownPerTick = source.cooldownPerTick;
        markDirty();
    }

    public boolean isRedstoneActivated() {
        return redstoneActivated;
    }

    @Nullable
    private FissionReactorLogic reaction() {
        return mbInstance != null && mbInstance.logic instanceof FissionReactorLogic logic ? logic : null;
    }

    public boolean isSteamMode() {
        return steamMode;
    }

    @Nullable
    public FluidStackHandler fluidTanks() {
        FluidCapabilityHandler fh = contentHandler.getFluidHandler();
        return fh != null ? fh.getInternalHandler() : null;
    }

    /** Player request (from GUI button) to switch energy/steam mode after the arming delay. */
    public void requestToggleMode() {
        if (!Multiblocks.fissionSupportsBoiling) return;
        if (toggleTimer >= TOGGLE_IDLE_TICKS) {
            toggleTimer = TOGGLE_ARM_TICKS;
            markDirty();
        }
    }

    public BoilingBuffer boilingBuffer() {
        return boilingBuffer;
    }

    /** Restricts each tank to its intended fluid so coolant routed through a port lands in the
     *  matching active tank and the boiling tank only accepts boilable coolants. */
    private void ensureTankValidators() {
        if (validatorsReady) return;
        FluidCapabilityHandler fh = contentHandler.getFluidHandler();
        if (fh == null) return;
        FluidStackHandler internal = fh.getInternalHandler();
        Fluid water = ModEntries.fluidOf("water");
        Fluid helium = ModEntries.fluidOf("helium");
        internal.setTankValidator(ActiveCoolant.BOILING_INPUT_TANK,
                fs -> fs.getFluid() == water || (helium != null && fs.getFluid() == helium));
        for (ActiveCoolant c : ActiveCoolant.VALUES) {
            Fluid f = ModEntries.fluidOf(c.coolant);
            internal.setTankValidator(c.tankIndex(), fs -> f != null && fs.getFluid() == f);
        }
        validatorsReady = true;
    }

    @Override
    public void clientTick() {
        super.clientTick();
        if (formed && (energyPerTick > 0 || steamPerTick > 0) && reactivity > 0) {
            playSound(NCSounds.FISSION_REACTOR.get(), 0.2f);
            spawnParticles();
        } else {
            stopSound();
        }
    }

    private void spawnParticles() {
        if (level == null || aabbMinPacked == 0 || aabbMaxPacked == 0) return;
        if (level.getGameTime() % (level.random.nextInt(5) + 1) != 0) return;
        BlockPos min = BlockPos.of(aabbMinPacked);
        BlockPos max = BlockPos.of(aabbMaxPacked);
        int interiorMinX = min.getX() + 1, interiorMinY = min.getY() + 1, interiorMinZ = min.getZ() + 1;
        int interiorMaxX = max.getX() - 1, interiorMaxY = max.getY() - 1, interiorMaxZ = max.getZ() - 1;
        int excludeMinX = min.getX() + 2, excludeMinY = min.getY() + 2, excludeMinZ = min.getZ() + 2;
        int excludeMaxX = max.getX() - 2, excludeMaxY = max.getY() - 2, excludeMaxZ = max.getZ() - 2;
        AABB excludeArea = new AABB(excludeMinX, excludeMinY, excludeMinZ, excludeMaxX, excludeMaxY, excludeMaxZ);
        int width = max.getX() - min.getX() + 1;
        int height = max.getY() - min.getY() + 1;
        int depth = max.getZ() - min.getZ() + 1;
        for (BlockPos pos : BlockPos.randomBetweenClosed(level.random, width + height + depth,
                interiorMinX, interiorMinY, interiorMinZ, interiorMaxX, interiorMaxY, interiorMaxZ)) {
            if (excludeArea.contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) continue;
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, true,
                    pos.getX() + level.random.nextFloat(),
                    pos.getY() + level.random.nextFloat(),
                    pos.getZ() + level.random.nextFloat(),
                    0, -0.05f, 0);
        }
    }

    @Override
    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel)) return;
        ensureTankValidators();
        tickMultiblock(serverLevel);
        boolean newFormed = mbInstance != null && mbInstance.formed;
        if (formed != newFormed) {
            formed = newFormed;
            wasChanged = true;
        }
        tickToggle();
        if (formed && mbInstance.cache instanceof FissionReactorCache fc) {
            updateStats(fc);
        } else {
            clearStats();
            FissionReactorLogic reaction = reaction();
            if (reaction != null) reaction.idle(this);
        }
        if (wasChanged) {
            assert getLevel() != null;
            getLevel().sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            wasChanged = false;
        }
    }

    /** Counts down the arming timer; flips mode at zero, then parks the timer at idle. Mirrors the
     *  legacy 200-tick arm / 2000-tick idle behaviour. */
    private void tickToggle() {
        if (toggleTimer >= TOGGLE_IDLE_TICKS) return;
        toggleTimer--;
        wasChanged = true;
        if (toggleTimer < 1) {
            toggleTimer = TOGGLE_IDLE_TICKS;
            steamMode = !steamMode;
            invalidateStructureCaps();
        }
    }

    /** Energy capability is withheld in steam mode; refresh the controller and every structure
     *  member (ports) so connected machines re-resolve the capability. */
    private void invalidateStructureCaps() {
        if (!(level instanceof ServerLevel serverLevel)) return;
        serverLevel.invalidateCapabilities(worldPosition);
        MultiblockHandler.MultiblockInstance instance = MultiblockHandler.getInstance(serverLevel, worldPosition);
        if (instance != null && instance.cache instanceof FissionReactorCache fc) {
            for (long key : fc.ports()) {
                BlockPos port = BlockPos.of(key);
                serverLevel.invalidateCapabilities(port);
                if (ElectricalAccess.server().eu()) {
                    serverLevel.updateNeighborsAt(port, serverLevel.getBlockState(port).getBlock());
                }
            }
        }
    }

    private void updateStats(FissionReactorCache fc) {
        int newFuelCells = fc.fuelCellCount;
        int newHeatSinks = fc.heatSinkCount;
        int newModerators = fc.moderatorCount;
        int newModerationLevel = (int) Math.round(moderationFactor * 100);
        int newIrradiatorLines = fc.irradiationLines;
        long newMin = fc.hasAABB() ? fc.aabbMinPacked() : 0;
        long newMax = fc.hasAABB() ? fc.aabbMaxPacked() : 0;
        if (newFuelCells != fuelCells || newHeatSinks != heatSinks || newModerators != moderators
                || newModerationLevel != moderationLevel || newIrradiatorLines != irradiatorLines
                || newMin != aabbMinPacked || newMax != aabbMaxPacked) {
            fuelCells = newFuelCells;
            heatSinks = newHeatSinks;
            moderators = newModerators;
            moderationLevel = newModerationLevel;
            irradiatorLines = newIrradiatorLines;
            aabbMinPacked = newMin;
            aabbMaxPacked = newMax;
            wasChanged = true;
        }
    }

    private void clearStats() {
        if (fuelCells != 0 || heatSinks != 0 || moderators != 0 || moderationLevel != 0
                || irradiatorLines != 0 || aabbMinPacked != 0 || aabbMaxPacked != 0) {
            fuelCells = 0;
            heatSinks = 0;
            moderators = 0;
            moderationLevel = 0;
            irradiatorLines = 0;
            aabbMinPacked = 0;
            aabbMaxPacked = 0;
            wasChanged = true;
        }
    }

    public int getIrradiativeFlux() {
        if (!(level instanceof ServerLevel sl)) return 0;
        if (mbInstance == null || !mbInstance.formed || !(mbInstance.cache instanceof FissionReactorCache fc)) return 0;
        int lines = fc.effectiveIrradiation;
        FissionReactorLogic reaction = reaction();
        if (reaction == null || reaction.currentRecipe == null) return 0;
        int heat = reaction.currentRecipe.heat();
        int depletion = reaction.currentRecipe.processTime();
        double hm = Math.pow(heat, 1.8)/1000D;
        double tm = Math.pow(20000D/depletion, 1.8);
        return (int) (lines * (hm + tm));
    }

    public double getFuelMultiplier() {
        return reactivity / 100.0;
    }

    public void setModerationLevel(int percent) {
        double factor = Math.clamp(percent, 0, 100) / 100.0;
        if (factor == moderationFactor) return;
        moderationFactor = factor;
        setChanged();
    }

    public void voidFuel() {
        FissionReactorLogic reaction = reaction();
        if (reaction != null) reaction.voidFuel();
        if (contentHandler.hasItemCapability()) contentHandler.getItemHandler().setStackInSlot(0, ItemStack.EMPTY);
        setChanged();
    }

    /** Output throttle (0..1) set by MODERATOR-mode ports; 1.0 when none drive it. */
    public double moderationFactor() {
        return moderationFactor;
    }

    @Override
    public int comparatorSignal(int mode) {
        return OutputLevelSource.comparatorSignal(outputLevel(mode));
    }

    @Override
    public double outputLevel(int mode) {
        return switch (mode) {
            case FissionPortBE.MODE_ENERGY ->
                    energyStorage != null ? OutputLevelSource.fraction(energyStorage.getEnergyStored(), energyStorage.getMaxEnergyStored()) : 0;
            case FissionPortBE.MODE_HEAT -> OutputLevelSource.fraction(heatBuffer.currentHeat, heatBuffer.capacity);
            case FissionPortBE.MODE_PROGRESS -> OutputLevelSource.fraction(progress, 100);
            case FissionPortBE.MODE_ITEMS -> {
                IItemHandler items = getItemHandler(null);
                ItemStack fuel = items != null ? items.getStackInSlot(0) : ItemStack.EMPTY;
                yield fuel.isEmpty() ? 0 : OutputLevelSource.fraction(fuel.getCount(), fuel.getMaxStackSize());
            }
            default -> 0;
        };
    }

    @Override
    public void applyRedstoneInput(int mode, int signal) {
        if (mode == FissionPortBE.MODE_SWITCH) {
            boolean active = signal > 0;
            if (active != redstoneActivated) {
                redstoneActivated = active;
                markDirty();
            }
        } else if (mode == FissionPortBE.MODE_MODERATOR) {
            double factor = Math.round(signal / 15.0 * 10) / 10.0;
            if (factor != moderationFactor) {
                moderationFactor = factor;
                markDirty();
            }
        }
    }

    @Nullable
    @Override
    public IEnergyStorage getEnergyHandler(@Nullable Direction side) {
        return steamMode ? null : super.getEnergyHandler(side);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("SteamMode", steamMode);
        tag.putInt("ToggleTimer", toggleTimer);
        tag.putBoolean("RedstoneActivated", redstoneActivated);
        tag.putDouble("ModerationFactor", moderationFactor);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains("runtime") && tag.contains("Reaction")) tag.put("runtime", tag.getCompound("Reaction"));
        super.loadAdditional(tag, registries);
        steamMode = tag.getBoolean("SteamMode");
        toggleTimer = tag.contains("ToggleTimer") ? tag.getInt("ToggleTimer") : TOGGLE_IDLE_TICKS;
        redstoneActivated = !tag.contains("RedstoneActivated") || tag.getBoolean("RedstoneActivated");
        moderationFactor = tag.contains("ModerationFactor") ? tag.getDouble("ModerationFactor") : 1.0;
    }
}
