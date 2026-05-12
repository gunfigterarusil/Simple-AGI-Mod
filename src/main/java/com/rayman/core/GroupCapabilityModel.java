package com.rayman.core;

import com.rayman.ai.AttachedMobController;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Assesses the current power balance between the entity's group and nearby threats.
 * Drives the "position of strength" — when a group is dominant, fear converts to
 * aggression/dominance, enabling revenge, coordinated attacks, and reduced fleeing.
 */
public class GroupCapabilityModel {

    public enum GroupState {
        DOMINANT,   // strengthRatio > 1.4 — group is stronger, attack is viable
        CONTESTED,  // 0.5–1.4 — balanced, normal fear/aggression logic
        VULNERABLE, // < 0.5 — group is weaker, flee encouraged
        ALONE       // no allies detected
    }

    public final float alliedStrength;   // sum of health_ratio * aggression for allies + self
    public final float threatStrength;   // sum of health_ratio for threats
    public final float strengthRatio;    // alliedStrength / (threatStrength + ε)
    public final float groupMorale;      // average health ratio of allies (0=broken, 1=fresh)
    public final int allyCount;
    public final GroupState state;

    /**
     * Default singleton used before the first group assessment fires (first tick cache miss).
     * BUG-FIX #10: use 1.0f alliedStrength (full health assumption) rather than 0.5f,
     * so a freshly spawned mob doesn't start with a hardcoded half-health penalty.
     */
    public static final GroupCapabilityModel ALONE =
            new GroupCapabilityModel(1.0f, 0f, 1.0f, 0);

    GroupCapabilityModel(float alliedStrength, float threatStrength,
                         float groupMorale, int allyCount) {
        this.alliedStrength = alliedStrength;
        this.threatStrength = threatStrength;
        this.strengthRatio  = alliedStrength / (threatStrength + 0.1f);
        this.groupMorale    = groupMorale;
        this.allyCount      = allyCount;

        if (allyCount == 0) {
            this.state = GroupState.ALONE;
        } else if (strengthRatio > 1.4f) {
            this.state = GroupState.DOMINANT;
        } else if (strengthRatio < 0.5f) {
            this.state = GroupState.VULNERABLE;
        } else {
            this.state = GroupState.CONTESTED;
        }
    }

    public boolean isDominant()   { return state == GroupState.DOMINANT; }
    public boolean isVulnerable() { return state == GroupState.VULNERABLE || state == GroupState.ALONE; }

    // --- Factory ---

    /**
     * Scan nearby entities and compute the group capability snapshot for {@code self}.
     *
     * @param self   the entity doing the assessment
     * @param radius scan radius in blocks
     * @param level  server level for entity queries
     */
    public static GroupCapabilityModel assess(LivingEntity self, float radius, Level level) {
        AABB area = self.getBoundingBox().inflate(radius);

        float alliedStrength = self.getHealth() / self.getMaxHealth(); // include self
        float threatStrength = 0f;
        float moraleSum      = 0f;
        int   allyCount      = 0;

        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (entity == self || !entity.isAlive()) continue;
            float hr = entity.getHealth() / entity.getMaxHealth();

            if (isAlly(entity, self)) {
                // Allied strength weighted by health; AGI-controlled mobs get an aggression bonus
                float aggressionBonus = (entity instanceof Mob mob && AttachedMobController.isAttached(mob))
                        ? 0.25f : 0f;
                alliedStrength += hr * (1.0f + aggressionBonus);
                moraleSum += hr;
                allyCount++;
            } else if (isThreat(entity, self)) {
                threatStrength += hr;
            }
        }

        float morale = allyCount > 0 ? moraleSum / allyCount : 0f;
        return new GroupCapabilityModel(alliedStrength, threatStrength, morale, allyCount);
    }

    private static boolean isAlly(LivingEntity entity, LivingEntity self) {
        if (entity instanceof Player) return false; // players are never counted as mob allies
        // Same entity type = same species
        if (entity.getType() == self.getType()) return true;
        // Two AGI-controlled mobs of different species can cooperate if both are attached
        if (entity instanceof Mob mob && self instanceof Mob selfMob) {
            return AttachedMobController.isAttached(mob) && AttachedMobController.isAttached(selfMob);
        }
        return false;
    }

    private static boolean isThreat(LivingEntity entity, LivingEntity self) {
        if (entity instanceof Enemy) return true;
        if (entity instanceof Player player && !player.isCreative()) return true;
        if (entity instanceof Mob mob && mob.getTarget() == self) return true;
        return false;
    }
}
