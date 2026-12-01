package dev.marggx.tinyfarms;

import com.hypixel.hytale.builtin.crafting.component.BenchBlock;
import com.hypixel.hytale.builtin.crafting.component.ProcessingBenchBlock;
import com.hypixel.hytale.builtin.crafting.window.BenchWindow;
import com.hypixel.hytale.builtin.crafting.window.ProcessingBenchWindow;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.filter.FilterActionType;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.universe.world.World;
import dev.marggx.tinyfarms.process.TinyFarmProcess;
import dev.marggx.tinyfarms.process.TinyProcesses;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;

public final class TinyMachines {
    public static final short REPAIR_SLOT = 1;
    private static final String REPAIR_KIT_PREFIX = "Tool_Repair_Kit_";

    private TinyMachines() {}

    /**
     * Runs {@code setupSlots} without the saved {@code lastTickGameTime}: vanilla would otherwise
     * batch-process the offline time and consume the input and tool items. The tick system
     * handles elapsed time itself. Re-applies the fuel filter, which the rebuilt containers lose.
     */
    public static void setupSlots(@Nonnull ProcessingBenchBlock machine, @Nonnull World world, @Nonnull BenchBlock benchBlock,
                                  @Nonnull BlockModule.BlockStateInfo blockStateInfo, int x, int y, int z,
                                  @Nonnull BlockType blockType, int rotationIndex) {
        var savedLastTick = machine.getLastTickGameTime();
        machine.setLastTickGameTime(null);
        try {
            machine.setupSlots(world, benchBlock, blockStateInfo, x, y, z, blockType, rotationIndex);
        } finally {
            machine.setLastTickGameTime(savedLastTick);
        }
        applyFuelFilter(machine);
        applyRepairSlotFilter(machine);
    }

    /** Moves everything in the output into the container block directly below, if there is one. */
    public static void pushOutputBelow(@Nonnull ProcessingBenchBlock machine, @Nonnull World world, int x, int y, int z) {
        var output = machine.getOutputContainer();
        if (output == null || output.isEmpty()) return;
        var below = BlockModule.getComponent(ItemContainerBlock.getComponentType(), world, x, y - 1, z);
        if (below == null) return;
        output.moveAllItemStacksTo(below.getItemContainer());
    }

    private static void applyFuelFilter(@Nonnull ProcessingBenchBlock machine) {
        var fuelContainer = machine.getFuelContainer();
        var processingBench = machine.getProcessingBench();
        if (fuelContainer == null || processingBench == null || processingBench.getFuel() == null) return;
        for (short slot = 0; slot < processingBench.getFuel().length; slot++) {
            fuelContainer.setSlotFilter(FilterActionType.ADD, slot, (actionType, container, slotIndex, stack) -> fuelAllowed(stack));
        }
    }

    /** The extra input slot that upgraded tiers get copies slot 0's ingredient filter; turn it into a repair kit slot. */
    private static void applyRepairSlotFilter(@Nonnull ProcessingBenchBlock machine) {
        var inputContainer = machine.getInputContainer();
        if (inputContainer == null || inputContainer.getCapacity() <= REPAIR_SLOT) return;
        inputContainer.setSlotFilter(FilterActionType.ADD, REPAIR_SLOT, (actionType, container, slotIndex, stack) -> stack == null || isRepairKit(stack));
    }

    private static boolean isRepairKit(@Nullable ItemStack stack) {
        return stack != null && stack.getItemId() != null && stack.getItemId().startsWith(REPAIR_KIT_PREFIX);
    }

    /**
     * Fully restores the fuel tool for {@code process} with one repair kit from the repair slot, once
     * it can no longer pay {@code cost}.
     *
     * @return true if a tool was repaired
     */
    public static boolean tryRepairFuelTool(@Nonnull ProcessingBenchBlock machine, @Nonnull TinyFarmProcess process, double cost) {
        var inputContainer = machine.getInputContainer();
        var fuelContainer = machine.getFuelContainer();
        if (inputContainer == null || fuelContainer == null || inputContainer.getCapacity() <= REPAIR_SLOT) return false;
        var kit = inputContainer.getItemStack(REPAIR_SLOT);
        if (!isRepairKit(kit)) return false;

        for (short slot = 0; slot < fuelContainer.getCapacity(); slot++) {
            var tool = fuelContainer.getItemStack(slot);
            if (tool == null || tool.getMaxDurability() <= cost || isUsableTool(tool, cost)) continue;
            if (!process.acceptsTool(tool.getItemId()) || tool.getItem() == null || !tool.getItem().isRepairable()) continue;
            if (!inputContainer.removeItemStackFromSlot(REPAIR_SLOT, kit, 1).succeeded()) return false;
            if (!fuelContainer.replaceItemStackInSlot(slot, tool, tool.withRestoredDurability(tool.getMaxDurability())).succeeded()) {
                inputContainer.addItemStackToSlot(REPAIR_SLOT, kit.withQuantity(1));
                return false;
            }
            return true;
        }
        return false;
    }

    private static boolean fuelAllowed(@Nullable ItemStack stack) {
        return stack == null || (stack.getMaxDurability() > 0 && TinyProcesses.isProcessTool(stack));
    }

    /** A durability tool that can pay {@code cost} and still keep some, so it never breaks. */
    public static boolean isUsableTool(@Nullable ItemStack stack, double cost) {
        return stack != null && stack.getMaxDurability() > 0 && !stack.isBroken() && stack.getDurability() > cost;
    }

    /** @return the fuel slot holding a usable tool, or -1 if none. */
    public static short findFuelToolSlot(@Nonnull ProcessingBenchBlock machine, double cost) {
        var fuelContainer = machine.getFuelContainer();
        if (fuelContainer == null) return -1;
        for (short slot = 0; slot < fuelContainer.getCapacity(); slot++) {
            if (isUsableTool(fuelContainer.getItemStack(slot), cost)) return slot;
        }
        return -1;
    }

    /** Pushes the durability of the tool in {@code fuelSlot} into the fuel bar, or clears it when the slot is -1. */
    public static void refreshFuelDisplay(@Nonnull ProcessingBenchBlock machine, short fuelSlot, @Nonnull Map<UUID, BenchWindow> windows) {
        if (windows.isEmpty()) return;
        var stack = fuelSlot < 0 ? null : machine.getFuelContainer().getItemStack(fuelSlot);
        int max = stack == null ? 0 : (int) stack.getMaxDurability();
        float fill = stack == null || max <= 0 ? 0f : (float) (stack.getDurability() / max);
        windows.forEach((uuid, window) -> {
            var processingWindow = (ProcessingBenchWindow) window;
            processingWindow.setMaxFuel(max);
            processingWindow.setFuelTime(fill);
        });
    }
}
