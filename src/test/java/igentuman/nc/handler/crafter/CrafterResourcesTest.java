package igentuman.nc.handler.crafter;

import igentuman.nc.handler.sided.capability.FluidCapabilityHandler;
import igentuman.nc.item.CraftingPatternItem;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.network.NetworkHooks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CrafterResourcesTest {
    @BeforeAll
    static void bootstrap() {
        try (MockedStatic<net.minecraftforge.common.capabilities.CapabilityManager> capabilities =
                     mockStatic(net.minecraftforge.common.capabilities.CapabilityManager.class)) {
            capabilities.when(() -> net.minecraftforge.common.capabilities.CapabilityManager.get(any()))
                    .thenAnswer(call -> mock(net.minecraftforge.common.capabilities.Capability.class));
            assertNotNull(ForgeCapabilities.FLUID_HANDLER_ITEM);
        }
        SharedConstants.tryDetectVersion();
        try (MockedStatic<NetworkHooks> networkHooks = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
    }

    @Test
    void processingPlacementKeepsRepeatedIngredientsInSeparateSlotsAndTanks() {
        ItemStackHandler items = new ItemStackHandler(2);
        FluidCapabilityHandler fluids = new FluidCapabilityHandler(2, 0, 1, 1);
        ProcessorTransfer transfer = new ProcessorTransfer(items, fluids, 2, 0, 2, 0);
        CraftKey stone = CraftKey.of(new ItemStack(Items.STONE));
        CraftKey water = CraftKey.of(new FluidStack(Fluids.WATER, 1));
        Map<CraftKey, Integer> inputs = new LinkedHashMap<>();
        inputs.put(stone, 5);
        inputs.put(water, 750);
        var pattern = new AutoCraftSolver.PatternDef<>(Map.of(stone, 1), inputs, "processor", "recipe",
                Map.of(stone, List.of(3, 2), water, List.of(250, 500)));

        var plan = transfer.plan(pattern, 20);
        assertNotNull(plan);
        assertEquals(2, plan.operations());
        assertTrue(transfer.insert(plan));
        assertEquals(6, items.getStackInSlot(0).getCount());
        assertEquals(4, items.getStackInSlot(1).getCount());
        assertEquals(500, fluids.tanks.get(0).getFluidAmount());
        assertEquals(1000, fluids.tanks.get(1).getFluidAmount());
    }

    @Test
    void rejectedInsertionRollsBackBothItemsAndFluids() {
        ItemStackHandler items = new ItemStackHandler(1) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return simulate ? super.insertItem(slot, stack, true) : stack;
            }
        };
        FluidCapabilityHandler fluids = new FluidCapabilityHandler(1, 0, 1, 1);
        ProcessorTransfer transfer = new ProcessorTransfer(items, fluids, 1, 0, 1, 0);
        CraftKey water = CraftKey.of(new FluidStack(Fluids.WATER, 1));
        CraftKey stone = CraftKey.of(new ItemStack(Items.STONE));
        Map<CraftKey, Integer> inputs = new LinkedHashMap<>();
        inputs.put(water, 250);
        inputs.put(stone, 1);
        var pattern = new AutoCraftSolver.PatternDef<>(Map.of(stone, 1), inputs, "processor", "recipe", Map.of());
        var plan = transfer.plan(pattern, 1);

        assertNotNull(plan);
        assertFalse(transfer.insert(plan));
        assertTrue(fluids.tanks.get(0).isEmpty());
        assertTrue(items.getStackInSlot(0).isEmpty());
    }

    @Test
    void simulatedDrainLeavesStorageUntouchedAndExecutedDrainPersistsReplacementContainer() {
        ItemStack storage = mock(ItemStack.class);
        IFluidHandlerItem fluid = mock(IFluidHandlerItem.class);
        ItemStack replacement = new ItemStack(Items.BUCKET);
        when(storage.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM)).thenReturn(LazyOptional.of(() -> fluid));
        when(fluid.drain(any(FluidStack.class), any())).thenAnswer(call -> new FluidStack(Fluids.WATER, 500));
        when(fluid.getContainer()).thenReturn(replacement);
        ItemStackHandler slots = new ItemStackHandler(1);
        slots.setStackInSlot(0, storage);
        AggregatedInventory inventory = new AggregatedInventory(slots);

        assertTrue(AggregatedInventory.isStorageItem(storage));
        assertEquals(500, inventory.extractFluid(new FluidStack(Fluids.WATER, 1), 500, true).getAmount());
        assertSame(storage, slots.getStackInSlot(0));
        verify(fluid, never()).getContainer();
        assertEquals(500, inventory.extractFluid(new FluidStack(Fluids.WATER, 1), 500, false).getAmount());
        assertSame(replacement, slots.getStackInSlot(0));
        verify(fluid).drain(any(FluidStack.class), eq(FluidAction.EXECUTE));
    }

    @Test
    void legacyCraftingPatternKeepsItsGridPositions() {
        CompoundTag pattern = new CompoundTag();
        ListTag inputs = new ListTag();
        CompoundTag input = new ItemStack(Items.STONE).save(new CompoundTag());
        input.putByte("Slot", (byte) 4);
        inputs.add(input);
        pattern.put("Inputs", inputs);
        pattern.put("Output", new ItemStack(Items.STONE_BUTTON).save(new CompoundTag()));
        CraftingPattern decoded = CraftingPattern.from(patternStack(pattern));

        assertNotNull(decoded);
        assertFalse(decoded.isProcessing());
        assertEquals(9, decoded.inputs().size());
        assertTrue(decoded.inputs().get(0).isEmpty());
        assertTrue(decoded.inputs().get(4).is(Items.STONE));
        assertTrue(decoded.output().is(Items.STONE_BUTTON));
    }

    @Test
    void processingPatternRetainsSizedIngredientsAndFluidOnlyOutputs() {
        CompoundTag pattern = new CompoundTag();
        pattern.putString("Processor", "melter");
        pattern.putString("Recipe", "nuclearcraft:melter/test");
        ListTag inputs = new ListTag();
        inputs.add(new ItemStack(Items.IRON_INGOT, 3).save(new CompoundTag()));
        pattern.put("Inputs", inputs);
        ListTag outputs = new ListTag();
        outputs.add(new FluidStack(Fluids.LAVA, 432).writeToNBT(new CompoundTag()));
        pattern.put("FluidOutputs", outputs);
        try (MockedStatic<ProcessorRecipes> recipes = mockStatic(ProcessorRecipes.class)) {
            recipes.when(() -> ProcessorRecipes.isAllowed("melter")).thenReturn(true);
            CraftingPattern decoded = CraftingPattern.from(patternStack(pattern));
            assertNotNull(decoded);
            assertTrue(decoded.isProcessing());
            assertEquals(3, decoded.inputs().get(0).getCount());
            assertTrue(decoded.output().isEmpty());
            assertEquals(432, decoded.fluidOutputs().get(0).getAmount());
            assertEquals("nuclearcraft:melter/test", decoded.recipeId().toString());
        }
    }

    @Test
    void barrelItemUsesTheSameMillibucketCapacityAsThePlacedBarrel() {
        var barrel = mock(igentuman.nc.item.BarrelBlockItem.class);
        when(barrel.getCapacity()).thenReturn(128);
        when(barrel.initCapabilities(any(), isNull())).thenCallRealMethod();
        var provider = barrel.initCapabilities(new ItemStack(Items.BARREL), null);
        var handler = (IFluidHandlerItem) provider;
        assertEquals(128_000, handler.getTankCapacity(0));
        assertEquals(64_000, handler.fill(new FluidStack(Fluids.WATER, 64_000), FluidAction.EXECUTE));
    }

    @Test
    void jobReloadPreservesFluidCostsAndMultipleOutputs() {
        CraftKey stone = CraftKey.of(new ItemStack(Items.STONE));
        CraftKey water = CraftKey.of(new FluidStack(Fluids.WATER, 1));
        var operation = new AutoCraftSolver.PatternDef<>(Map.of(stone, 2, water, 100), Map.of(stone, 1),
                "manufactory", "nuclearcraft:manufactory/test", Map.of(stone, List.of(1)));
        var plan = new AutoCraftSolver.Plan<>(List.of(operation), Map.of(stone, 1, water, 250));
        CraftingJob job = new CraftingJob(new ItemStack(Items.STONE), 2, plan);
        CompoundTag saved = new CompoundTag();
        job.save(saved);
        try (MockedStatic<ProcessorRecipes> recipes = mockStatic(ProcessorRecipes.class)) {
            recipes.when(() -> ProcessorRecipes.isAllowed("manufactory")).thenReturn(true);
            CraftingJob loaded = CraftingJob.load(saved);
            CompoundTag resaved = new CompoundTag();
            loaded.save(resaved);
            assertEquals(saved, resaved);
            assertEquals(1, loaded.operationsSize());
        }
    }

    private static ItemStack patternStack(CompoundTag pattern) {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getItem()).thenReturn(mock(CraftingPatternItem.class));
        when(stack.hasTag()).thenReturn(true);
        CompoundTag tag = new CompoundTag();
        tag.put(CraftingPattern.TAG, pattern);
        when(stack.getTag()).thenReturn(tag);
        return stack;
    }
}
