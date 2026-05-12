package com.rayman.core;

import com.rayman.action.ActionIntent;
import com.rayman.world.WorldState;

public class FailureModel {
    private FailureModel() {
    }

    public static float estimateSuccess(ActionIntent intent, SkillSystem skills, WorldState world) {
        if (intent == null || skills == null) return 0.5f;

        float chance = 0.45f + (skills.get(skills.skillFor(intent.getType())) * 0.45f);
        if (world != null) {
            chance -= world.dangerScore * 0.25f;
            if (world.healthRatio < 0.35f) {
                chance -= 0.15f;
            }
            if (!world.onGround && intent.getType() != ActionIntent.Type.FLEE) {
                chance -= 0.1f;
            }
        }

        return clamp(chance, 0.05f, 0.98f);
    }

    public static double weightMultiplier(ActionIntent intent, SkillSystem skills, WorldState world) {
        float success = estimateSuccess(intent, skills, world);
        return 0.5 + success;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
