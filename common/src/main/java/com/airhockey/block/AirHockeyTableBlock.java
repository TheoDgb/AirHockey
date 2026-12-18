package com.airhockey.block;

import com.airhockey.AirHockey;
import com.airhockey.game.TableSpec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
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
 * Petite table de 3 x 2 blocs (la grande est {@link DoublesTableBlock}). « along » avance dans la
 * direction FACING (celle du regard du poseur), « across » va vers sa droite. La partie est stockée
 * dans le morceau central.
 */
public class AirHockeyTableBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty ALONG = IntegerProperty.create("along", 0, 2);
    public static final IntegerProperty ACROSS = IntegerProperty.create("across", 0, 1);

    public static final EnumProperty<TableSkin> SKIN = EnumProperty.create("skin", TableSkin.class);

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 15, 16);

    public AirHockeyTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any()
                .setValue(FACING, Direction.NORTH)
                .setValue(along(), 0)
                .setValue(across(), 0)
                .setValue(SKIN, TableSkin.CLASSIC));
    }

    public TableSpec spec() {
        return TableSpec.DUEL;
    }

    // Appelées par le constructeur parent : elles ne doivent renvoyer que des constantes.
    protected IntegerProperty along() {
        return ALONG;
    }

    protected IntegerProperty across() {
        return ACROSS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, along(), across(), SKIN);
    }

    // ---- Multi-blocs ----

    private static BlockPos partPos(BlockPos origin, Direction facing, int along, int across) {
        return origin.relative(facing, along).relative(facing.getClockWise(), across);
    }

    private BlockPos origin(BlockPos pos, BlockState state) {
        return partPos(pos, state.getValue(FACING), -state.getValue(along()), -state.getValue(across()));
    }

    public boolean isMain(BlockState state) {
        return state.getValue(along()) == spec().mainAlong() && state.getValue(across()) == spec().mainAcross();
    }

    public BlockPos mainPos(BlockPos pos, BlockState state) {
        return partPos(origin(pos, state), state.getValue(FACING), spec().mainAlong(), spec().mainAcross());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection();
        Level level = context.getLevel();
        BlockState placed = defaultBlockState().setValue(FACING, facing).setValue(across(), spec().mainAcross());
        BlockPos origin = origin(context.getClickedPos(), placed);
        for (int along = 0; along < spec().along(); along++) {
            for (int across = 0; across < spec().across(); across++) {
                BlockPos part = partPos(origin, facing, along, across);
                if (!level.getBlockState(part).canBeReplaced(context)) return null;
            }
        }
        return placed;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        if (level.isClientSide()) return;
        BlockPos origin = origin(pos, state);
        for (int along = 0; along < spec().along(); along++) {
            for (int across = 0; across < spec().across(); across++) {
                BlockPos part = partPos(origin, state.getValue(FACING), along, across);
                if (part.equals(pos)) continue;
                level.setBlock(part, state.setValue(along(), along).setValue(across(), across), 3);
            }
        }
    }

    /** Si un morceau voisin disparaît, ce morceau disparaît aussi : toute la table suit. */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        Direction facing = state.getValue(FACING);
        int along = state.getValue(along());
        int across = state.getValue(across());
        if (direction == facing) along++;
        else if (direction == facing.getOpposite()) along--;
        else if (direction == facing.getClockWise()) across++;
        else if (direction == facing.getCounterClockWise()) across--;
        else return super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);

        boolean insideTable = along >= 0 && along < spec().along() && across >= 0 && across < spec().across();
        if (insideTable && !isPart(neighbourState, facing, along, across)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);
    }

    /** Le skin est volontairement ignoré : pendant un changement, les morceaux diffèrent un instant. */
    private boolean isPart(BlockState state, Direction facing, int along, int across) {
        return state.is(this) && state.getValue(FACING) == facing
                && state.getValue(along()) == along && state.getValue(across()) == across;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // En créatif, on retire d'abord le seul morceau qui donne l'objet (35 = sans butin).
        if (!level.isClientSide() && player.isCreative() && !isMain(state)) {
            BlockPos main = mainPos(pos, state);
            if (level.getBlockState(main).is(this)) {
                level.setBlock(main, Blocks.AIR.defaultBlockState(), 35);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** Une seule table rendue, quel que soit le morceau cassé. */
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

    // ---- Skins ----

    /** Clic droit avec l'objet d'un skin : toute la table change. Pendant une partie, le clic sert à s'asseoir. */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        TableSkin skin = TableSkin.fromItem(stack);
        if (skin == null || skin == state.getValue(SKIN)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        // Le client ne sait pas si la table est occupée : il laisse le serveur décider.
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(mainPos(pos, state)) instanceof AirHockeyBlockEntity table && table.occupied()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        BlockPos origin = origin(pos, state);
        for (int along = 0; along < spec().along(); along++) {
            for (int across = 0; across < spec().across(); across++) {
                BlockPos part = partPos(origin, state.getValue(FACING), along, across);
                BlockState current = level.getBlockState(part);
                // 18 = prévenir les clients, sans mise à jour de forme des voisins.
                if (current.is(this)) level.setBlock(part, current.setValue(SKIN, skin), 18);
            }
        }
        stack.consume(1, player);
        level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                SoundEvent.createVariableRangeEvent(AirHockey.id("skin")), SoundSource.BLOCKS, 0.8F, 1.2F);
        return InteractionResult.SUCCESS;
    }

    // ---- Redstone : impulsion à chaque but ----

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(mainPos(pos, state)) instanceof AirHockeyBlockEntity table
                ? table.signalAt(state.getValue(along())) : 0;
    }

    /** Prévient ce qui entoure chaque morceau de table que le signal a changé. */
    void notifyNeighbours(Level level, BlockPos main, BlockState mainState) {
        BlockPos origin = origin(main, mainState);
        for (int along = 0; along < spec().along(); along++) {
            for (int across = 0; across < spec().across(); across++) {
                level.updateNeighborsAt(partPos(origin, mainState.getValue(FACING), along, across), this);
            }
        }
    }

    // ---- Apparence ----

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    // ---- Partie ----

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(mainPos(pos, state)) instanceof AirHockeyBlockEntity table) {
            table.trySit(serverPlayer, hit.getLocation());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isMain(state) ? new AirHockeyBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null
                : createTickerHelper(type, AirHockey.TABLE_ENTITY.get(), AirHockeyBlockEntity::serverTick);
    }
}
