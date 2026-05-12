package com.rayman.perception;

import com.rayman.body.BotEntity;
import net.minecraft.world.level.Level;

/**
 * Calculates dynamic visibility ranges based on environmental conditions.
 * Modifies base vision stats according to time of day, weather, and location.
 */
public class DynamicVisibility {

    // Base stats
    public static final float BASE_CONE_RANGE = 64.0f;
    public static final float BASE_PERIPHERAL_RANGE = 16.0f;
    public static final float BASE_CONE_ANGLE = 90.0f; // degrees, 45 each side
    public static final float BASE_PERIPHERAL_ANGLE = 90.0f; // on each side, beyond cone

    // Environmental modifiers (multiplicative)
    private static final float NIGHT_MODIFIER = 0.60f;    // -40%
    private static final float RAIN_MODIFIER = 0.80f;     // -20%
    private static final float CAVE_MODIFIER = 0.70f;     // -30%
    private static final float WATER_MODIFIER = 0.50f;     // -50%
    private static final float FOG_MODIFIER = 0.75f;      // -25%

    /**
     * Calculates the effective visibility range for the given bot.
     * Factors: night, rain, caves/underground, water submersion, fog weather.
     *
     * @param bot the bot to calculate visibility for
     * @return effective visibility range in blocks
     */
    public static float getVisibilityRange(BotEntity bot) {
        Level level = bot.level();
        float range = BASE_CONE_RANGE;

        // Night time
        if (!level.isDay()) {
            range *= NIGHT_MODIFIER;
        }

        // Rain
        if (level.isRainingAt(bot.blockPosition())) {
            range *= RAIN_MODIFIER;
        }

        // Cave / underground (simple heuristic: sky not visible and low light)
        if (level.canSeeSky(bot.blockPosition())) {
            // Above ground, no cave modifier
        } else {
            // Under cover and below sea level roughly
            if (bot.getY() < 60) {
                range *= CAVE_MODIFIER;
            }
        }

        // In water
        if (bot.isInWater()) {
            range *= WATER_MODIFIER;
        }

        // Foggy weather (thunderstorms count as foggy)
        if (level.isThundering() || level.getRainLevel(1.0f) > 0.8f) {
            range *= FOG_MODIFIER;
        }

        return Math.max(range, 4.0f); // minimum 4 blocks
    }

    /**
     * Returns the effective peripheral vision range.
     */
    public static float getPeripheralRange(BotEntity bot) {
        // Peripheral range scales with the same environmental factors
        float ratio = getVisibilityRange(bot) / BASE_CONE_RANGE;
        return BASE_PERIPHERAL_RANGE * ratio;
    }
}
