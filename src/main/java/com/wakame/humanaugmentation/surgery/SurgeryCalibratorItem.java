package com.wakame.humanaugmentation.surgery;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class SurgeryCalibratorItem extends Item {
    public SurgeryCalibratorItem(Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return operate(context.getLevel(), context.getClickedPos(), context.getPlayer())
                ? InteractionResult.sidedSuccess(context.getLevel().isClientSide()) : InteractionResult.PASS;
    }

    static boolean operate(Level level, BlockPos pos, Player player) {
        if (player == null || !(level.getBlockState(pos).getBlock() instanceof SurgeryTableBlock)) return false;
        if (level.isClientSide()) return true;
        if (SurgerySession.isOccupied(level, pos)) {
            tell(player, "surgery_table_occupied");
        } else if (!(level.getBlockEntity(pos) instanceof SurgeryTableBlockEntity table)) {
            tell(player, "surgery_calibration_missing");
        } else if (player.isShiftKeyDown()) {
            table.clearCalibration();
            tell(player, "surgery_calibration_cleared");
        } else if (table.calibrate(level)) {
            tell(player, "surgery_calibration_success", table.calibratedTier());
        } else {
            showFault(level, pos, player);
        }
        return true;
    }

    static void showFault(Level level, BlockPos pos, Player player) {
        var fault = SurgeryMultiblock.firstFault(level, pos);
        if (fault == null) {
            tell(player, "surgery_invalid_structure");
            return;
        }
        var part = Component.translatable("message.humanaugmentation.surgery_part."
                + fault.part().name().toLowerCase(Locale.ROOT));
        tell(player, "surgery_calibration_fault", part, fault.pos().getX(), fault.pos().getY(), fault.pos().getZ());
    }

    private static void tell(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.humanaugmentation." + key, args), true);
    }
}
