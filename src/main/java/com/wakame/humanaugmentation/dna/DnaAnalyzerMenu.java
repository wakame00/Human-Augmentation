package com.wakame.humanaugmentation.dna;

import com.wakame.humanaugmentation.registry.ModMenus;
import com.wakame.humanaugmentation.registry.ModDataComponents;
import com.wakame.humanaugmentation.registry.ModItems;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class DnaAnalyzerMenu extends AbstractContainerMenu {
    private static final int MACHINE_SLOTS = 3;
    private static final int HOTBAR_START = MACHINE_SLOTS + 27;
    private static final int DATA_COUNT = 4;
    private final DnaAnalyzerBlockEntity analyzer;
    private final ContainerData data;

    public DnaAnalyzerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, null, new ItemStackHandler(MACHINE_SLOTS) {
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                return switch (slot) {
                    case 0 -> stack.is(ModItems.DNA_SAMPLE.get()) && stack.get(ModDataComponents.DNA_SOURCE) != null;
                    case 1 -> stack.is(ModItems.DNA_EXTRACTION_REAGENT.get())
                            || stack.is(ModItems.DNA_AMPLIFICATION_MIX.get()) || stack.is(ModItems.STERILE_SYRINGE.get());
                    default -> false;
                };
            }

            @Override public int getSlotLimit(int slot) { return slot == 1 ? 16 : 1; }
        }, new SimpleContainerData(DATA_COUNT));
        buffer.readBlockPos();
    }

    public DnaAnalyzerMenu(int id, Inventory inventory, DnaAnalyzerBlockEntity analyzer) {
        this(id, inventory, analyzer, analyzer.inventory(), new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case 0 -> analyzer.energy().getEnergyStored();
                    case 1 -> analyzer.progress();
                    case 2 -> analyzer.requiredProgress();
                    case 3 -> analyzer.displayStack(2).isEmpty() ? Status.of(analyzer.waitingFor()).ordinal() : Status.OUTPUT_RECOVERY.ordinal();
                    default -> 0;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return DATA_COUNT; }
        });
    }

    private DnaAnalyzerMenu(int id, Inventory inventory, DnaAnalyzerBlockEntity analyzer, IItemHandler items, ContainerData data) {
        super(ModMenus.DNA_ANALYZER.get(), id);
        this.analyzer = analyzer;
        this.data = data;
        for (int i = 0; i < MACHINE_SLOTS; i++) {
            int index = i;
            addSlot(new SlotItemHandler(items, index, 28 + i * 52, 48) {
                @Override public boolean mayPlace(ItemStack stack) { return index != 2 && super.mayPlace(stack); }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 105 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 163));
        addDataSlots(data);
    }

    public int energy() { return data.get(0); }
    public int progress() { return data.get(1); }
    public int requiredProgress() { return data.get(2); }
    public String statusKey() {
        int index = data.get(3);
        Status[] values = Status.values();
        return values[Math.clamp(index, 0, values.length - 1)].name().toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    public boolean stillValid(Player player) {
        if (analyzer == null) return player.level().isClientSide();
        var pos = analyzer.getBlockPos();
        return !analyzer.isRemoved() && analyzer.getLevel() == player.level()
                && player.level().getBlockEntity(pos) == analyzer
                && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved;
        if (index < MACHINE_SLOTS) {
            moved = moveItemStackTo(stack, MACHINE_SLOTS, slots.size(), true);
        } else if (slots.get(0).mayPlace(stack) || slots.get(1).mayPlace(stack)) {
            moved = moveItemStackTo(stack, 0, 2, false);
        } else {
            moved = moveItemStackTo(stack, index < HOTBAR_START ? HOTBAR_START : MACHINE_SLOTS,
                    index < HOTBAR_START ? slots.size() : HOTBAR_START, false);
        }
        if (!moved || stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY); else slot.set(stack.copy());
        slot.onTake(player, stack);
        return original;
    }

    private enum Status {
        DNA_SAMPLE, VALID_DNA_SAMPLE, SINGLE_SAMPLE, EXTRACTION_REAGENT, AMPLIFICATION_MIX, STERILE_SYRINGE, OUTPUT_RECOVERY, FE, PROCESSING;

        static Status of(String value) {
            try { return valueOf(value); } catch (IllegalArgumentException ignored) { return PROCESSING; }
        }
    }
}
