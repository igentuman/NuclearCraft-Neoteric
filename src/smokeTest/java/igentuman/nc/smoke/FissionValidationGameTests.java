package igentuman.nc.smoke;

import igentuman.nc.block.fission.entity.FissionControllerBE;
import igentuman.nc.block.fission.entity.FissionPortBE;
import igentuman.nc.multiblock.ValidationResult;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("nuclearcraft_smoke")
@PrefixGameTestTemplate(false)
public final class FissionValidationGameTests {
    static final BlockPos CONTROLLER = new BlockPos(2, 2, 0);
    private static final BlockPos PORT = new BlockPos(0, 2, 1);

    @GameTest(template = "fission_reactor", timeoutTicks = 400)
    public static void fissionPortBreakAndRepair(GameTestHelper helper) {
        var level = helper.getLevel();
        var controllerPos = helper.absolutePos(CONTROLLER);
        var portPos = helper.absolutePos(PORT);
        var portState = level.getBlockState(portPos);
        var controller = (FissionControllerBE) level.getBlockEntity(controllerPos);
        var originalPort = (FissionPortBE) level.getBlockEntity(portPos);
        helper.assertTrue(controller != null && originalPort != null, "Reactor fixture is missing its controller or port");

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(MultiblockPortCheck.isAttached(controller, originalPort),
                        "Initial reactor did not form with its port attached: " + controller.getMultiblock().validationResult))
                .thenExecute(() -> level.setBlockAndUpdate(portPos, Blocks.AIR.defaultBlockState()))
                .thenWaitUntil(() -> {
                    var reactor = controller.getMultiblock();
                    helper.assertTrue(!reactor.isFormed()
                                    && reactor.validationResult == ValidationResult.WRONG_OUTER
                                    && portPos.equals(reactor.errorBlockPos),
                            "Removing the port did not report a casing hole at " + portPos
                                    + ": " + reactor.validationResult + " at " + reactor.errorBlockPos);
                })
                .thenExecute(() -> level.setBlockAndUpdate(portPos, portState))
                .thenWaitUntil(() -> {
                    var replacement = (FissionPortBE) level.getBlockEntity(portPos);
                    helper.assertTrue(replacement != originalPort && originalPort.isRemoved()
                                    && MultiblockPortCheck.isAttached(controller, replacement),
                            "Replacing the port did not reform the reactor and attach the replacement");
                })
                .thenExecute(() -> helper.assertTrue(
                        MultiblockPortCheck.canExtractEnergy(controller, (FissionPortBE) level.getBlockEntity(portPos)),
                        "Restored port could not extract energy from the controller"))
                .thenSucceed();
    }
}
