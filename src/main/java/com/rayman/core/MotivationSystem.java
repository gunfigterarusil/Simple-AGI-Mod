package com.rayman.core;

import com.rayman.body.BotEntity;
import com.rayman.perception.PerceptionSystem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

public class MotivationSystem {

    public static class MotivationVector {
        public float hunger;
        public float safety;
        public float curiosity;

        public MotivationVector(float hunger, float safety, float curiosity) {
            this.hunger = hunger;
            this.safety = safety;
            this.curiosity = curiosity;
        }
    }

    public static MotivationVector compute(BotEntity bot, PerceptionSystem.PerceptionResult perception) {
        float hunger = 1.0f - (Math.max(0, Math.min(20, bot.getFoodData().getFoodLevel())) / 20.0f);

        float safety = 1.0f;
        for (LivingEntity entity : perception.nearbyEntities) {
            if (entity == null || !entity.isAlive()) continue;
            if (entity instanceof Mob mob) {
                if (mob.getTarget() == bot) {
                    double dist = bot.distanceTo(entity);
                    float threat = (float) Math.max(0.0, 1.0 - (dist / 16.0));
                    safety -= threat;
                }
            }
        }
        safety = Math.max(0.0f, Math.min(1.0f, safety));

        float curiosity = 0.3f;

        return new MotivationVector(hunger, safety, curiosity);
    }
}
