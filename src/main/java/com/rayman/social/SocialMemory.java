package com.rayman.social;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SocialMemory {
    private final Map<UUID, Float> individualTrust = new HashMap<>();
    private final Map<EntityType<?>, Float> speciesBias = new HashMap<>();

    public float dispositionToward(Mob self, LivingEntity other, MobBehaviorProfile profile) {
        if (other == null) return 0.0f;
        float score = individualTrust.getOrDefault(other.getUUID(), 0.0f);
        score += speciesBias.getOrDefault(other.getType(), 0.0f);

        if (other.getType() == self.getType()) {
            score += profile.packSocial() ? 0.45f : 0.2f;
        }
        if (other instanceof Player) {
            if (profile.harassesPlayers()) score -= 0.6f;
            if (profile.avoidsPlayers()) score -= 0.2f;
        }

        return clamp(score);
    }

    public void rememberHelp(LivingEntity entity, float amount) {
        if (entity == null) return;
        individualTrust.merge(entity.getUUID(), amount, Float::sum);
        individualTrust.put(entity.getUUID(), clamp(individualTrust.get(entity.getUUID())));
    }

    public void rememberHarm(LivingEntity entity, float amount) {
        if (entity == null) return;
        individualTrust.merge(entity.getUUID(), -amount, Float::sum);
        individualTrust.put(entity.getUUID(), clamp(individualTrust.get(entity.getUUID())));
        speciesBias.merge(entity.getType(), -amount * 0.25f, Float::sum);
        speciesBias.put(entity.getType(), clamp(speciesBias.get(entity.getType())));
    }

    public void decay() {
        individualTrust.replaceAll((id, value) -> value * 0.999f);
        speciesBias.replaceAll((type, value) -> value * 0.9995f);
    }

    private float clamp(float value) {
        return Math.max(-1.0f, Math.min(1.0f, value));
    }
}
