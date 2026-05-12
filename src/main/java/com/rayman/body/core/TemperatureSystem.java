package com.rayman.body.core;

import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

/**
 * Environmental temperature awareness.
 * Tracks how hot or cold the entity is and calculates discomfort/risk.
 */
public class TemperatureSystem {

    private float perceivedTemperature; // -1 (freezing) to 1 (scorching)
    private float wetness;            // wetness reduces cold tolerance
    private float altitudeModifier;   // colder at high elevation
    private boolean inLava;
    private boolean inWater;
    private boolean inSnow;
    private boolean inDesert;

    // Risk thresholds
    private static final float HYPOTHERMIA_THRESHOLD = -0.7f;
    private static final float HEATSTROKE_THRESHOLD = 0.7f;

    public TemperatureSystem() {
        this.perceivedTemperature = 0.0f;
        this.wetness = 0.0f;
        this.altitudeModifier = 0.0f;
        this.inLava = false;
        this.inWater = false;
        this.inSnow = false;
        this.inDesert = false;
    }

    /**
     * Check biome, time of day, weather, elevation for the given entity.
     * This is called every tick by Homeostasis.
     */
    public void update(LivingEntity entity) {
        var level = entity.level();
        var pos = entity.blockPosition();

        // Biome temperature (Vanilla provides this)
        float biomeTemp = level.getBiome(pos).value().getBaseTemperature();
        // Convert biomeTemp (-0.5 to 2.0 typical) to a roughly -1 to 1 range
        float normalizedBiome = (biomeTemp - 0.5f) * 0.8f;

        // Time of day: roughly -0.2 modifier at night, +0.2 at noon
        long dayTime = level.getDayTime() % 24000;
        float hour = dayTime / 1000.0f;
        float dayNightMod = (float) (Math.sin((hour / 24.0f) * Math.PI * 2.0f) * 0.15f);

        // Weather
        boolean isRaining = level.isRainingAt(pos);
        boolean isThundering = level.isThundering();

        // Altitude: colder at high y
        float altitude = pos.getY();
        altitudeModifier = (altitude - 64) / 256.0f;

        // Environment flags
        inLava = entity.isOnFire();
        inWater = entity.isInWater();
        inSnow = level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.SNOW);
        // Desert biome detection is approximate via temperature
        inDesert = biomeTemp > 1.5f;

        // Calculate perceived temperature
        perceivedTemperature = normalizedBiome + dayNightMod + altitudeModifier;
        if (isRaining) perceivedTemperature -= 0.3f;
        if (isThundering) perceivedTemperature -= 0.1f;
        if (inLava) perceivedTemperature = 1.0f;
        if (inDesert) perceivedTemperature += 0.2f;

        // Wetness tracking
        if (inWater || isRaining) {
            wetness = Math.min(1.0f, wetness + 0.02f);
        } else {
            wetness = Math.max(0.0f, wetness - 0.005f);
        }

        // Wetness amplifies cold
        if (perceivedTemperature < 0.0f) {
            perceivedTemperature -= wetness * 0.2f;
        }

        // Clamp
        perceivedTemperature = Math.max(-1.0f, Math.min(1.0f, perceivedTemperature));
    }

    public float getPerceivedTemperature() {
        return perceivedTemperature;
    }

    /**
     * How uncomfortable the current temperature is (0 = comfortable, 1 = extreme).
     */
    public float getDiscomfortLevel() {
        return Math.abs(perceivedTemperature);
    }

    public float getHypothermiaRisk() {
        if (perceivedTemperature > HYPOTHERMIA_THRESHOLD) return 0.0f;
        return Math.min(1.0f, (HYPOTHERMIA_THRESHOLD - perceivedTemperature) / 0.3f);
    }

    public float getHeatstrokeRisk() {
        if (perceivedTemperature < HEATSTROKE_THRESHOLD) return 0.0f;
        return Math.min(1.0f, (perceivedTemperature - HEATSTROKE_THRESHOLD) / 0.3f);
    }

    public boolean isFreezing() {
        return perceivedTemperature < -0.5f;
    }

    public boolean isOverheating() {
        return perceivedTemperature > 0.5f;
    }

    public Map<String, Float> getStatus() {
        Map<String, Float> status = new HashMap<>();
        status.put("perceivedTemp", perceivedTemperature);
        status.put("discomfort", getDiscomfortLevel());
        status.put("hypothermiaRisk", getHypothermiaRisk());
        status.put("heatstrokeRisk", getHeatstrokeRisk());
        status.put("wetness", wetness);
        return status;
    }
}
