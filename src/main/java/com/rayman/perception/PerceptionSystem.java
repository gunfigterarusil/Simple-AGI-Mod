package com.rayman.perception;

import com.rayman.body.BotEntity;
import com.rayman.perception.AttentionFocus.FocusType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * PerceptionSystem that replaces omniscient AABB scanning with a realistic
 * vision model based on cones, raycasts, occlusion, and environmental modifiers.
 *
 * Backward compatibility: old scanEntities/scanItems/scanBlocks methods are
 * kept but marked deprecated.
 */
public class PerceptionSystem {

    // --- Legacy / Compatibility ---

    /**
     * Legacy omniscient entity scan.
     * @deprecated Use the vision-based scan via {@link #scan(BotEntity)} instead.
     */
    @Deprecated
    public static List<LivingEntity> scanEntities(BotEntity bot, double radius) {
        List<LivingEntity> entities = new ArrayList<>();
        for (Entity entity : bot.level().getEntities(bot, bot.getBoundingBox().inflate(radius))) {
            if (entity instanceof LivingEntity && entity != bot) {
                entities.add((LivingEntity) entity);
            }
        }
        return entities;
    }

    /**
     * @deprecated Use the vision-based scan via {@link #scan(BotEntity)} instead.
     */
    @Deprecated
    public static List<LivingEntity> scanEntities(BotEntity bot) {
        return scanEntities(bot, 32.0);
    }

    /**
     * @deprecated Use the vision-based scan via {@link #scan(BotEntity)} instead.
     */
    @Deprecated
    public static List<ItemEntity> scanItems(BotEntity bot, double radius) {
        List<ItemEntity> items = new ArrayList<>();
        for (Entity entity : bot.level().getEntities(bot, bot.getBoundingBox().inflate(radius))) {
            if (entity instanceof ItemEntity && entity != bot) {
                items.add((ItemEntity) entity);
            }
        }
        return items;
    }

    /**
     * @deprecated Use the vision-based scan via {@link #scan(BotEntity)} instead.
     */
    @Deprecated
    public static List<ItemEntity> scanItems(BotEntity bot) {
        return scanItems(bot, 32.0);
    }

    /**
     * @deprecated Use the vision-based scan via {@link #scan(BotEntity)} instead.
     */
    @Deprecated
    public static List<BlockPos> scanBlocks(BotEntity bot, int radius) {
        List<BlockPos> blocks = new ArrayList<>();
        BlockPos center = bot.blockPosition();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (!bot.level().getBlockState(pos).isAir()) {
                        blocks.add(pos);
                    }
                }
            }
        }
        return blocks;
    }

    /**
     * @deprecated Use the vision-based scan via {@link #scan(BotEntity)} instead.
     */
    @Deprecated
    public static List<BlockPos> scanBlocks(BotEntity bot) {
        return scanBlocks(bot, 5);
    }

    // --- New Vision-based Perception ---

    /**
     * Performs a full vision-based scan of the world from the bot's perspective.
     *
     * @param bot the bot to scan from
     * @return a {@link PerceptionResult} containing visible and peripheral entities,
     *         attention focuses, visual memory, and body state.
     */
    public static PerceptionResult scan(BotEntity bot) {
        PerceptionResult result = new PerceptionResult();
        result.bot = bot;

        // 1. Calculate dynamic visibility range
        float effectiveRange = DynamicVisibility.getVisibilityRange(bot);
        result.visibilityRange = effectiveRange;

        // 2. Decay old visual memories (uses a simple tick counter approximation)
        result.visualMemory.decay(bot.tickCount);
        result.attentionFocus.clear();

        // 3. Scan central vision (cone-based)
        scanCentralVision(bot, result, effectiveRange);

        // 4. Scan peripheral vision (motion only)
        scanPeripheralVision(bot, result);

        // 5. Gather items within central vision
        scanVisibleItems(bot, result, effectiveRange);

        // 6. Scan blocks within FOV
        scanVisibleBlocks(bot, result, effectiveRange);

        // 7. Body state + raycast
        result.bodyState = getBodyState(bot);
        result.raycastTarget = raycast(bot);

        // 8. Backward compat: fill nearbyEntities legacy field
        result.nearbyEntities.addAll(result.visibleEntities);

        return result;
    }

    // --- Vision Sub-Scans ---

    private static void scanCentralVision(BotEntity bot, PerceptionResult result, float range) {
        float halfCone = DynamicVisibility.BASE_CONE_ANGLE / 2.0f; // 45 degrees
        Vec3 botPos = bot.position();
        Vec3 look = bot.getLookAngle().normalize();

        List<LivingEntity> allNearby = new ArrayList<>();
        for (Entity e : bot.level().getEntities(bot, bot.getBoundingBox().inflate(range))) {
            if (e instanceof LivingEntity && e != bot) {
                allNearby.add((LivingEntity) e);
            }
        }

        for (LivingEntity entity : allNearby) {
            Vec3 toEntity = entity.position().subtract(botPos);
            if (toEntity.lengthSqr() > range * range) continue;

            // Check angle within central cone
            double angle = Math.toDegrees(Math.acos(toEntity.normalize().dot(look)));
            if (angle <= halfCone) {
                if (VisibilityResolver.isVisible(bot, entity)) {
                    result.visibleEntities.add(entity);
                    // Update visual memory
                    float importance = calculateImportance(bot, entity);
                    result.visualMemory.remember(entity, importance, bot.tickCount);
                    // Populate attention focus
                    populateAttention(bot, result, entity);
                }
            }
        }
    }

    private static void scanPeripheralVision(BotEntity bot, PerceptionResult result) {
        float halfCone = DynamicVisibility.BASE_CONE_ANGLE / 2.0f;      // 45
        float peripheralHalf = halfCone + (DynamicVisibility.BASE_PERIPHERAL_ANGLE / 2.0f); // 45 + 45 = 90
        float peripheralRange = DynamicVisibility.getPeripheralRange(bot);
        Vec3 botPos = bot.position();
        Vec3 look = bot.getLookAngle().normalize();

        for (Entity e : bot.level().getEntities(bot, bot.getBoundingBox().inflate(peripheralRange))) {
            if (!(e instanceof LivingEntity) || e == bot) continue;
            LivingEntity entity = (LivingEntity) e;

            Vec3 toEntity = entity.position().subtract(botPos);
            if (toEntity.lengthSqr() > peripheralRange * peripheralRange) continue;

            double angle = Math.toDegrees(Math.acos(toEntity.normalize().dot(look)));
            // Peripheral: outside central cone but within peripheral arc
            if (angle > halfCone && angle <= peripheralHalf) {
                // Peripheral only detects motion
                if (isMoving(entity)) {
                    // Less strict occlusion; only check center-of-mass ray
                    if (VisibilityResolver.isVisible(bot, entity)) {
                        result.peripheralEntities.add(entity);
                        // Motion-based attention: always threat potential
                        if (result.attentionFocus.hasCapacity()) {
                            result.attentionFocus.addFocus(FocusType.MOVEMENT, entity.position(), 0.5f, entity);
                        }
                    }
                }
            }
        }
    }

    private static void scanVisibleItems(BotEntity bot, PerceptionResult result, float range) {
        for (Entity e : bot.level().getEntities(bot, bot.getBoundingBox().inflate(range))) {
            if (e instanceof net.minecraft.world.entity.item.ItemEntity item) {
                // Items must be in central vision to be noticed
                Vec3 toItem = item.position().subtract(bot.position());
                if (toItem.lengthSqr() > range * range) continue;
                double angle = Math.toDegrees(Math.acos(toItem.normalize().dot(bot.getLookAngle().normalize())));
                if (angle <= DynamicVisibility.BASE_CONE_ANGLE / 2.0f) {
                    if (VisibilityResolver.isVisible(bot, item.position())) {
                        result.nearbyItems.add(item);
                    }
                }
            }
        }
    }

    private static void scanVisibleBlocks(BotEntity bot, PerceptionResult result, float range) {
        // Only sample blocks within a reasonable forward arc to save performance
        int radius = (int) Math.min(range, 16); // cap for performance
        BlockPos center = bot.blockPosition();
        Vec3 look = bot.getLookAngle().normalize();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -3; y <= 3; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (bot.level().getBlockState(pos).isAir()) continue;

                    Vec3 toBlock = Vec3.atCenterOf(pos).subtract(bot.position());
                    if (toBlock.lengthSqr() > range * range) continue;

                    double angle = Math.toDegrees(Math.acos(toBlock.normalize().dot(look)));
                    if (angle <= DynamicVisibility.BASE_CONE_ANGLE / 2.0f) {
                        if (VisibilityResolver.isVisible(bot, Vec3.atCenterOf(pos))) {
                            result.visibleBlocks.add(pos);
                        }
                    }
                }
            }
        }
    }

    // --- Helpers ---

    private static float calculateImportance(BotEntity bot, LivingEntity entity) {
        float importance = 0.3f;
        // Closer = more important
        double dist = bot.distanceTo(entity);
        importance += (float) Math.max(0, (32.0 - dist) / 32.0);
        // Hostile = more important
        if (entity instanceof Mob mob) {
            if (mob.getTarget() == bot) {
                importance += 0.5f;
            }
        }
        return Math.min(importance, 1.0f);
    }

    private static boolean isMoving(LivingEntity entity) {
        Vec3 vel = entity.getDeltaMovement();
        return vel.lengthSqr() > 0.001;
    }

    private static void populateAttention(BotEntity bot, PerceptionResult result, LivingEntity entity) {
        if (!result.attentionFocus.hasCapacity()) return;

        boolean isHostile = false;
        if (entity instanceof Mob mob) {
            if (mob.getTarget() == bot) {
                isHostile = true;
            }
        }
        if (isHostile || bot.distanceTo(entity) < 8.0) {
            result.attentionFocus.addFocus(FocusType.THREAT, entity.position(), 1.0f, entity);
        } else {
            result.attentionFocus.addFocus(FocusType.MOVEMENT, entity.position(), 0.4f, entity);
        }
    }

    // --- Body State & Raycasting ---

    public static PerceptionResult.BodyState getBodyState(BotEntity bot) {
        PerceptionResult.BodyState state = new PerceptionResult.BodyState();
        state.health = bot.getHealth();
        state.maxHealth = bot.getMaxHealth();
        state.hunger = bot.getFoodData().getFoodLevel();
        state.inventory = new ArrayList<>(bot.getInventory().items);
        state.position = bot.position();
        state.onGround = bot.onGround();

        // Integrate with new body system
        if (bot.getHomeostasis() != null) {
            com.rayman.body.core.BodyState liveBody = bot.getHomeostasis().getCurrentState();
            // Use live body state values where available
            state.health = liveBody.getCurrentHealth();  // override with live value
            state.hunger = (int)(liveBody.getHunger() * 20.0f); // convert 0-1 back to 0-20
        }

        return state;
    }

    public static HitResult raycast(BotEntity bot, double reach) {
        Vec3 eyePos = bot.getEyePosition(1.0F);
        Vec3 lookVec = bot.getViewVector(1.0F);
        Vec3 end = eyePos.add(lookVec.x * reach, lookVec.y * reach, lookVec.z * reach);
        ClipContext context = new ClipContext(
                eyePos, end,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                bot
        );
        return bot.level().clip(context);
    }

    public static HitResult raycast(BotEntity bot) {
        return raycast(bot, 5.0);
    }

    // --- Legacy classes (re-export for backward compat) ---

    @Deprecated
    public static class BodyState extends PerceptionResult.BodyState { }

    /** Backward-compatible alias for code still using PerceptionSystem.PerceptionResult */
    public static class PerceptionResult extends com.rayman.perception.PerceptionResult {
        public PerceptionResult() { super(); }
    }
}
