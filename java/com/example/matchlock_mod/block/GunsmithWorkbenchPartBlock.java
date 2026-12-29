package com.example.matchlock_mod.block;

import com.example.matchlock_mod.MatchlockMod;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

public class GunsmithWorkbenchPartBlock extends Block {
    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    // part_x: 0 = left (-1), 1 = center (0), 2 = right (+1)
    public static final IntProperty PART_X = IntProperty.of("part_x", 0, 2);
    // part_z: 0 = front (0), 1 = back (+1)
    public static final IntProperty PART_Z = IntProperty.of("part_z", 0, 1);

    private static final VoxelShape SHAPE = Block.createCuboidShape(0.0, 0.0, 0.0, 16.0, 16.0, 16.0);

    public GunsmithWorkbenchPartBlock(Settings settings) {
        super(settings);
        this.setDefaultState(
            this.stateManager.getDefaultState()
                .with(FACING, Direction.NORTH)
                .with(PART_X, 1)
                .with(PART_Z, 1)
        );
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART_X, PART_Z);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.INVISIBLE;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    public static BlockPos getMasterPos(BlockPos partPos, BlockState state) {
        Direction facing = state.get(FACING);
        int dx = state.get(PART_X) - 1;
        int dz = state.get(PART_Z);
        Direction right = facing.rotateYClockwise();
        Direction back = facing.getOpposite();
        return partPos.offset(right, -dx).offset(back, -dz);
    }

    @Override
    public ItemStack getPickStack(BlockView world, BlockPos pos, BlockState state) {
        return new ItemStack(MatchlockMod.GUNSMITH_WORKBENCH_ITEM);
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
        BlockPos masterPos = getMasterPos(pos, state);
        BlockState masterState = world.getBlockState(masterPos);
        if (masterState.isOf(MatchlockMod.GUNSMITH_WORKBENCH_BLOCK)) {
            return GunsmithWorkbenchBlock.openWorkbenchScreen(world, masterPos, player);
        }
        return ActionResult.PASS;
    }

    @Override
    public void onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (!world.isClient) {
            BlockPos masterPos = getMasterPos(pos, state);
            if (world.getBlockState(masterPos).isOf(MatchlockMod.GUNSMITH_WORKBENCH_BLOCK)) {
                world.breakBlock(masterPos, !player.isCreative());
            }
        }
        super.onBreak(world, pos, state, player);
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock()) && !world.isClient) {
            BlockPos masterPos = getMasterPos(pos, state);
            if (world.getBlockState(masterPos).isOf(MatchlockMod.GUNSMITH_WORKBENCH_BLOCK)) {
                world.breakBlock(masterPos, true);
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }
}
