package com.rayman.core;

import com.rayman.action.ActionField;
import com.rayman.action.ActionIntent;
import com.rayman.social.SpeciesMind;

/**
 * Emergent role assignment — NOT hardcoded behaviorally, but derived from the
 * entity's current mental state and personality traits at every decision tick.
 *
 * The same mob may be a LEADER when healthy and confident, and a FOLLOWER when
 * injured or afraid. Roles bias the ActionField — they don't override it.
 *
 * Phase 7: Role emergence — leader/follower/scout/attacker
 */
public class RoleSystem {

    public enum Role {
        /** Confident, moderate-aggression — pushes group toward coordinated action. */
        LEADER,
        /** Curious, low-fear, small group — explores ahead, finds threats early. */
        SCOUT,
        /** High-aggression + adrenaline spike — front-line fighter. */
        ATTACKER,
        /** Social, moderate-aggression, healthy — protects weaker group members. */
        DEFENDER,
        /** Default — follows whatever the group is doing. */
        FOLLOWER
    }

    private RoleSystem() {}

    /**
     * Assess the emergent role this entity should play given its current mental state.
     * Called after MindContext is built, before ActionField sampling.
     */
    public static Role assess(MindContext ctx, SpeciesMind mind) {
        float confidence  = ctx.confidence;
        float aggression  = ctx.aggressionTrait;
        float curiosity   = ctx.curiosityTrait;
        float fear        = ctx.fear;
        float sociability = ctx.sociability;
        float adrenaline  = ctx.adrenaline;
        float healthRatio = ctx.healthRatio;
        int   allyCount   = ctx.group.allyCount;

        // LEADER: confident, moderately aggressive, not panicking
        if (confidence > 0.65f && aggression > 0.45f && fear < 0.30f) {
            return Role.LEADER;
        }

        // SCOUT: curious, low fear, operates in small groups or alone
        if (curiosity > 0.60f && fear < 0.25f && allyCount < 3) {
            return Role.SCOUT;
        }

        // ATTACKER: aggression + adrenaline surge — ready to charge
        if (aggression > 0.60f && adrenaline > 0.40f) {
            return Role.ATTACKER;
        }

        // DEFENDER: social, healthy enough to fight, but not a pure aggressor
        if (sociability > 0.55f && aggression > 0.30f && healthRatio > 0.60f && allyCount > 0) {
            return Role.DEFENDER;
        }

        return Role.FOLLOWER;
    }

    /**
     * Apply role-specific weight adjustments to the ActionField.
     * Called after {@link DecisionEngine} fills the base weights.
     */
    public static void applyRoleBias(ActionField field, Role role, MindContext ctx) {
        switch (role) {
            case LEADER -> {
                // Leader drives coordinated attack when group is dominant and threat is present
                if (ctx.group.isDominant() && ctx.nearestThreat != null) {
                    field.add(ActionIntent.attackEntity(ctx.nearestThreat), 0.60);
                }
                // Leader broadcasts confidence — less IDLE
                field.set(ActionIntent.IDLE, Math.max(0.01, field.getWeight(ActionIntent.IDLE) * 0.5));
            }
            case SCOUT -> {
                // Scout explores ahead — strong EXPLORE bias
                field.add(ActionIntent.EXPLORE, 0.50);
            }
            case ATTACKER -> {
                // Attacker charges — strong ATTACK bias
                if (ctx.nearestThreat != null) {
                    field.add(ActionIntent.attackEntity(ctx.nearestThreat), 0.80);
                }
            }
            case DEFENDER -> {
                // Defender attacks threats near allies, but doesn't charge recklessly
                if (ctx.nearestThreat != null && ctx.group.allyCount > 0) {
                    field.add(ActionIntent.attackEntity(ctx.nearestThreat), 0.40);
                }
            }
            case FOLLOWER -> {
                // Follower amplifies whatever the group is already leaning toward
                field.amplifyLeading(0.10f);
            }
        }
    }
}
