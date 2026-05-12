package com.rayman.body;

import com.rayman.body.core.Homeostasis;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public class MobAgentBody implements AgentBody {
    private final Mob mob;
    private Homeostasis homeostasis;

    public MobAgentBody(Mob mob) {
        this.mob = mob;
        this.mob.setNoAi(false);
        this.homeostasis = new Homeostasis();
    }

    public Mob mob() {
        return mob;
    }

    @Override
    public LivingEntity entity() {
        return mob;
    }

    /**
     * Get the homeostasis system for this mob (live body state).
     */
    public Homeostasis getHomeostasis() {
        return homeostasis;
    }

    /**
     * Set (or replace) the homeostasis system. Useful if a controller
     * wants to share or persist body state across re-attachments.
     */
    public void setHomeostasis(Homeostasis homeostasis) {
        this.homeostasis = homeostasis;
    }

    @Override
    public Vec3 position() {
        return mob.position();
    }

    @Override
    public boolean isRemoved() {
        return mob.isRemoved() || !mob.isAlive();
    }

    @Override
    public void lookAt(Vec3 target) {
        mob.getLookControl().setLookAt(target.x, target.y, target.z);
    }

    @Override
    public void moveTo(Vec3 target, double speed) {
        lookAt(target);
        mob.getNavigation().moveTo(target.x, target.y, target.z, speed);
    }

    @Override
    public void moveAwayFrom(Vec3 threat, double speed) {
        Vec3 direction = mob.position().subtract(threat);
        if (direction.lengthSqr() < 0.001) {
            direction = new Vec3(mob.getRandom().nextDouble() - 0.5, 0, mob.getRandom().nextDouble() - 0.5);
        }
        Vec3 target = mob.position().add(direction.normalize().scale(8.0));
        mob.getNavigation().moveTo(target.x, target.y, target.z, speed);
    }

    @Override
    public void attack(LivingEntity target) {
        if (target == null || !target.isAlive()) return;
        lookAt(target.getEyePosition());
        mob.setTarget(target);
        if (mob.distanceTo(target) < 3.0f) {
            mob.swing(InteractionHand.MAIN_HAND);
            mob.doHurtTarget(target);
        } else {
            moveTo(target.position(), 1.15);
        }
    }

    @Override
    public void stopMoving() {
        mob.getNavigation().stop();
    }
}
