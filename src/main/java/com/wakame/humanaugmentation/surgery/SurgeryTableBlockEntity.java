package com.wakame.humanaugmentation.surgery;

import com.wakame.humanaugmentation.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class SurgeryTableBlockEntity extends BlockEntity {
    private int calibratedTier;
    private Direction calibratedFacing;

    public SurgeryTableBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SURGERY_TABLE.get(), pos, state);
    }

    boolean calibrate(Level level) {
        int tier = SurgeryMultiblock.tier(level, worldPosition);
        if (tier == 0) return false;
        calibratedTier = tier;
        calibratedFacing = getBlockState().getValue(SurgeryTableBlock.FACING);
        setChanged();
        return true;
    }

    int calibratedTier() { return calibratedTier; }

    void clearCalibration() {
        if (calibratedTier == 0) return;
        calibratedTier = 0;
        calibratedFacing = null;
        setChanged();
    }

    boolean ready(Level level) {
        if (calibratedTier == 0 || calibratedFacing == null || !SurgeryMultiblock.areaLoaded(level, worldPosition)) return false;
        if (calibratedFacing != getBlockState().getValue(SurgeryTableBlock.FACING)
                || calibratedTier != SurgeryMultiblock.tier(level, worldPosition)) {
            clearCalibration();
            return false;
        }
        return true;
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, SurgeryTableBlockEntity table) {
        if (table.calibratedTier == 0 || (level.getGameTime() + pos.asLong()) % 5 != 0) return;
        table.ready(level);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("calibrated_tier", calibratedTier);
        if (calibratedFacing != null) tag.putString("calibrated_facing", calibratedFacing.getName());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        calibratedFacing = Direction.byName(tag.getString("calibrated_facing"));
        calibratedTier = calibratedFacing == null ? 0 : Math.clamp(tag.getInt("calibrated_tier"), 0, 5);
    }
}
