package com.rayman.core;

import com.rayman.action.ActionIntent;

import java.util.EnumMap;
import java.util.Map;

public class SkillSystem {
    public enum Skill {
        NAVIGATION,
        BUILDING,
        COMBAT,
        FORAGING,
        SURVIVAL
    }

    private final Map<Skill, Float> levels = new EnumMap<>(Skill.class);

    public SkillSystem() {
        levels.put(Skill.NAVIGATION, 0.45f);
        levels.put(Skill.BUILDING, 0.35f);
        levels.put(Skill.COMBAT, 0.25f);
        levels.put(Skill.FORAGING, 0.4f);
        levels.put(Skill.SURVIVAL, 0.5f);
    }

    public float get(Skill skill) {
        return levels.getOrDefault(skill, 0.25f);
    }

    public void recordOutcome(ActionIntent intent, boolean success, float importance) {
        if (intent == null) return;
        Skill skill = skillFor(intent.getType());
        float delta = (success ? 0.015f : -0.006f) * Math.max(0.1f, importance);
        levels.put(skill, clamp(get(skill) + delta));
    }

    public float actionBias(ActionIntent intent) {
        if (intent == null) return 1.0f;
        float skill = get(skillFor(intent.getType()));
        return 0.75f + (skill * 0.5f);
    }

    public Skill skillFor(ActionIntent.Type type) {
        if (type == null) return Skill.SURVIVAL;
        return switch (type) {
            case MOVE_FORWARD, MOVE_BACKWARD, MOVE_LEFT, MOVE_RIGHT, MOVE_TO_TARGET, EXPLORE, FLEE -> Skill.NAVIGATION;
            case PLACE_BLOCK, BREAK_BLOCK, BUILD_PHASE -> Skill.BUILDING;
            case ATTACK_ENTITY -> Skill.COMBAT;
            case EAT, USE_ITEM -> Skill.FORAGING;
            default -> Skill.SURVIVAL;
        };
    }

    private float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }
}
