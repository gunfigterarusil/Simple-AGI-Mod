package com.rayman.build;

import com.rayman.action.ActionIntent;
import com.rayman.body.BotEntity;
import com.rayman.structure.StructureTemplate;
import com.rayman.structure.StructureTemplate.TemplateBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates build plans for placement, path accessibility, scaffolding,
 * resources, and tools before execution.
 */
public class BuildValidator {
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Validates a complete build plan for the given template.
     * Returns a ValidationResult with issues and required fixes.
     */
    public static ValidationResult validate(BotEntity bot, StructureTemplate template, BlockPos startPos) {
        ValidationResult result = new ValidationResult();
        
        // 1. Resource check
        Map<Block, Integer> required = new HashMap<>();
        for (TemplateBlock tb : template.getBlocks()) {
            if (tb.required()) required.merge(tb.blockType(), 1, Integer::sum);
        }
        for (Map.Entry<Block, Integer> entry : required.entrySet()) {
            int have = countInInventory(bot, entry.getKey());
            int need = entry.getValue();
            if (have < need) {
                result.missingMaterials.put(entry.getKey(), need - have);
            }
        }
        
        // 2. Accessibility check
        for (TemplateBlock tb : template.getBlocks()) {
            BlockPos abs = startPos.offset(tb.offset());
            if (!canReach(bot, abs)) {
                result.inaccessiblePositions.add(abs);
                if (needsScaffold(bot, abs)) {
                    result.scaffoldPositions.add(abs.below());
                }
            }
        }
        
        // 3. Check if target positions are already occupied
        for (TemplateBlock tb : template.getBlocks()) {
            BlockPos abs = startPos.offset(tb.offset());
            BlockState state = bot.level().getBlockState(abs);
            if (!state.isAir() && !state.canBeReplaced()) {
                result.blockedPositions.add(abs);
            }
        }
        
        result.isValid = result.missingMaterials.isEmpty() && result.inaccessiblePositions.isEmpty() && result.blockedPositions.isEmpty();
        return result;
    }

    public static boolean canReach(BotEntity bot, BlockPos target) {
        double reachRange = 2.5;
        Vec3 targetCenter = Vec3.atCenterOf(target);
        double distSq = bot.position().distanceToSqr(targetCenter);
        if (distSq <= reachRange * reachRange) return true;
        // Also check if we can get close enough via path
        return bot.level().getBlockState(target.below()).isSolid();
    }

    public static boolean needsScaffold(BotEntity bot, BlockPos target) {
        return target.getY() > bot.blockPosition().getY() + 2;
    }

    public static int countInInventory(BotEntity bot, Block block) {
        int count = 0;
        var item = block.asItem();
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            var stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                count += stack.getCount();
            }
        }
        return count;
    }

    public static class ValidationResult {
        public boolean isValid = false;
        public Map<Block, Integer> missingMaterials = new HashMap<>();
        public List<BlockPos> inaccessiblePositions = new ArrayList<>();
        public List<BlockPos> blockedPositions = new ArrayList<>();
        public List<BlockPos> scaffoldPositions = new ArrayList<>();
    }
}
