package com.wakame.humanaugmentation.surgery;

import com.wakame.humanaugmentation.HumanAugmentation;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = HumanAugmentation.MOD_ID)
public final class SurgerySession {
    private record Patient(ServerLevel level, BlockPos table, Direction facing,
                           Pose previousPose, boolean previousNoGravity, float health) {}
    private static final Map<UUID, Patient> PATIENTS = new HashMap<>();

    private SurgerySession() {}

    static boolean isOccupied(Level level, BlockPos pos) {
        return PATIENTS.values().stream().anyMatch(patient ->
                patient.level() == level && patient.table().equals(pos));
    }

    public static boolean enter(ServerPlayer player, BlockPos tablePos) {
        if (isPatient(player) || isOccupied(player.level(), tablePos)) return false;
        Patient patient = new Patient(player.serverLevel(), tablePos.immutable(),
                SurgeryMultiblock.facing(player.level(), tablePos), player.getForcedPose(),
                player.isNoGravity(), player.getHealth());
        PATIENTS.put(player.getUUID(), patient);
        positionPatient(player, patient, true);
        return true;
    }

    public static boolean isPatient(ServerPlayer player) {
        return PATIENTS.containsKey(player.getUUID());
    }

    public static boolean isAt(ServerPlayer player, BlockPos pos) {
        Patient patient = PATIENTS.get(player.getUUID());
        return patient != null && patient.level() == player.level() && patient.table().equals(pos);
    }

    public static void exit(ServerPlayer player) {
        Patient patient = PATIENTS.remove(player.getUUID());
        if (patient == null) return;
        player.setForcedPose(patient.previousPose());
        player.setNoGravity(patient.previousNoGravity());
        player.setDeltaMovement(0.0, 0.0, 0.0);
        if (!player.isAlive() || patient.level() != player.level()) return;
        BlockPos doorway = SurgeryMultiblock.doorway(patient.table(), patient.facing());
        if (player.level().getBlockState(doorway.above()).isAir()
                && player.level().getBlockState(doorway.above(2)).isAir()) {
            player.teleportTo(doorway.getX() + 0.5, doorway.getY() + 1.0, doorway.getZ() + 0.5);
        }
    }

    private static void positionPatient(ServerPlayer player, Patient patient, boolean entering) {
        BlockPos table = patient.table();
        double x = table.getX() + 0.5;
        double y = table.getY() + 1.05;
        double z = table.getZ() + 0.5;
        if (entering || player.distanceToSqr(x, y, z) > 0.01) player.teleportTo(x, y, z);
        if (entering) {
            player.setYRot(patient.facing().toYRot());
            player.setXRot(0.0F);
            player.setForcedPose(Pose.SWIMMING);
            player.setNoGravity(true);
        }
        player.setDeltaMovement(0.0, 0.0, 0.0);
        player.fallDistance = 0.0F;
    }

    @SubscribeEvent
    public static void playerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Patient patient = PATIENTS.get(player.getUUID());
        if (patient == null) return;
        if (!(player.containerMenu instanceof SurgeryMenu menu) || !menu.stillValid(player)
                || player.getHealth() < patient.health()) {
            player.closeContainer();
            exit(player);
            return;
        }
        if (player.getHealth() > patient.health()) {
            PATIENTS.put(player.getUUID(), new Patient(patient.level(), patient.table(), patient.facing(),
                    patient.previousPose(), patient.previousNoGravity(), player.getHealth()));
        }
        positionPatient(player, patient, false);
    }

    @SubscribeEvent
    public static void playerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) exit(player);
    }
}
