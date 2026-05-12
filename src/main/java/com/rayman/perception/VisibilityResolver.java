package com.rayman.perception;

import com.rayman.body.BotEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Handles raycast-based occlusion checking to determine if targets are visible.
 */
public class VisibilityResolver {

    /**
     * Checks if the target position is visible from the bot's eye position.
     * Uses a raycast that stops at solid blocks (COLLIDER).
     *
     * @param viewer   the bot whose vision to use
     * @param targetPos the world position to check
     * @return true if no solid block blocks the line of sight
     */
    public static boolean isVisible(BotEntity viewer, Vec3 targetPos) {
        Vec3 eyePos = viewer.getEyePosition(1.0F);
        ClipContext context = new ClipContext(
                eyePos,
                targetPos,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                viewer
        );
        BlockHitResult hit = viewer.level().clip(context);
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        // If we hit the exact target block (or very close), it's visible
        double distSq = hit.getLocation().distanceToSqr(targetPos);
        return distSq < 0.25; // within half a block
    }

    /**
     * Checks if the target entity is visible from the bot.
     * Raycasts to the entity's eye position and falls back to its bounding box center.
     *
     * @param viewer the bot whose vision to use
     * @param target the entity to check visibility for
     * @return true if the entity is not occluded by a solid block
     */
    public static boolean isVisible(BotEntity viewer, Entity target) {
        if (target == null || target.isRemoved()) {
            return false;
        }
        // Check eye position first
        Vec3 eyePos = viewer.getEyePosition(1.0F);
        Vec3 targetEye = target.getEyePosition(1.0F);
        ClipContext context = new ClipContext(
                eyePos,
                targetEye,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                viewer
        );
        BlockHitResult hit = viewer.level().clip(context);
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        // If eye is blocked, try the center of the entity's bounding box
        Vec3 targetCenter = target.getBoundingBox().getCenter();
        if (targetCenter.distanceToSqr(targetEye) < 0.001) {
            return false;
        }
        context = new ClipContext(
                eyePos,
                targetCenter,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                viewer
        );
        hit = viewer.level().clip(context);
        return hit.getType() == HitResult.Type.MISS;
    }
}
