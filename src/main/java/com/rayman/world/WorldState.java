package com.rayman.world;

import com.rayman.body.BotEntity;
import com.rayman.memory.MemorySystem;
import com.rayman.perception.PerceptionSystem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

public class WorldState {
    public BotEntity bot;
    public Vec3 position;
    public float healthRatio;
    public float hungerNeed;
    public boolean onGround;
    public boolean inWater;
    public long dayTime;
    public boolean night;
    public boolean nightSoon;
    public LivingEntity nearestThreat;
    public double nearestThreatDistance = Double.MAX_VALUE;
    public ItemEntity nearestFood;
    public double nearestFoodDistance = Double.MAX_VALUE;
    public float dangerScore;
    public float foodScore;
    public float memoryDangerScore;
    public int visibleEntityCount;
    public int visibleItemCount;
    public int visibleBlockCount;

    public static WorldState from(BotEntity bot, PerceptionSystem.PerceptionResult perception, MemorySystem memory) {
        WorldState state = new WorldState();
        state.bot = bot;
        state.position = bot.position();
        state.dayTime = bot.level().getDayTime() % 24000L;
        state.night = state.dayTime >= 13000L && state.dayTime <= 23000L;
        state.nightSoon = state.dayTime >= 11000L && state.dayTime < 13000L;
        state.inWater = bot.isInWater();

        if (perception != null && perception.bodyState != null) {
            state.healthRatio = safeRatio(perception.bodyState.health, perception.bodyState.maxHealth);
            state.hungerNeed = 1.0f - (Math.max(0, Math.min(20, perception.bodyState.hunger)) / 20.0f);
            state.onGround = perception.bodyState.onGround;
        } else {
            state.healthRatio = safeRatio(bot.getHealth(), bot.getMaxHealth());
            state.hungerNeed = 1.0f - (Math.max(0, Math.min(20, bot.getFoodData().getFoodLevel())) / 20.0f);
            state.onGround = bot.onGround();
        }

        if (perception != null) {
            state.visibleEntityCount = perception.nearbyEntities != null ? perception.nearbyEntities.size() : 0;
            state.visibleItemCount = perception.nearbyItems != null ? perception.nearbyItems.size() : 0;
            state.visibleBlockCount = perception.nearbyBlocks != null ? perception.nearbyBlocks.size() : 0;
            scanThreats(state, perception);
            scanFood(state, perception);
        }

        state.memoryDangerScore = memory != null ? memory.computeDangerScore(state.position) : 0.0f;
        state.dangerScore = computeDangerScore(state);
        state.foodScore = computeFoodScore(state);
        return state;
    }

    public boolean hasImmediateThreat() {
        return nearestThreat != null && nearestThreatDistance < 6.0;
    }

    public boolean needsFoodSoon() {
        return hungerNeed > 0.45f;
    }

    private static void scanThreats(WorldState state, PerceptionSystem.PerceptionResult perception) {
        if (perception.nearbyEntities == null) return;

        for (LivingEntity entity : perception.nearbyEntities) {
            if (entity == null || !entity.isAlive()) continue;
            double distance = entity.distanceTo(state.bot);
            if (!isThreat(entity, state.bot, distance)) continue;
            if (distance < state.nearestThreatDistance) {
                state.nearestThreat = entity;
                state.nearestThreatDistance = distance;
            }
        }
    }

    private static void scanFood(WorldState state, PerceptionSystem.PerceptionResult perception) {
        if (perception.nearbyItems == null) return;

        for (ItemEntity item : perception.nearbyItems) {
            if (item == null || item.getItem().isEmpty() || !item.getItem().isEdible()) continue;
            double distance = item.distanceTo(state.bot);
            if (distance < state.nearestFoodDistance) {
                state.nearestFood = item;
                state.nearestFoodDistance = distance;
            }
        }
    }

    private static boolean isThreat(LivingEntity entity, BotEntity bot, double distance) {
        if (entity instanceof Enemy) return true;
        if (entity instanceof Mob mob && mob.getTarget() == bot) return true;
        return distance < 3.0 && entity instanceof Mob;
    }

    private static float computeDangerScore(WorldState state) {
        float score = 0.0f;
        if (state.nearestThreat != null) {
            score += Math.max(0.0f, 1.0f - ((float) state.nearestThreatDistance / 16.0f));
        }
        if (state.healthRatio < 0.4f) {
            score += 0.4f;
        }
        if (state.night) {
            score += 0.15f;
        } else if (state.nightSoon) {
            score += 0.08f;
        }
        score += Math.min(0.4f, state.memoryDangerScore);
        return clamp01(score);
    }

    private static float computeFoodScore(WorldState state) {
        float score = state.hungerNeed;
        if (state.nearestFood != null) {
            score += Math.max(0.0f, 0.35f - ((float) state.nearestFoodDistance / 64.0f));
        }
        return clamp01(score);
    }

    private static float safeRatio(float value, float max) {
        if (max <= 0.0f) return 0.0f;
        return clamp01(value / max);
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }
}
