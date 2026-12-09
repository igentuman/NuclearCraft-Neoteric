package igentuman.nc.handler.crafter;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AutoCraftSolverTest {
    @Test
    void plansCraftingThroughItemAndFluidProcessors() {
        var melt = processing(Map.of("molten", 144), Map.of("ingot", 1), "melter");
        var form = processing(Map.of("plate", 1), Map.of("molten", 144), "ingot_former");
        var craft = new AutoCraftSolver.PatternDef<>("machine", 1, Map.of("plate", 2));
        var result = new AutoCraftSolver<>(List.of(melt, form, craft)).solve("machine", 1, Map.of("ingot", 2));

        assertTrue(result.feasible());
        assertEquals(Map.of("ingot", 2), result.plan().baseCost());
        assertEquals(List.of(melt, melt, form, form, craft), result.plan().operations());
    }

    @Test
    void reusesProcessorByproductsForLaterDependencies() {
        var separate = processing(Map.of("primary", 1, "byproduct", 2), Map.of("ore", 1), "separator");
        var craft = new AutoCraftSolver.PatternDef<>("result", 1, Map.of("primary", 1, "byproduct", 2));
        var result = new AutoCraftSolver<>(List.of(separate, craft)).solve("result", 1, Map.of("ore", 1));

        assertTrue(result.feasible());
        assertEquals(Map.of("ore", 1), result.plan().baseCost());
        assertEquals(2, result.plan().operations().size());
    }

    @Test
    void canPlanASecondaryFluidOutput() {
        var separate = processing(Map.of("hydrogen", 2000, "oxygen", 1000), Map.of("water", 1000), "electrolyzer");
        var result = new AutoCraftSolver<>(List.of(separate)).solve("oxygen", 2000, Map.of("water", 2000));

        assertTrue(result.feasible());
        assertEquals(Map.of("water", 2000), result.plan().baseCost());
        assertEquals(2, result.plan().operations().size());
    }

    @Test
    void reportsFluidShortageInMillibuckets() {
        var enrich = processing(Map.of("product", 2), Map.of("water", 250, "dust", 1), "enricher");
        var result = new AutoCraftSolver<>(List.of(enrich)).solve("product", 4, Map.of("water", 100, "dust", 2));

        assertFalse(result.feasible());
        assertEquals(Map.of("water", 400), result.shortages());
    }

    @Test
    void rejectsCyclicRecipesWithoutLooping() {
        var first = processing(Map.of("a", 1), Map.of("b", 1), "one");
        var second = processing(Map.of("b", 1), Map.of("a", 1), "two");
        var result = new AutoCraftSolver<>(List.of(first, second)).solve("a", 1, Map.of());

        assertFalse(result.feasible());
        assertFalse(result.shortages().isEmpty());
    }

    private static AutoCraftSolver.PatternDef<String> processing(Map<String, Integer> outputs,
                                                                 Map<String, Integer> inputs, String processor) {
        return new AutoCraftSolver.PatternDef<>(outputs, inputs, processor, "nuclearcraft:" + processor + "/test", Map.of());
    }
}
