package igentuman.nc.block.pipe;

import com.google.common.collect.ImmutableMap;
import igentuman.nc.block_entity.pipe.PipeConnectorBE;
import igentuman.nc.api.pipe.ConnectorMode;
import igentuman.nc.api.pipe.PipeNetworkManager;
import igentuman.nc.api.pipe.RedstoneMode;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.util.TextUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import igentuman.nc.handler.energy.ElectricalAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

import static igentuman.nc.util.TextUtils.__;

public class PipeConnectorBlock extends Block implements EntityBlock {

    public static final EnumProperty<PipeConnection> UP = EnumProperty.create("up", PipeConnection.class);
    public static final EnumProperty<PipeConnection> DOWN = EnumProperty.create("down", PipeConnection.class);
    public static final EnumProperty<PipeConnection> NORTH = EnumProperty.create("north", PipeConnection.class);
    public static final EnumProperty<PipeConnection> SOUTH = EnumProperty.create("south", PipeConnection.class);
    public static final EnumProperty<PipeConnection> EAST = EnumProperty.create("east", PipeConnection.class);
    public static final EnumProperty<PipeConnection> WEST = EnumProperty.create("west", PipeConnection.class);

    public static final Map<Direction, EnumProperty<PipeConnection>> PROPERTY_BY_DIRECTION = ImmutableMap.<Direction, EnumProperty<PipeConnection>>builder()
            .put(Direction.DOWN, DOWN)
            .put(Direction.UP, UP)
            .put(Direction.NORTH, NORTH)
            .put(Direction.SOUTH, SOUTH)
            .put(Direction.WEST, WEST)
            .put(Direction.EAST, EAST)
            .build();

    private static final VoxelShape CORE = Block.box(4, 4, 4, 12, 12, 12);
    private static final VoxelShape[] ARMS = new VoxelShape[6];

    static {
        ARMS[Direction.DOWN.get3DDataValue()] = Block.box(4, 0, 4, 12, 4, 12);
        ARMS[Direction.UP.get3DDataValue()] = Block.box(4, 12, 4, 12, 16, 12);
        ARMS[Direction.NORTH.get3DDataValue()] = Block.box(4, 4, 0, 12, 12, 4);
        ARMS[Direction.SOUTH.get3DDataValue()] = Block.box(4, 4, 12, 12, 12, 16);
        ARMS[Direction.WEST.get3DDataValue()] = Block.box(0, 4, 4, 4, 12, 12);
        ARMS[Direction.EAST.get3DDataValue()] = Block.box(12, 4, 4, 16, 12, 12);
    }

    private final VoxelShape[] shapeCache = new VoxelShape[64];

    public PipeConnectorBlock() {
        super(Properties.of()
                .sound(SoundType.METAL)
                .strength(1.5f)
                .noOcclusion()
                .requiresCorrectToolForDrops());
        registerDefaultState(stateDefinition.any()
                .setValue(UP, PipeConnection.NONE)
                .setValue(DOWN, PipeConnection.NONE)
                .setValue(NORTH, PipeConnection.NONE)
                .setValue(SOUTH, PipeConnection.NONE)
                .setValue(EAST, PipeConnection.NONE)
                .setValue(WEST, PipeConnection.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(UP, DOWN, NORTH, SOUTH, EAST, WEST);
    }

    private PipeConnection connectionFor(LevelAccessor level, BlockPos pos, Direction dir) {
        BlockPos np = pos.relative(dir);
        if (PipeNetworkManager.isPipeNode(level.getBlockState(np))) {
            return PipeConnection.PIPE;
        }
        if (level instanceof Level lvl && lvl.hasChunkAt(np)) {
            Direction opp = dir.getOpposite();
            if (lvl.getCapability(Capabilities.ItemHandler.BLOCK, np, opp) != null
                    || lvl.getCapability(Capabilities.FluidHandler.BLOCK, np, opp) != null) {
                return PipeConnection.MACHINE;
            }
            var policy = lvl.isClientSide ? ElectricalAccess.display() : ElectricalAccess.server();
            if (policy.fe()) {
                var storage = lvl.getCapability(Capabilities.EnergyStorage.BLOCK, np, opp);
                if (storage != null && (storage.canReceive() || storage.canExtract())) return PipeConnection.MACHINE;
            }
            if (policy.eu() && ElectricalAccess.bridge() != null) {
                var tier = policy.tier("pipe", "pipe_connector");
                if (lvl instanceof ServerLevel server) {
                    var storage = ElectricalAccess.euBlock(server, np, opp, tier);
                    if (storage != null && (storage.canReceive() || storage.canExtract())) return PipeConnection.MACHINE;
                }
                if (ElectricalAccess.bridge().cableMatches(level, np, tier)) return PipeConnection.MACHINE;
            }
        }
        return PipeConnection.NONE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = defaultBlockState();
        for (Direction d : Direction.values()) {
            state = state.setValue(PROPERTY_BY_DIRECTION.get(d), connectionFor(level, pos, d));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(PROPERTY_BY_DIRECTION.get(dir), connectionFor(level, pos, dir));
    }

    private VoxelShape shapeFor(BlockState state) {
        int index = 0;
        for (Direction d : Direction.values()) {
            if (state.getValue(PROPERTY_BY_DIRECTION.get(d)) != PipeConnection.NONE) {
                index |= 1 << d.get3DDataValue();
            }
        }
        VoxelShape shape = shapeCache[index];
        if (shape == null) {
            shape = CORE;
            for (Direction d : Direction.values()) {
                if (state.getValue(PROPERTY_BY_DIRECTION.get(d)) != PipeConnection.NONE) {
                    shape = Shapes.or(shape, ARMS[d.get3DDataValue()]);
                }
            }
            shapeCache[index] = shape;
        }
        return shape;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModEntries.get("pipe_connector").blockEntity().get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return null;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!level.isClientSide() && !oldState.is(this)) {
            PipeNetworkManager.get(level.dimension()).onNodeAdded(pos, true);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof PipeConnectorBE connector) {
                if (player.isShiftKeyDown()) {
                    if (hit.getDirection() == Direction.DOWN) {
                        RedstoneMode rMode = connector.cycleRedstoneMode();
                        player.displayClientMessage(Component.literal("Pipe connector redstone: " + rMode), true);
                    } else {
                        ConnectorMode next = connector.cycleMode();
                        player.displayClientMessage(Component.literal("Pipe connector mode: " + next), true);
                    }
                    return InteractionResult.CONSUME;
                }
                serverPlayer.openMenu(connector, pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!level.isClientSide() && !state.is(newState.getBlock())) {
            PipeNetworkManager.get(level.dimension()).onNodeRemoved(pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof PipeConnectorBE connector
                && connector.pendingEnergy() > 0) {
            for (ItemStack drop : drops) {
                if (drop.is(asItem())) {
                    var tag = connector.pendingTag();
                    tag.putString("id", "nuclearcraft:pipe_connector");
                    drop.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
                    break;
                }
            }
        }
        return drops;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
                                   BlockPos neighborPos, boolean moved) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, moved);
        if (!(level instanceof ServerLevel)) return;
        for (Direction side : Direction.values()) {
            if (pos.relative(side).equals(neighborPos)) {
                var property = PROPERTY_BY_DIRECTION.get(side);
                var connection = connectionFor(level, pos, side);
                if (connection != state.getValue(property)) {
                    level.setBlock(pos, state.setValue(property, connection), UPDATE_CLIENTS);
                }
                return;
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(TextUtils.applyFormat(__("block.nuclearcraft.pipe_connector.desc"), ChatFormatting.GRAY));
        var policy = ElectricalAccess.display();
        if (TextUtils.showsEu(policy)) tooltip.add(TextUtils.electricalTier(policy.tier("pipe", "pipe_connector")));
        CustomData charge = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (charge != null) {
            long pending = charge.copyTag().getLong("PendingEnergy");
            if (pending > 0) tooltip.add(__("tooltip.nuclearcraft.pipe_pending_energy", TextUtils.formatEnergy(pending)));
        }
    }
}
