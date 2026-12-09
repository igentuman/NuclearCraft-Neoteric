package igentuman.nc.block;

import igentuman.nc.block.entity.TpsLoadTestBE;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import static igentuman.nc.setup.registration.NCBlocks.TPS_LOAD_TEST_BE;

public class TpsLoadTestBlock extends BaseEntityBlock {
    public TpsLoadTestBlock() {
        super(Properties.of().noCollission().noLootTable().instabreak());
    }

    @Override
    public TpsLoadTestBE newBlockEntity(BlockPos pos, BlockState state) {
        return new TpsLoadTestBE(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return createTickerHelper(type, TPS_LOAD_TEST_BE.get(), (world, pos, blockState, blockEntity) -> blockEntity.tickServer());
    }
}
