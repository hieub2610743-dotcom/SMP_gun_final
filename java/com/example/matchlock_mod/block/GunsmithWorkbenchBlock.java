package com.example.matchlock_mod.block;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.block.entity.GunsmithWorkbenchBlockEntity;
import com.example.matchlock_mod.screen.GunsmithWorkbenchScreenHandler;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class GunsmithWorkbenchBlock extends BlockWithEntity {
    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 16.0, 16.0);

    public GunsmithWorkbenchBlock(Settings settings) {
        super(settings);
        this.setDefaultState(this.stateManager.getDefaultState().with(FACING, Direction.NORTH));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public ItemStack getPickStack(BlockView world, BlockPos pos, BlockState state) {
        return new ItemStack(MatchlockMod.GUNSMITH_WORKBENCH_ITEM);
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new GunsmithWorkbenchBlockEntity(pos, state);
    }

    public static BlockPos getOffsetPos(BlockPos masterPos, Direction facing, int dx, int dz) {
        Direction right = facing.rotateYClockwise();
        Direction back = facing.getOpposite();
        return masterPos.offset(right, dx).offset(back, dz);
    }

    @Nullable
    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        World world = ctx.getWorld();
        BlockPos masterPos = ctx.getBlockPos();
        Direction facing = ctx.getHorizontalPlayerFacing().getOpposite();

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                BlockPos target = getOffsetPos(masterPos, facing, dx, dz);
                if (!world.isInBuildLimit(target)
                    || !world.getWorldBorder().contains(target)
                    || !world.getBlockState(target).canReplace(ctx)) {
                    return null;
                }
            }
        }
        return this.getDefaultState().with(FACING, facing);
    }

    @Override
    public void onPlaced(
        World world,
        BlockPos pos,
        BlockState state,
        @Nullable LivingEntity placer,
        ItemStack itemStack
    ) {
        super.onPlaced(world, pos, state, placer, itemStack);
        if (world.isClient) {
            return;
        }
        Direction facing = state.get(FACING);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                BlockPos target = getOffsetPos(pos, facing, dx, dz);
                BlockState partState = MatchlockMod.GUNSMITH_WORKBENCH_PART_BLOCK.getDefaultState()
                    .with(GunsmithWorkbenchPartBlock.FACING, facing)
                    .with(GunsmithWorkbenchPartBlock.PART_X, dx + 1)
                    .with(GunsmithWorkbenchPartBlock.PART_Z, dz);
                world.setBlockState(target, partState, Block.NOTIFY_ALL);
            }
        }
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (!world.isClient) {
                Direction facing = state.get(FACING);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0) {
                            continue;
                        }
                        BlockPos target = getOffsetPos(pos, facing, dx, dz);
                        if (world.getBlockState(target).isOf(MatchlockMod.GUNSMITH_WORKBENCH_PART_BLOCK)) {
                            world.setBlockState(target, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL | Block.SKIP_DROPS);
                        }
                    }
                }
            }
            super.onStateReplaced(state, world, pos, newState, moved);
        }
    }

    @Override
    public ActionResult onUse(
        BlockState state,
        World world,
        BlockPos pos,
        PlayerEntity player,
        Hand hand,
        BlockHitResult hit
    ) {
        return openWorkbenchScreen(world, pos, player);
    }

    public static ActionResult openWorkbenchScreen(World world, BlockPos masterPos, PlayerEntity player) {
        if (!world.isClient) {
            player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (syncId, inv, p) -> new GunsmithWorkbenchScreenHandler(
                    syncId, inv, ScreenHandlerContext.create(world, masterPos)
                ),
                Text.translatable("container.matchlock_mod.gunsmith_workbench")
            ));
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(FACING)));
    }
}
