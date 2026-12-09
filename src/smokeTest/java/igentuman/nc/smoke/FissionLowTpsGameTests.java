package igentuman.nc.smoke;

import igentuman.nc.block.fission.FissionCasingBlock;
import igentuman.nc.block.fission.FissionFuelCellBlock;
import igentuman.nc.block.fission.entity.FissionControllerBE;
import igentuman.nc.multiblock.AbstractMultiblock;
import igentuman.nc.multiblock.ValidationResult;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("nuclearcraft_smoke")
@PrefixGameTestTemplate(false)
public final class FissionLowTpsGameTests {
    private static final BlockPos CASING = new BlockPos(0, 3, 2);
    private static final BlockPos INTERIOR = new BlockPos(2, 2, 2);
    private static final int STABILITY_TICKS = 40;

    @GameTest(template = "fission_reactor", batch = "low_tps", timeoutTicks = 400)
    public static void fissionValidationAndRecoveryUnderLoad(GameTestHelper helper) {
        var level = helper.getLevel();
        var controllerPos = helper.absolutePos(FissionValidationGameTests.CONTROLLER);
        var casingPos = helper.absolutePos(CASING);
        var interiorPos = helper.absolutePos(INTERIOR);
        var controllerState = level.getBlockState(controllerPos);
        var casingState = level.getBlockState(casingPos);
        var interiorState = level.getBlockState(interiorPos);
        var air = Blocks.AIR.defaultBlockState();
        var original = controllerAt(helper, controllerPos);
        helper.assertTrue(casingState.getBlock() instanceof FissionCasingBlock, "Fixture is missing its test casing");
        helper.assertTrue(interiorState.getBlock() instanceof FissionFuelCellBlock, "Fixture is missing its test fuel cell");
        var load = new TpsTestLoad(level, new BlockPos(controllerPos.getX(), 140, controllerPos.getZ()));

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(load.calibrate(), "Could not establish low TPS: " + load.sample()))
                .thenWaitUntil(() -> assertFormed(helper, original, "Initial formation"))
                .thenExecute(() -> level.setBlockAndUpdate(casingPos, air))
                .thenWaitUntil(() -> assertInvalid(helper, original, ValidationResult.WRONG_OUTER, casingPos))
                .thenExecute(() -> level.setBlockAndUpdate(casingPos, casingState))
                .thenWaitUntil(() -> assertFormed(helper, original, "Automatic casing repair"))
                .thenExecute(() -> level.setBlockAndUpdate(interiorPos, Blocks.STONE.defaultBlockState()))
                .thenWaitUntil(() -> assertInvalid(helper, original, ValidationResult.WRONG_INNER, interiorPos))
                .thenExecute(() -> level.setBlockAndUpdate(interiorPos, interiorState))
                .thenWaitUntil(() -> assertFormed(helper, original, "Automatic interior repair"))
                .thenExecute(() -> level.setBlockAndUpdate(casingPos, air))
                .thenExecuteAfter(1, () -> level.setBlockAndUpdate(casingPos, casingState))
                .thenExecuteAfter(2, () -> level.setBlockAndUpdate(casingPos, air))
                .thenExecuteAfter(4, () -> level.setBlockAndUpdate(casingPos, casingState))
                .thenExecuteAfter(3, () -> level.setBlockAndUpdate(casingPos, air))
                .thenExecuteAfter(9, () -> level.setBlockAndUpdate(casingPos, casingState))
                .thenIdle(20)
                .thenWaitUntil(() -> assertFormed(helper, original, "Automatic recovery after rapid edits"))
                .thenExecuteFor(STABILITY_TICKS, () -> assertFormed(helper, original, "Intact reactor under sustained load"))
                .thenExecute(() -> runAnalyze(helper, original))
                .thenWaitUntil(() -> assertAnalyzed(helper, original))
                .thenWaitUntil(() -> helper.assertTrue(original.analyzeDelay == 0, "Analyze cooldown did not expire"))
                .thenExecute(() -> {
                    runAnalyze(helper, original);
                    level.setBlockAndUpdate(controllerPos, air);
                    level.setBlockAndUpdate(controllerPos, controllerState);
                })
                .thenWaitUntil(() -> {
                    var replacement = controllerAt(helper, controllerPos);
                    helper.assertTrue(original.isRemoved() && replacement != original, "Controller was not replaced");
                    assertFormed(helper, replacement, "Replacement controller after Analyze");
                })
                .thenExecute(() -> level.setBlockAndUpdate(casingPos, air))
                .thenWaitUntil(() -> assertInvalid(helper, controllerAt(helper, controllerPos), ValidationResult.WRONG_OUTER, casingPos))
                .thenExecute(() -> level.setBlockAndUpdate(casingPos, casingState))
                .thenWaitUntil(() -> assertFormed(helper, controllerAt(helper, controllerPos), "Automatic repair through the replacement controller"))
                .thenExecute(() -> {
                    var sample = load.sample();
                    helper.assertTrue(sample.isSlow(), "Low TPS did not persist through recovery: " + sample);
                    load.remove();
                })
                .thenSucceed();
    }

    private static FissionControllerBE controllerAt(GameTestHelper helper, BlockPos pos) {
        var entity = helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(entity instanceof FissionControllerBE, "Missing fission controller at " + pos.toShortString());
        return (FissionControllerBE) entity;
    }

    private static void runAnalyze(GameTestHelper helper, FissionControllerBE controller) {
        var previous = controller.getMultiblock();
        controller.runAnalyze();
        helper.assertTrue(controller.analyzeDelay > 0 && previous.isMarkedForRemoval(),
                "Analyze did not request a fresh scan");
    }

    private static void assertAnalyzed(GameTestHelper helper, FissionControllerBE controller) {
        helper.assertTrue(controller.analyzeDelay > 0, "Analyze did not finish during its cooldown");
        assertFormed(helper, controller, "Analyze");
    }

    private static void assertFormed(GameTestHelper helper, FissionControllerBE controller, String phase) {
        var reactor = controller.getMultiblock();
        helper.assertTrue(!controller.isRemoved() && !reactor.isMarkedForRemoval() && !reactor.isValidating()
                        && reactor.isFormed() && reactor.validationResult == ValidationResult.VALID
                        && controller.isCasingValid && controller.isInternalValid
                        && controller.validationResult == ValidationResult.VALID,
                phase + " did not report a formed reactor: " + diagnostic(controller, reactor));
    }

    private static void assertInvalid(GameTestHelper helper, FissionControllerBE controller, ValidationResult result, BlockPos pos) {
        var reactor = controller.getMultiblock();
        helper.assertTrue(!reactor.isValidating() && !reactor.isFormed() && reactor.validationResult == result
                        && controller.validationResult == result && pos.equals(reactor.errorBlockPos)
                        && pos.equals(controller.errorBlockPos),
                "Expected " + result + " at " + pos.toShortString() + ": " + diagnostic(controller, reactor));
    }

    private static String diagnostic(FissionControllerBE controller, AbstractMultiblock reactor) {
        return "multiblock=" + reactor.validationResult + " at " + reactor.errorBlockPos
                + ", formed=" + reactor.isFormed() + ", validating=" + reactor.isValidating()
                + ", controller=" + controller.validationResult + " at " + controller.errorBlockPos
                + ", casing valid=" + controller.isCasingValid + ", interior valid=" + controller.isInternalValid;
    }
}
