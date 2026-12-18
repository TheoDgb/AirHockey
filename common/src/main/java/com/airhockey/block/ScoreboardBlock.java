package com.airhockey.block;

import com.airhockey.AirHockey;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Panneau de classement mural de 3 x 2 blocs. FACING est le côté qu'on regarde ; « column » va de gauche
 * à droite pour celui qui regarde, « row » de bas en haut. Le contenu est stocké dans (1, 0).
 */
public class ScoreboardBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<TableSkin> SKIN = AirHockeyTableBlock.SKIN;
    public static final IntegerProperty COLUMN = IntegerProperty.create("column", 0, 2);
    public static final IntegerProperty ROW = IntegerProperty.create("row", 0, 1);

    private static final VoxelShape NORTH = Block.box(0, 0, 13, 16, 16, 16);
    private static final VoxelShape SOUTH = Block.box(0, 0, 0, 16, 16, 3);
    private static final VoxelShape WEST = Block.box(13, 0, 0, 16, 16, 16);
    private static final VoxelShape EAST = Block.box(0, 0, 0, 3, 16, 16);

    public ScoreboardBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any()
                .setValue(FACING, Direction.NORTH)
                .setValue(COLUMN, 1)
                .setValue(ROW, 0)
                .setValue(SKIN, TableSkin.CLASSIC));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COLUMN, ROW, SKIN);
    }

    // ---- Multi-blocs ----

    /** La droite de celui qui regarde le panneau. */
    private static Direction right(BlockState state) {
        return state.getValue(FACING).getCounterClockWise();
    }

    private static BlockPos partPos(BlockPos main, BlockState state, int column, int row) {
        return main.relative(right(state), column - 1).above(row);
    }

    private static boolean isMain(BlockState state) {
        return state.getValue(COLUMN) == 1 && state.getValue(ROW) == 0;
    }

    private static BlockPos mainPos(BlockPos pos, BlockState state) {
        return pos.relative(right(state), 1 - state.getValue(COLUMN)).below(state.getValue(ROW));
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (face.getAxis().isVertical()) face = context.getHorizontalDirection().getOpposite();
        BlockState state = defaultBlockState().setValue(FACING, face);
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 2; row++) {
                BlockPos part = partPos(context.getClickedPos(), state, column, row);
                if (!context.getLevel().getBlockState(part).canBeReplaced(context)) return null;
            }
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        if (level.isClientSide()) return;
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 2; row++) {
                if (column == 1 && row == 0) continue;
                level.setBlock(partPos(pos, state, column, row), state.setValue(COLUMN, column).setValue(ROW, row), 3);
            }
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        int column = state.getValue(COLUMN);
        int row = state.getValue(ROW);
        if (direction == right(state)) column++;
        else if (direction == right(state).getOpposite()) column--;
        else if (direction == Direction.UP) row++;
        else if (direction == Direction.DOWN) row--;
        else return super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);

        boolean inside = column >= 0 && column <= 2 && row >= 0 && row <= 1;
        boolean present = neighbourState.is(this) && neighbourState.getValue(FACING) == state.getValue(FACING)
                && neighbourState.getValue(COLUMN) == column && neighbourState.getValue(ROW) == row;
        if (inside && !present) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // En créatif, on retire d'abord le seul morceau qui donne l'objet (35 = sans butin).
        if (!level.isClientSide() && player.isCreative() && !isMain(state)) {
            BlockPos main = mainPos(pos, state);
            if (level.getBlockState(main).is(this)) level.setBlock(main, Blocks.AIR.defaultBlockState(), 35);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (!isMain(state)) return List.of();
        List<ItemStack> drops = super.getDrops(state, params);
        for (ItemStack stack : drops) {
            if (stack.getItem() == asItem()) state.getValue(SKIN).writeTo(stack, getName());
        }
        return drops;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        ItemStack stack = super.getCloneItemStack(level, pos, state, includeData);
        state.getValue(SKIN).writeTo(stack, getName());
        return stack;
    }

    // ---- Apparence ----

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    // ---- Utilisation ----

    /** Mêmes objets que pour les tables. */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        TableSkin skin = TableSkin.fromItem(stack);
        if (skin == null || skin == state.getValue(SKIN)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        BlockPos main = mainPos(pos, state);
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 2; row++) {
                BlockPos part = partPos(main, state, column, row);
                BlockState current = level.getBlockState(part);
                // 18 = prévenir les clients, sans mise à jour de forme des voisins.
                if (current.is(this)) level.setBlock(part, current.setValue(SKIN, skin), 18);
            }
        }
        stack.consume(1, player);
        level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                SoundEvent.createVariableRangeEvent(AirHockey.id("skin")), SoundSource.BLOCKS, 0.8F, 1.2F);
        return InteractionResult.SUCCESS;
    }

    /** Clic droit : passe du 1 contre 1 au 2 contre 2. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(mainPos(pos, state)) instanceof ScoreboardBlockEntity board) {
            board.toggleMode();
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isMain(state) ? new ScoreboardBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null
                : createTickerHelper(type, AirHockey.SCOREBOARD_ENTITY.get(), ScoreboardBlockEntity::serverTick);
    }
}
