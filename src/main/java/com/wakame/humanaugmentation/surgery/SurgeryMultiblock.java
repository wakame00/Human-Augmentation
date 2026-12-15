package com.wakame.humanaugmentation.surgery;

import com.wakame.humanaugmentation.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class SurgeryMultiblock {
    public enum Part { UNLOADED, TABLE, ARM, POWER, POWER_FACING, FRAME, ENTRANCE, INTERIOR, PRECISION, LIFE_SUPPORT, NEURAL }

    public record Fault(Part part, BlockPos pos) {}

    public static boolean areaLoaded(Level level, BlockPos table) {
        return level.hasChunkAt(table.offset(-1, 0, -1)) && level.hasChunkAt(table.offset(-1, 0, 1))
                && level.hasChunkAt(table.offset(1, 0, -1)) && level.hasChunkAt(table.offset(1, 0, 1));
    }

    public static int tier(Level level, BlockPos table) {
        if (!areaLoaded(level, table)) return 0;
        int intended = componentTier(level, table, Component.TABLE);
        if (intended == 0) return 0;
        Direction facing = facing(level, table);
        int maxTier = Math.min(intended,
                Math.min(componentTier(level, local(table, facing, 1, 0, 0), Component.ARM),
                        componentTier(level, local(table, facing, -1, 0, 0), Component.ARM)));
        for (int tier = maxTier; tier > 0; tier--) {
            if (check(level, table, facing, tier) == null) return tier;
        }
        return 0;
    }

    /** Reports the first invalid part in the layout specified by the table tier. */
    public static Fault firstFault(Level level, BlockPos table) {
        if (!areaLoaded(level, table)) return new Fault(Part.UNLOADED, table);
        int intended = componentTier(level, table, Component.TABLE);
        return intended == 0 ? new Fault(Part.TABLE, table) : check(level, table, facing(level, table), intended);
    }

    private static Fault check(Level level, BlockPos table, Direction facing, int tier) {
        for (int x : new int[]{-1, 1}) {
            BlockPos pos = local(table, facing, x, 0, 0);
            if (componentTier(level, pos, Component.ARM) < tier) return new Fault(Part.ARM, pos);
        }
        BlockPos powerPos = local(table, facing, 0, 0, -1);
        if (!(level.getBlockEntity(powerPos) instanceof CombustionPowerInputBlockEntity input)) {
            return new Fault(Part.POWER, powerPos);
        }
        if (input.getBlockState().getValue(CombustionPowerInputBlock.FACING) != facing) {
            return new Fault(Part.POWER_FACING, powerPos);
        }
        for (int y = 1; y <= 2; y++) {
            BlockPos interior = table.above(y);
            BlockPos entrance = local(table, facing, 0, y, 1);
            if (!level.getBlockState(interior).isAir()) return new Fault(Part.INTERIOR, interior);
            if (!level.getBlockState(entrance).isAir()) return new Fault(Part.ENTRANCE, entrance);
        }
        // Floor around the patient bed. The south-center frame is the doorway threshold.
        for (int x = -1; x <= 1; x++) {
            for (int z : new int[]{-1, 1}) {
                if (x == 0 && z == -1) continue; // Power input.
                BlockPos pos = local(table, facing, x, 0, z);
                if (componentTier(level, pos, Component.FRAME) < tier) return new Fault(Part.FRAME, pos);
            }
        }
        for (int y = 1; y <= 2; y++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    if (x == 0 && z >= 0) continue; // Interior and entrance checked above.
                    BlockPos pos = local(table, facing, x, y, z);
                    var state = level.getBlockState(pos);
                    if (tier >= 2 && x == 0 && y == 1 && z == -1) {
                        if (!state.is(ModBlocks.PRECISION_CONTROL_MODULE.get())) return new Fault(Part.PRECISION, pos);
                    } else if (tier >= 3 && x == 0 && y == 2 && z == -1) {
                        if (!state.is(ModBlocks.LIFE_SUPPORT_MODULE.get())) return new Fault(Part.LIFE_SUPPORT, pos);
                    } else if (tier >= 4 && x == -1 && y == 2 && z == -1) {
                        if (!state.is(ModBlocks.NEURAL_CONTROL_MODULE.get())) return new Fault(Part.NEURAL, pos);
                    } else if (componentTier(level, pos, Component.FRAME) < tier) {
                        return new Fault(Part.FRAME, pos);
                    }
                }
            }
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos pos = local(table, facing, x, 3, z);
                if (componentTier(level, pos, Component.FRAME) < tier) return new Fault(Part.FRAME, pos);
            }
        }
        return null;
    }

    public static CombustionPowerInputBlockEntity powerInput(Level level, BlockPos table) {
        BlockPos inputPos = local(table, facing(level, table), 0, 0, -1);
        if (!(level.getBlockEntity(inputPos) instanceof CombustionPowerInputBlockEntity input)) return null;
        return input.getBlockState().getValue(CombustionPowerInputBlock.FACING) == facing(level, table) ? input : null;
    }

    public static int specialistCount(Level level, BlockPos table) {
        int tier = tier(level, table);
        if (tier < 2) return 0;
        Direction facing = facing(level, table);
        int count = level.getBlockState(local(table, facing, 0, 1, -1))
                .is(ModBlocks.PRECISION_CONTROL_MODULE.get()) ? 1 : 0;
        if (tier >= 3 && level.getBlockState(local(table, facing, 0, 2, -1))
                .is(ModBlocks.LIFE_SUPPORT_MODULE.get())) count++;
        if (tier >= 4 && level.getBlockState(local(table, facing, -1, 2, -1))
                .is(ModBlocks.NEURAL_CONTROL_MODULE.get())) count++;
        return count;
    }

    public static Direction facing(Level level, BlockPos table) {
        BlockState state = level.getBlockState(table);
        return state.hasProperty(SurgeryTableBlock.FACING) ? state.getValue(SurgeryTableBlock.FACING) : Direction.NORTH;
    }

    public static BlockPos local(BlockPos origin, Direction facing, int x, int y, int z) {
        return origin.relative(facing.getClockWise(), x).relative(facing.getOpposite(), z).above(y);
    }

    public static BlockPos doorway(BlockPos table, Direction facing) {
        return local(table, facing, 0, 0, 1);
    }

    private static int componentTier(Level level, BlockPos pos, Component component) {
        var state = level.getBlockState(pos);
        return switch (component) {
            case TABLE -> state.is(ModBlocks.SURGERY_TABLE_T5.get()) ? 5
                    : state.is(ModBlocks.SURGERY_TABLE_T4.get()) ? 4
                    : state.is(ModBlocks.SURGERY_TABLE_T3.get()) ? 3
                    : state.is(ModBlocks.SURGERY_TABLE_T2.get()) ? 2
                    : state.is(ModBlocks.SURGERY_TABLE.get()) ? 1 : 0;
            case ARM -> state.is(ModBlocks.SURGICAL_ARM_T5.get()) ? 5
                    : state.is(ModBlocks.SURGICAL_ARM_T4.get()) ? 4
                    : state.is(ModBlocks.SURGICAL_ARM_T3.get()) ? 3
                    : state.is(ModBlocks.SURGICAL_ARM_T2.get()) ? 2
                    : state.is(ModBlocks.SURGICAL_ARM.get()) ? 1 : 0;
            case FRAME -> state.is(ModBlocks.MEDICAL_FRAME_T5.get()) ? 5
                    : state.is(ModBlocks.MEDICAL_FRAME_T4.get()) ? 4
                    : state.is(ModBlocks.MEDICAL_FRAME_T3.get()) ? 3
                    : state.is(ModBlocks.MEDICAL_FRAME_T2.get()) ? 2
                    : state.is(ModBlocks.MEDICAL_FRAME.get()) ? 1 : 0;
        };
    }

    static boolean isCabinComponent(BlockState state) {
        return state.is(ModBlocks.COMBUSTION_POWER_INPUT.get()) || state.is(ModBlocks.PRECISION_CONTROL_MODULE.get())
                || state.is(ModBlocks.LIFE_SUPPORT_MODULE.get()) || state.is(ModBlocks.NEURAL_CONTROL_MODULE.get())
                || state.is(ModBlocks.SURGICAL_ARM.get()) || state.is(ModBlocks.SURGICAL_ARM_T2.get())
                || state.is(ModBlocks.SURGICAL_ARM_T3.get()) || state.is(ModBlocks.SURGICAL_ARM_T4.get())
                || state.is(ModBlocks.SURGICAL_ARM_T5.get()) || state.is(ModBlocks.MEDICAL_FRAME.get())
                || state.is(ModBlocks.MEDICAL_FRAME_T2.get()) || state.is(ModBlocks.MEDICAL_FRAME_T3.get())
                || state.is(ModBlocks.MEDICAL_FRAME_T4.get()) || state.is(ModBlocks.MEDICAL_FRAME_T5.get());
    }

    private enum Component { TABLE, ARM, FRAME }

    private SurgeryMultiblock() {}
}
