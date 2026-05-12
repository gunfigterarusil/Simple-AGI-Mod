package com.rayman.build;

import com.rayman.action.ActionIntent;
import com.rayman.body.BotEntity;
import com.rayman.structure.StructureTemplate;
import com.rayman.structure.StructureTemplate.TemplateBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts a {@link StructureTemplate} into a sequence of {@link ActionIntent}s the bot can execute.
 * Plans are sorted by build order: floor first (y=0), then walls (y=1,2), then roof (y=3+).
 * Within each layer, blocks are ordered by nearest to the bot's current position.
 */
public class BuildPlanner {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Generates a plan for building the given template starting at the specified position.
     * Produces MOVE_TO_TARGET → BREAK_BLOCK (if needed) → PLACE_BLOCK sequences for each block.
     *
     * @param template The structure template to build
     * @param startPos The starting position (origin) of the template
     * @return Ordered list of intents to execute
     */
    public static List<ActionIntent> plan(StructureTemplate template, BlockPos startPos) {
        List<ActionIntent> plan = new ArrayList<>();
        List<TemplateBlock> blocks = template.getBlocks();

        // Sort by Y first (build bottom-up), then by nearest block (we'll refine this later)
        List<TemplateBlock> sortedBlocks = new ArrayList<>(blocks);
        sortedBlocks.sort(Comparator
                .comparingInt((TemplateBlock b) -> b.offset().getY())
                .thenComparingInt(b -> b.offset().getX())
                .thenComparingInt(b -> b.offset().getZ())
        );

        for (TemplateBlock block : sortedBlocks) {
            BlockPos absolutePos = startPos.offset(block.offset());

            // Step 1: Move to the target position
            plan.add(ActionIntent.moveTo(Vec3.atCenterOf(absolutePos)));

            // Step 2: Break existing block if needed (optional, can be enhanced)
            plan.add(ActionIntent.breakBlock(absolutePos));

            // Step 3: Place the requested block
            plan.add(ActionIntent.placeBlock(absolutePos, block.blockType()));
        }

        LOGGER.info("BuildPlanner: Generated plan with {} steps for template '{}'", plan.size(), template.getName());
        return plan;
    }

    /**
     * Same as {@link #plan(StructureTemplate, BlockPos)} but checks if the bot has
     * sufficient materials in inventory before generating the plan.
     *
     * @param template The structure template to build
     * @param startPos The starting position (origin) of the template
     * @param bot The bot entity (for inventory check)
     * @return Ordered list of intents, or empty list if materials are insufficient
     */
    public static List<ActionIntent> planWithInventoryCheck(StructureTemplate template, BlockPos startPos, BotEntity bot) {
        if (!hasSufficientMaterials(template, bot)) {
            LOGGER.warn("BuildPlanner: Insufficient materials for template '{}'", template.getName());
            return new ArrayList<>();
        }

        return plan(template, startPos);
    }

    /**
     * Checks if the bot has all required blocks in inventory.
     */
    private static boolean hasSufficientMaterials(StructureTemplate template, BotEntity bot) {
        Map<Block, Integer> requiredCounts = new HashMap<>();

        for (TemplateBlock block : template.getBlocks()) {
            if (!block.required()) continue;
            requiredCounts.merge(block.blockType(), 1, Integer::sum);
        }

        for (Map.Entry<Block, Integer> entry : requiredCounts.entrySet()) {
            Block block = entry.getKey();
            int requiredCount = entry.getValue();
            int hasCount = countBlocksInInventory(bot, block);
            if (hasCount < requiredCount) {
                LOGGER.debug("BuildPlanner: Missing {} of {} (have {})",
                        requiredCount - hasCount, block, hasCount);
                return false;
            }
        }

        return true;
    }

    /**
     * Counts how many of a specific block the bot has in inventory.
     */
    private static int countBlocksInInventory(BotEntity bot, Block block) {
        int count = 0;
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            var stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == block.asItem()) {
                count += stack.getCount();
            }
        }
        return count;
    }
}
