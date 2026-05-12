package com.rayman.body;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public interface AgentBody {
    LivingEntity entity();

    default Vec3 position() {
        return entity().position();
    }

    default boolean isRemoved() {
        return entity().isRemoved() || !entity().isAlive();
    }

    void lookAt(Vec3 target);

    void moveTo(Vec3 target, double speed);

    void moveAwayFrom(Vec3 threat, double speed);

    void attack(LivingEntity target);

    void stopMoving();
}
