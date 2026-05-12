package com.rayman.body;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Helper utility for inventory management tasks.
 * Provides methods for finding, counting, and equipping items.
 */
public class InventorySystem {

    private static final Logger LOGGER = LogUtils.getLogger();

    private InventorySystem() {
        // Utility class
    }

    /**
     * Finds the first slot containing the specified item.
     *
     * @param bot  the bot entity
     * @param item the item to search for
     * @return the slot index, or -1 if not found
     */
    public static int findItem(BotEntity bot, Item item) {
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Checks if the bot has at least the specified count of a given block.
     *
     * @param bot   the bot entity
     * @param block the block to check
     * @param count the minimum required count
     * @return true if the bot has at least {@code count} of the block
     */
    public static boolean hasBlock(BotEntity bot, Block block, int count) {
        return countBlocks(bot, block) >= count;
    }

    /**
     * Counts how many of the specified block the bot has in inventory.
     *
     * @param bot   the bot entity
     * @param block the block to count
     * @return total count of the block in inventory
     */
    public static int countBlocks(BotEntity bot, Block block) {
        int total = 0;
        Item item = block.asItem();
        if (item == null) return 0;

        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Moves the specified item to the bot's main hand.
     *
     * @param bot  the bot entity
     * @param item the item to equip
     * @return true if the item was equipped
     */
    public static boolean equipItem(BotEntity bot, Item item) {
        int slot = findItem(bot, item);
        if (slot == -1) {
            LOGGER.debug("InventorySystem: Item {} not found in inventory", item);
            return false;
        }

        // Move item to main hand by setting the inventory slot directly
        ItemStack handStack = bot.getInventory().getSelected();
        ItemStack foundStack = bot.getInventory().getItem(slot);

        // Swap: put hand item into found slot, found item to hand
        bot.getInventory().items.set(slot, handStack);
        bot.setItemInHand(InteractionHand.MAIN_HAND, foundStack);

        LOGGER.debug("InventorySystem: Equipped item ", item);
        return true;
    }

    /**
     * Equips the specified block as an item in the bot's main hand.
     *
     * @param bot   the bot entity
     * @param block the block to equip
     * @return true if the block was equipped
     */
    public static boolean equipBlock(BotEntity bot, Block block) {
        Item item = block.asItem();
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            LOGGER.warn("InventorySystem: Block {} has no valid item form", block);
            return false;
        }
        return equipItem(bot, item);
    }

    /**
     * Finds the best tool for a given block type.
     * For stone-like blocks: pickaxe. For wood-like blocks: axe.
     *
     * @param bot   the bot entity
     * @param block the block to break
     * @return the best item, or null if none found
     */
    public static ItemStack getBestTool(BotEntity bot, Block block) {
        // Simple tool selection based on block material
        net.minecraft.world.level.block.state.BlockState state = block.defaultBlockState();
        boolean needsPickaxe = state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE);
        boolean needsAxe = state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE);

        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (stack.isEmpty()) continue;

            Item item = stack.getItem();
            if (item instanceof net.minecraft.world.item.TieredItem tiered) {
                // Check if tool matches block requirement
                if (needsPickaxe && item instanceof net.minecraft.world.item.PickaxeItem) {
                    return stack;
                }
                if (needsAxe && item instanceof net.minecraft.world.item.AxeItem) {
                    return stack;
                }
                // Fallback to any tool
                if (!needsPickaxe && !needsAxe && item instanceof net.minecraft.world.item.DiggerItem) {
                    return stack;
                }
            }
        }

        // Fallback: return any non-empty stack
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty()) {
                return stack;
            }
        }

        return ItemStack.EMPTY;
    }

    /**
     * Finds the first edible item in the bot's inventory.
     *
     * @param bot the bot entity
     * @return the edible item, or null if none found
     */
    public static Item findFood(BotEntity bot) {
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (stack.isEdible() && !stack.isEmpty()) {
                return stack.getItem();
            }
        }
        return null;
    }

    /**
     * Causes the bot to eat food from its inventory.
     * Finds the first edible item and triggers use on it.
     *
     * @param bot the bot entity
     * @return true if food was consumed
     */
    public static boolean eatFood(BotEntity bot) {
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (stack.isEdible() && !stack.isEmpty()) {
                bot.setItemInHand(InteractionHand.MAIN_HAND, stack);
                bot.triggerUseItem();
                LOGGER.debug("InventorySystem: Bot ate food {}", stack.getItem());
                return true;
            }
        }
        return false;
    }
}
