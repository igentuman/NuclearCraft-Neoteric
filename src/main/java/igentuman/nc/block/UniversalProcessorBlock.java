package igentuman.nc.block;

import net.minecraft.core.registries.BuiltInRegistries;
import com.mojang.serialization.MapCodec;
import igentuman.nc.block_entity.GlobalBlockEntity;
import igentuman.nc.block_entity.NuclearFurnaceBE;
import igentuman.nc.block_entity.UniversalProcessorBE;
import igentuman.nc.registration.ModEntry;
import igentuman.nc.setup.ModEntries;
import igentuman.nc.setup.entries.Processors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

import static igentuman.nc.util.TextUtils.__;

public class UniversalProcessorBlock extends BaseEntityBlock implements TooltipBlock {

    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static MapCodec<UniversalProcessorBlock> CODEC;
    private final String name;
    private final ParticleOptions processingParticle;

    public UniversalProcessorBlock(Properties props, String name) {
        super(props
                .mapColor(MapColor.METAL)
                .sound(SoundType.METAL)
                .strength(3.5f)
                .requiresCorrectToolForDrops()
                .lightLevel(state -> state.getValue(POWERED) ? 3 : 0));
        this.name = name;
        this.processingParticle = processingParticle(name);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(POWERED) || !random.nextBoolean()) return;
        if (Processors.NUCLEAR_FURNACE.equals(name)
                && !(level.getBlockEntity(pos) instanceof NuclearFurnaceBE furnace && furnace.isSmelting())) return;

        Direction front = state.getValue(FACING);
        Direction across = front.getClockWise();
        double offset = random.nextDouble() * 0.6 - 0.3;
        double x = pos.getX() + 0.5 + front.getStepX() * 0.52 + across.getStepX() * offset;
        double y = pos.getY() + random.nextDouble() * 0.375;
        double z = pos.getZ() + 0.5 + front.getStepZ() * 0.52 + across.getStepZ() * offset;
        level.addParticle(processingParticle, x, y, z, 0, 0, 0);
        level.addParticle(DustParticleOptions.REDSTONE, x, y, z, 0, 0, 0);
    }

    private static ParticleOptions processingParticle(String name) {
        return switch (name) {
            case Processors.GAS_SCRUBBER -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case Processors.PUMP -> ParticleTypes.SPLASH;
            case Processors.NUCLEAR_FURNACE -> ParticleTypes.SMOKE;
            case Processors.MANUFACTORY -> ParticleTypes.WHITE_ASH;
            case Processors.ALLOY_SMELTER -> ParticleTypes.FLAME;
            case Processors.ASSEMBLER -> ParticleTypes.ENCHANTED_HIT;
            case Processors.CENTRIFUGE -> SpellParticleOption.create(ParticleTypes.EFFECT, 0xFFFFFF, 1.0F);
            case Processors.CHEMICAL_REACTOR -> SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0x8BD950, 1.0F);
            case Processors.CRYSTALLIZER -> ParticleTypes.WAX_ON;
            case Processors.FUEL_REPROCESSOR -> ParticleTypes.COMPOSTER;
            case Processors.DECAY_HASTENER -> ParticleTypes.GLOW;
            case Processors.ELECTROLYZER -> ParticleTypes.ELECTRIC_SPARK;
            case Processors.EXTRACTOR -> ParticleTypes.FALLING_WATER;
            case Processors.FLUID_ENRICHER -> ParticleTypes.FALLING_HONEY;
            case Processors.FLUID_INFUSER -> ParticleTypes.FALLING_OBSIDIAN_TEAR;
            case Processors.INGOT_FORMER -> ParticleTypes.FALLING_LAVA;
            case Processors.ISOTOPE_SEPARATOR -> ParticleTypes.SCRAPE;
            case Processors.MELTER -> ParticleTypes.LAVA;
            case Processors.PRESSURIZER -> ParticleTypes.WHITE_SMOKE;
            case Processors.ROCK_CRUSHER -> ParticleTypes.ASH;
            case Processors.STEAM_TURBINE -> ParticleTypes.CLOUD;
            case Processors.SUPERCOOLER -> ParticleTypes.SNOWFLAKE;
            case Processors.SUBATOMIC_LIQUIFIER -> ParticleTypes.REVERSE_PORTAL;
            case Processors.IRRADIATOR -> ParticleTypes.HAPPY_VILLAGER;
            case Processors.LEACHER -> ParticleTypes.BUBBLE_POP;
            case Processors.ANALYZER -> ParticleTypes.WAX_OFF;
            case Processors.CREATIVE_PARTICLE_SOURCE -> ParticleTypes.END_ROD;
            default -> ParticleTypes.SMOKE;
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(POWERED, false);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        if(CODEC == null) {
            CODEC = simpleCodec((BlockBehaviour.Properties props) -> new UniversalProcessorBlock(props, name));
        }
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModEntries.get(name).blockEntity().get().create(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    private boolean isCustomModel() {
        ModEntry entry = ModEntries.get(name);
        return entry != null && entry.customModel();
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacentBlockState, Direction side) {
        if (isCustomModel()) return false;
        return super.skipRendering(state, adjacentBlockState, side);
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state) {
        if (isCustomModel()) return Shapes.empty();
        return super.getOcclusionShape(state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            if (!ModEntries.isEnabled(name)) {
                return InteractionResult.SUCCESS;
            }
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof UniversalProcessorBE) {
                serverPlayer.openMenu((UniversalProcessorBE) be, pos);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return (lvl, pos, st, be) -> {
                if (be instanceof GlobalBlockEntity gBE) {
                    gBE.clientTick();
                }
            };
        } else {
            return (lvl, pos, st, be) -> {
                if (be instanceof GlobalBlockEntity gBE) {
                    gBE.serverTick();
                }
            };
        }
    }

    @Override
    public void addTooltip(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        tooltipComponents.accept(__("processor.description." + BuiltInRegistries.ITEM.getKey(asItem()).getPath()).withStyle(ChatFormatting.GOLD));
    }
}
