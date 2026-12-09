package igentuman.nc.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import static igentuman.nc.setup.registration.NCBlocks.TPS_LOAD_TEST_BE;

public class TpsLoadTestBE extends BlockEntity {
    public TpsLoadTestBE(BlockPos pos, BlockState state) {
        super(TPS_LOAD_TEST_BE.get(), pos, state);
    }

    //To simulate high load in minecraft world, and create test conditions with low world TPS
    public void tickServer() {
        for (int x = 0; x < 48; x++) {
            for (int y = 0; y < 48; y++) {
                for (int z = 0; z < 48; z++) {
                    level.getBlockState(worldPosition.offset(x, y, z)).getBlock();
                    level.getBlockEntity(worldPosition.offset(x, y, z));
                }
            }
        }
    }
}
