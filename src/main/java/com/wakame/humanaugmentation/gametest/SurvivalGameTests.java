package com.wakame.humanaugmentation.gametest;

import com.mojang.authlib.GameProfile;
import com.wakame.humanaugmentation.HumanAugmentation;
import com.wakame.humanaugmentation.body.BodyRegion;
import com.wakame.humanaugmentation.body.BodySlot;
import com.wakame.humanaugmentation.registry.ModAttachments;
import com.wakame.humanaugmentation.registry.ModBlocks;
import com.wakame.humanaugmentation.registry.ModDataComponents;
import com.wakame.humanaugmentation.registry.ModItems;
import com.wakame.humanaugmentation.dna.DnaAnalyzerBlockEntity;
import com.wakame.humanaugmentation.dna.DnaAnalyzerMenu;
import com.wakame.humanaugmentation.dna.DnaRegistry;
import com.wakame.humanaugmentation.surgery.CombustionPowerInputBlock;
import com.wakame.humanaugmentation.surgery.CombustionPowerInputBlockEntity;
import com.wakame.humanaugmentation.surgery.SurgeryMenu;
import com.wakame.humanaugmentation.surgery.SurgeryMultiblock;
import com.wakame.humanaugmentation.surgery.SurgerySession;
import com.wakame.humanaugmentation.surgery.SurgeryTableBlock;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(HumanAugmentation.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurvivalGameTests {
    private SurvivalGameTests() {}

    @GameTest(template = "qa_cabin")
    public static void recipeRegistry(GameTestHelper test) {
        var recipes = test.getLevel().getRecipeManager();
        for (String id : new String[]{"surgery_table", "combustion_power_input", "dna_analyzer", "dna_extraction_reagent", "surgery_table_t5", "surgery_calibrator"}) {
            test.assertTrue(recipes.byKey(HumanAugmentation.id(id)).isPresent(), "Recipe not loaded: " + id);
        }
        test.succeed();
    }

    @GameTest(template = "qa_cabin")
    public static void cabinRotationAndBreakage(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos table = test.absolutePos(new BlockPos(3, 1, 3));
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            buildCabin(level, table, facing);
            test.assertTrue(SurgeryMultiblock.tier(level, table) == 5, "T5 cabin not recognized facing " + facing);
            BlockPos generator = SurgeryMultiblock.local(table, facing, 0, 0, -1);
            level.setBlockAndUpdate(generator, ModBlocks.COMBUSTION_POWER_INPUT.get().defaultBlockState()
                    .setValue(CombustionPowerInputBlock.FACING, facing.getOpposite()));
            test.assertTrue(SurgeryMultiblock.tier(level, table) == 0, "Backwards power input accepted " + facing);
            level.setBlockAndUpdate(generator, ModBlocks.COMBUSTION_POWER_INPUT.get().defaultBlockState()
                    .setValue(CombustionPowerInputBlock.FACING, facing));
            level.setBlockAndUpdate(SurgeryMultiblock.doorway(table, facing).above(), Blocks.STONE.defaultBlockState());
            test.assertTrue(SurgeryMultiblock.tier(level, table) == 0, "Blocked doorway accepted " + facing);
            level.setBlockAndUpdate(SurgeryMultiblock.doorway(table, facing).above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(table.above(3), Blocks.AIR.defaultBlockState());
            test.assertTrue(SurgeryMultiblock.tier(level, table) == 0, "Broken roof accepted " + facing);
        }
        test.succeed();
    }

    private static void buildCabin(ServerLevel level, BlockPos table, Direction facing) {
        Block frame = ModBlocks.MEDICAL_FRAME_T5.get();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int y = 0; y <= 3; y++) {
                    boolean open = y == 1 || y == 2;
                    open &= x == 0 && z >= 0;
                    level.setBlockAndUpdate(SurgeryMultiblock.local(table, facing, x, y, z),
                            (open ? Blocks.AIR : frame).defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(table, ModBlocks.SURGERY_TABLE_T5.get().defaultBlockState()
                .setValue(SurgeryTableBlock.FACING, facing));
        for (int x : new int[]{-1, 1})
            level.setBlockAndUpdate(SurgeryMultiblock.local(table, facing, x, 0, 0),
                    ModBlocks.SURGICAL_ARM_T5.get().defaultBlockState());
        level.setBlockAndUpdate(SurgeryMultiblock.local(table, facing, 0, 0, -1),
                ModBlocks.COMBUSTION_POWER_INPUT.get().defaultBlockState().setValue(CombustionPowerInputBlock.FACING, facing));
        level.setBlockAndUpdate(SurgeryMultiblock.local(table, facing, 0, 1, -1),
                ModBlocks.PRECISION_CONTROL_MODULE.get().defaultBlockState());
        level.setBlockAndUpdate(SurgeryMultiblock.local(table, facing, 0, 2, -1),
                ModBlocks.LIFE_SUPPORT_MODULE.get().defaultBlockState());
        level.setBlockAndUpdate(SurgeryMultiblock.local(table, facing, -1, 2, -1),
                ModBlocks.NEURAL_CONTROL_MODULE.get().defaultBlockState());
    }

    private static FakePlayer testPlayer(ServerLevel level) {
        return new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SurgeryQA"));
    }

    @GameTest(template = "qa_cabin")
    public static void surgeryTransaction(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos table = test.absolutePos(new BlockPos(3, 1, 3));
        buildCabin(level, table, Direction.NORTH);
        var player = testPlayer(level);
        // FakePlayerNetHandler intentionally ignores connection.teleport; position the test actor directly.
        player.setPos(table.getX() + 0.5, table.getY() + 1.05, table.getZ() + 0.5);
        var input = SurgeryMultiblock.powerInput(level, table);
        var body = player.getData(ModAttachments.BODY);
        test.assertTrue(!SurgeryTableBlock.isReady(level, table), "Fresh table should require calibration");
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.SURGERY_CALIBRATOR.toStack());
        var hit = new BlockHitResult(Vec3.atCenterOf(table), Direction.UP, table, false);
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        ModItems.SURGERY_CALIBRATOR.get().useOn(context);
        test.assertTrue(SurgeryTableBlock.isReady(level, table), "Calibration failed");
        test.assertTrue(SurgerySession.enter(player, table), "Patient could not enter");
        try {
            test.assertTrue(!SurgerySession.enter(testPlayer(level), table), "Double occupancy accepted");
            var menu = new SurgeryMenu(1, player.getInventory(), player, table);
            int slot = menu.selectedPrimaryIndex(BodySlot.HEART);
            menu.setCarried(ModItems.ARTIFICIAL_HEART.toStack());
            menu.clicked(slot, 0, ClickType.PICKUP, player);
            int cost = menu.plannedSurgeryCost();
            test.assertTrue(menu.hasSurgeryPlan() && cost > 0, "No surgery plan");
            input.addSp(cost - 1);
            menu.clickMenuButton(player, SurgeryMenu.EXECUTE_SURGERY);
            test.assertTrue(input.storedSp() == cost - 1 && menu.getCarried().is(ModItems.ARTIFICIAL_HEART.get())
                    && body.has(BodySlot.HEART, HumanAugmentation.id("natural_heart")), "Insufficient SP changed state");
            menu.clickMenuButton(player, SurgeryMenu.CANCEL_SURGERY);
            input.addSp(1);
            menu.clickMenuButton(player, SurgeryMenu.EXECUTE_SURGERY);
            test.assertTrue(!menu.hasSurgeryPlan() && input.storedSp() == cost, "Cancelled plan executed");
            menu.clicked(slot, 0, ClickType.PICKUP, player);
            menu.setCarried(ItemStack.EMPTY);
            menu.clickMenuButton(player, SurgeryMenu.EXECUTE_SURGERY);
            test.assertTrue(input.storedSp() == cost && !menu.hasSurgeryPlan(), "Changed cursor executed stale plan");
            menu.setCarried(ModItems.ARTIFICIAL_HEART.toStack());
            menu.clicked(slot, 0, ClickType.PICKUP, player);
            menu.clickMenuButton(player, SurgeryMenu.EXECUTE_SURGERY);
            test.assertTrue(!menu.hasSurgeryPlan() && input.storedSp() == 0
                    && body.has(BodySlot.HEART, HumanAugmentation.id("artificial_heart"))
                    && menu.getCarried().is(ModItems.NATURAL_HEART.get()), "Failed to exchange items exactly once");
            level.setBlockAndUpdate(table.above(3), Blocks.AIR.defaultBlockState());
            test.assertTrue(!menu.stillValid(player), "Menu remained usable after cabin breakage");
            level.setBlockAndUpdate(table.above(3), ModBlocks.MEDICAL_FRAME_T5.get().defaultBlockState());
            test.assertTrue(!SurgeryTableBlock.isReady(level, table), "Repair silently restored calibration");
        } finally {
            SurgerySession.exit(player);
        }
        test.assertTrue(!player.isNoGravity() && !SurgerySession.isPatient(player), "Patient not released");
        test.succeed();
    }

    @GameTest(template = "qa_cabin")
    public static void thirdLayerLayout(GameTestHelper test) {
        var player = testPlayer(test.getLevel());
        var menu = new SurgeryMenu(1, player.getInventory(), player, SurgeryMenu.CREATIVE_TERMINAL_POS);
        test.assertTrue(menu.clickMenuButton(player, 202), "Layer III inaccessible");
        for (BodyRegion region : BodyRegion.values()) {
            menu.selectRegion(region.ordinal());
            var active = menu.slots.stream().filter(slot -> slot.isActive()).toList();
            for (var slot : active) {
                for (var other : active) {
                    if (other.index <= slot.index) continue;
                    test.assertTrue(Math.abs(slot.x - other.x) >= 18 || Math.abs(slot.y - other.y) >= 18,
                            "Overlapping slots in " + region + ": " + slot.index + " / " + other.index);
                }
            }
            if (region.limb() != null) {
                test.assertTrue(active.size() == 36 + 28 + 4, "Missing paired layer III bonus slots");
            }
        }
        test.succeed();
    }

    @GameTest(template = "qa_cabin")
    public static void fuelReturnAndDebit(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 1, 3));
        var state = ModBlocks.COMBUSTION_POWER_INPUT.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var input = (CombustionPowerInputBlockEntity) level.getBlockEntity(pos);
        input.inventory().insertItem(0, new ItemStack(Items.LAVA_BUCKET), false);
        CombustionPowerInputBlockEntity.serverTick(level, pos, state, input);
        test.assertTrue(input.inventory().getStackInSlot(1).is(Items.BUCKET), "Fuel container lost");
        input.addSp(600);
        test.assertTrue(!input.consumeSp(601) && input.storedSp() == 600, "Failed surgery debited power");
        test.assertTrue(input.consumeSp(200) && input.storedSp() == 400, "Incorrect SP debit");
        test.assertTrue(input.output().extractEnergy(100, true) == 100 && input.storedSp() == 400, "Simulation changed power");
        test.assertTrue(input.output().extractEnergy(100, false) == 100 && input.storedSp() == 390, "Incorrect FE debit");
        test.succeed();
    }

    @GameTest(template = "qa_cabin")
    public static void analyzerMenuTransfer(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 1, 3));
        var state = ModBlocks.DNA_ANALYZER.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var analyzer = (DnaAnalyzerBlockEntity) level.getBlockEntity(pos);
        var player = testPlayer(level);
        player.setPos(Vec3.atCenterOf(pos.above()));
        var menu = new DnaAnalyzerMenu(1, player.getInventory(), analyzer);
        var sample = ModItems.DNA_SAMPLE.toStack(2);
        sample.set(ModDataComponents.DNA_SOURCE, ResourceLocation.withDefaultNamespace("chicken"));
        player.getInventory().setItem(0, sample.copy());
        player.getInventory().setItem(1, ModItems.DNA_EXTRACTION_REAGENT.toStack());
        menu.quickMoveStack(player, 30);
        menu.quickMoveStack(player, 31);
        test.assertTrue(menu.getSlot(0).getItem().getCount() == 1 && player.getInventory().getItem(0).getCount() == 1,
                "Shift-click did not transfer exactly one sample");
        test.assertTrue(!menu.getSlot(2).mayPlace(sample) && "fe".equals(menu.statusKey()), "Missing power status");
        analyzer.energy().receiveEnergy(1_000, false);
        DnaAnalyzerBlockEntity.serverTick(level, pos, state, analyzer);
        test.assertTrue(menu.progress() == 40 && menu.energy() == 960, "Menu data did not update");
        menu.quickMoveStack(player, 0);
        test.assertTrue(menu.progress() == 0 && menu.getSlot(0).getItem().isEmpty(), "Removed sample kept progress");
        analyzer.inventory().setStackInSlot(0, sample);
        DnaAnalyzerBlockEntity.serverTick(level, pos, state, analyzer);
        test.assertTrue("single_sample".equals(menu.statusKey()) && menu.energy() == 960, "Legacy sample stack processed");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        test.assertTrue(!menu.stillValid(player), "Broken analyzer still usable");
        test.succeed();
    }

    @GameTest(template = "qa_cabin")
    public static void analyzerSurvivalPowerAndSample(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 1, 3));
        var analyzerState = ModBlocks.DNA_ANALYZER.get().defaultBlockState();
        var powerState = ModBlocks.COMBUSTION_POWER_INPUT.get().defaultBlockState()
                .setValue(CombustionPowerInputBlock.FACING, Direction.EAST);
        level.setBlockAndUpdate(pos, analyzerState);
        level.setBlockAndUpdate(pos.west(), powerState);
        var analyzer = (DnaAnalyzerBlockEntity) level.getBlockEntity(pos);
        var power = (CombustionPowerInputBlockEntity) level.getBlockEntity(pos.west());
        var chicken = ResourceLocation.withDefaultNamespace("chicken");
        test.assertTrue(DnaRegistry.INSTANCE.get(chicken) != null, "DNA data not loaded");
        ItemStack sample = ModItems.DNA_SAMPLE.toStack();
        sample.set(ModDataComponents.DNA_SOURCE, chicken);
        analyzer.inventory().insertItem(0, sample, false);
        analyzer.inventory().insertItem(1, ModItems.DNA_EXTRACTION_REAGENT.toStack(), false);
        power.addSp(1_400);
        for (int i = 0; i < 50; i++) DnaAnalyzerBlockEntity.serverTick(level, pos, analyzerState, analyzer);
        test.assertTrue(analyzer.inventory().getStackInSlot(0).getOrDefault(ModDataComponents.DNA_STAGE, 0) == 1, "Extraction did not finish");
        analyzer.inventory().insertItem(1, ModItems.DNA_AMPLIFICATION_MIX.toStack(), false);
        for (int i = 0; i < 300; i++) DnaAnalyzerBlockEntity.serverTick(level, pos, analyzerState, analyzer);
        test.assertTrue(analyzer.inventory().getStackInSlot(0).getOrDefault(ModDataComponents.DNA_STAGE, 0) == 3, "Analysis did not finish");
        analyzer.inventory().insertItem(1, ModItems.STERILE_SYRINGE.toStack(), false);
        DnaAnalyzerBlockEntity.serverTick(level, pos, analyzerState, analyzer);
        ItemStack result = analyzer.inventory().getStackInSlot(2);
        test.assertTrue(result.is(ModItems.GENE_INJECTION.get()) && chicken.equals(result.get(ModDataComponents.DNA_SOURCE)),
                "Injection did not retain the sample source");
        test.assertTrue(analyzer.inventory().getStackInSlot(0).isEmpty() && power.storedSp() == 0,
                "Analyzer did not consume precisely one sample and 1,400 SP");
        test.succeed();
    }
}
