package com.rayman.build;

import com.rayman.action.ActionIntent;
import com.rayman.action.ActionIntent.PlaceBlockTarget;
import com.rayman.body.BotEntity;
import com.rayman.perception.PerceptionSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/**
 * Executes build-related ActionIntents. Bridges between ActionExecutor and BotEntity
 * for construction actions (PLACE_BLOCK and BREAK_BLOCK).
 */
public class BuildExecutor {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Executes a build-related intent. Routes PLACE_BLOCK and BREAK_BLOCK to the bot.
     *
     * @param bot The bot executing the action
     * @param intent The intent to execute
     * @param perception The current perception result (for context)
     */
    public static void execute(BotEntity bot, ActionIntent intent, PerceptionSystem.PerceptionResult perception) {
        if (intent == null) return;

        switch (intent.getType()) {
            case PLACE_BLOCK -> {
                PlaceBlockTarget target = intent.getTarget(PlaceBlockTarget.class);
                if (target == null) {
                    LOGGER.warn("BuildExecutor: PLACE_BLOCK intent missing target");
                    return;
                }
                executePlaceBlock(bot, target.pos(), target.blockType());
            }
            case BREAK_BLOCK -> {
                BlockPos pos = (BlockPos) intent.getTarget(BlockPos.class);
                if (pos == null) {
                    LOGGER.warn("BuildExecutor: BREAK_BLOCK intent missing target");
                    return;
                }
                executeBreakBlock(bot, pos);
            }
            case MOVE_TO_TARGET -> {
                Vec3 target = (Vec3) intent.getTarget(Vec3.class);
                if (target != null) {
                    Vec3 diff = target.subtract(bot.position());
                    if (diff.lengthSqr() > 0.01) {
                        Vec3 dir = diff.normalize();
                        Vec3 delta = new Vec3(dir.x * 0.3, 0, dir.z * 0.3);
                        bot.setMoveDelta(delta);
                        bot.setTargetLook(target);
                    } else {
                        bot.setMoveDelta(Vec3.ZERO);
                    }
                }
            }
            default -> {
                LOGGER.debug("BuildExecutor: Intent type {} not handled", intent.getType());
            }
        }
    }

    /**
     * Places a block at the target position, equipping the correct block item first.
     *
     * @param bot The bot
     * @param pos The absolute position to place the block at
     * @param blockType The type of block to place
     */
    private static void executePlaceBlock(BotEntity bot, BlockPos pos, Block blockType) {
        // Find the block item in inventory
        var item = blockType.asItem();
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            LOGGER.warn("BuildExecutor: No valid item for block {}", blockType);
            return;
        }

        boolean found = false;
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            var stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                found = true;
                break;
            }
        }

        if (!found) {
            LOGGER.warn("BuildExecutor: Bot does not have block {} in inventory", blockType);
            return;
        }

        // Equip the block and place it
        bot.equipBlock(blockType);
        bot.placeBlockAt(pos, blockType);
    }

    /**
     * Breaks a block at the specified position.
     *
     * @param bot The bot
     * @param pos The position to break
     */
    private static void executeBreakBlock(BotEntity bot, BlockPos pos) {
        bot.setTargetBreakPos(pos);
    }

}
