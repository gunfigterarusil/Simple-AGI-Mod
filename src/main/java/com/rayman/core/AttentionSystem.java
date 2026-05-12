package com.rayman.core;

import com.rayman.world.WorldState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class AttentionSystem {
    public enum FocusType {
        DANGER,
        FOOD,
        BUILD_TASK,
        SHELTER,
        RECOVER,
        EXPLORE
    }

    public record Focus(FocusType type, float urgency, String reason) {
    }

    private AttentionSystem() {
    }

    public static List<Focus> selectTop(WorldState state, boolean building, int maxFocus) {
        List<Focus> focus = new ArrayList<>();
        if (state == null) {
            focus.add(new Focus(FocusType.EXPLORE, 0.2f, "no-state"));
            return focus;
        }

        if (state.dangerScore > 0.25f) {
            focus.add(new Focus(FocusType.DANGER, state.dangerScore, "threat-or-risk"));
        }
        if (state.foodScore > 0.45f) {
            focus.add(new Focus(FocusType.FOOD, state.foodScore, "hunger-or-food"));
        }
        if (building) {
            focus.add(new Focus(FocusType.BUILD_TASK, 0.75f, "active-build-plan"));
        }
        if (state.nightSoon || state.night) {
            focus.add(new Focus(FocusType.SHELTER, state.night ? 0.7f : 0.45f, "night-cycle"));
        }
        if (state.healthRatio < 0.35f) {
            focus.add(new Focus(FocusType.RECOVER, 0.9f - state.healthRatio, "low-health"));
        }

        if (focus.isEmpty()) {
            focus.add(new Focus(FocusType.EXPLORE, 0.2f, "no-urgent-focus"));
        }

        focus.sort(Comparator.comparing(Focus::urgency).reversed());
        if (focus.size() > maxFocus) {
            return new ArrayList<>(focus.subList(0, maxFocus));
        }
        return focus;
    }

    public static boolean hasFocus(List<Focus> focus, FocusType type) {
        if (focus == null) return false;
        for (Focus item : focus) {
            if (item.type() == type) return true;
        }
        return false;
    }
}
