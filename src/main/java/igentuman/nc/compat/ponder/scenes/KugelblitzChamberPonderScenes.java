package igentuman.nc.compat.ponder.scenes;

import igentuman.nc.compat.ponder.PonderScenes;
import igentuman.nc.setup.ModEntries;
import net.createmod.ponder.api.client.PonderPalette;
import net.createmod.ponder.api.client.scene.SceneBuilder;
import net.createmod.ponder.api.client.scene.SceneBuildingUtil;
import net.createmod.ponder.api.client.scene.Selection;
import net.createmod.ponder.impl.client.instruction.RotateSceneInstruction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

public class KugelblitzChamberPonderScenes {

    public static void create(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title(PonderScenes.KUGELBLITZ_CHAMBER.getPath(), "Creating a Kugelblitz Chamber");

        // The chamber sits five blocks in from each edge of the laser schematic.
        scene.configureBasePlate(0, 0, 21);
        scene.scaleSceneView(0.25f);
        scene.setSceneOffsetY(-9.5f);
        scene.removeShadow();

        Selection chamber = util.select().fromTo(5, 5, 5, 15, 15, 15);
        scene.world().showSection(chamber, Direction.DOWN);
        scene.idle(10);

        scene.overlay().showText(60)
                .pointAt(util.vector().blockSurface(util.grid().at(10, 5, 10), Direction.UP))
                .placeNearTarget()
                .text("Kugelblitz Chamber size is 11x11x11.");

        scene.idle(55);
        scene.rotateCameraY(90);
        scene.idle(20);

        scene.overlay().showText(60)
                .text("All 6 walls must be perfectly symmetric.");

        scene.idle(40);
        scene.addKeyframe();

        // Terminal: [14, 7, 10]
        BlockPos terminalPos = util.grid().at(14, 7, 10);
        scene.overlay().showOutline(PonderPalette.WHITE, new Object(), util.select().position(terminalPos), 60);
        scene.overlay().showText(60)
                .pointAt(util.vector().blockSurface(terminalPos, Direction.WEST))
                .placeNearTarget()
                .text("The Kugelblitz Chamber Terminal is the main control block.");

        scene.idle(65);
        scene.addKeyframe();

        // Ports: [14, 7, 8] and [14, 7, 12]
        scene.overlay().showOutline(PonderPalette.WHITE, new Object(), util.select().position(14, 7, 8).add(util.select().position(14, 7, 12)), 60);
        scene.overlay().showText(60)
                .pointAt(util.vector().blockSurface(util.grid().at(14, 7, 8), Direction.WEST))
                .placeNearTarget()
                .text("Chamber Ports are used for energy and item transport. Redstone input/output and computers.");

        scene.idle(65);
        scene.addKeyframe();

        // Photon Concentrators: [10, 5, 10], [5, 10, 10], [10, 10, 5], [10, 10, 15], [15, 10, 10], [10, 15, 10]
        scene.overlay().showText(60)
                .pointAt(util.vector().blockSurface(util.grid().at(15, 10, 10), Direction.WEST))
                .placeNearTarget()
                .text("Photon Concentrators must be placed at the center of all 6 walls.");

        scene.idle(65);
        scene.addKeyframe();

        // Quantum Flux Regulator
        BlockPos qfrPos = util.grid().at(8, 15, 8);
        scene.overlay().showOutline(PonderPalette.GREEN, new Object(), util.select().position(qfrPos), 60);
        scene.overlay().showText(60)
                .pointAt(util.vector().blockSurface(qfrPos, Direction.UP))
                .placeNearTarget()
                .text("Quantum Flux Regulators affect the Forge Energy output rate.");

        scene.idle(65);
        scene.addKeyframe();

        // Event Horizon Stabilizer
        BlockPos ehsPos = util.grid().at(8, 5, 10);
        scene.overlay().showOutline(PonderPalette.BLUE, new Object(), util.select().position(ehsPos), 60);
        scene.overlay().showText(60)
                .pointAt(util.vector().blockSurface(ehsPos, Direction.UP))
                .placeNearTarget()
                .text("Event Horizon Stabilizers help maintain black hole stability.");

        scene.idle(65);
        scene.addKeyframe();

        // Quantum Transformer
        BlockPos qtPos = util.grid().at(8, 15, 9);
        scene.overlay().showOutline(PonderPalette.RED, new Object(), util.select().position(qtPos), 60);
        scene.overlay().showText(60)
                .pointAt(util.vector().blockSurface(qtPos, Direction.UP))
                .placeNearTarget()
                .text("Quantum Transformers improve the efficiency of transformation processes.");

        scene.idle(65);
        scene.addKeyframe();
        Selection lasers = util.select().fromTo(0, 0, 0, 20, 20, 20).substract(chamber);
        scene.world().showSection(lasers, null);

        // [10, 0, 10], [0, 10, 10], [10, 10, 0], [10, 10, 20], [20, 10, 10], [10, 20, 10]
        scene.overlay().showText(40)
                .pointAt(util.vector().blockSurface(util.grid().at(20, 10, 10), Direction.WEST))
                .placeNearTarget()
                .text("Finally, all 6 Excited Photon Lasers (EXPL) must be burst at the same time.");

        scene.idle(55);
        scene.overlay().showText(55)
                .text("They all need to be fully charged and then activated with redstone or in their GUI.");
        scene.addInstruction(new RotateSceneInstruction(35, 15, true));
        scene.idle(55);
        // Activate controller state to show success
        scene.world().setBlock(terminalPos, ModEntries.get("chamber_terminal").block().get().defaultBlockState().setValue(HORIZONTAL_FACING, Direction.EAST), false);
        scene.overlay().showText(60)
                .text("When all 6 lasers burst simultaneously, this will create a Blackhole inside the chamber.");
        scene.world().setBlock(new BlockPos(10, 10, 10), ModEntries.get("black_hole").block().get().defaultBlockState(), false);
        scene.idle(70);
    }
}
