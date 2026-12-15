package com.wakame.humanaugmentation.surgery;

import com.wakame.humanaugmentation.HumanAugmentation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

@EventBusSubscriber(modid = HumanAugmentation.MOD_ID)
public final class SurgeryCabinEvents {
    private SurgeryCabinEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCabinPartBroken(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var state = event.getState();
        if (!(state.getBlock() instanceof SurgeryTableBlock)
                && !SurgeryMultiblock.isCabinComponent(state)) return;
        BlockPos broken = event.getPos();
        for (BlockPos candidate : BlockPos.betweenClosed(broken.offset(-1, -3, -1), broken.offset(1, 0, 1))) {
            if (level.hasChunkAt(candidate)
                    && level.getBlockEntity(candidate) instanceof SurgeryTableBlockEntity table) {
                table.clearCalibration();
            }
        }
    }
}
