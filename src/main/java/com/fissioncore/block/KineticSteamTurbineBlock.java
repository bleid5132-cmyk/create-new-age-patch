package com.fissioncore.block;

import com.fissioncore.blockentity.KineticSteamTurbineBlockEntity;
import com.fissioncore.registry.ModBlockEntities;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Create-compatible steam turbine: the shaft sticks out of the FACING side; steam enters from any other side. */
public class KineticSteamTurbineBlock extends DirectionalKineticBlock implements IBE<KineticSteamTurbineBlockEntity> {
    public KineticSteamTurbineBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(FACING);
    }

    @Override
    public Class<KineticSteamTurbineBlockEntity> getBlockEntityClass() {
        return KineticSteamTurbineBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends KineticSteamTurbineBlockEntity> getBlockEntityType() {
        return ModBlockEntities.KINETIC_STEAM_TURBINE.get();
    }
}
