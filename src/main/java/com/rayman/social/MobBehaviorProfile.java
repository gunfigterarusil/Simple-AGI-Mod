package com.rayman.social;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.slf4j.Logger;

@SuppressWarnings("unused")
public record MobBehaviorProfile(
        String archetype,
        String habitat,
        String diet,
        String socialStyle,
        String temperament,
        boolean canBuild,
        boolean canFarm,
        boolean canUseTools,
        boolean canOpenDoors,
        boolean canTrade,
        boolean prefersWater,
        boolean avoidsSun,
        boolean packSocial,
        boolean avoidsPlayers,
        boolean harassesPlayers,
        boolean protectsAllies,
        boolean fleesFire,
        float baseCuriosity,
        float baseCaution,
        float baseAggression,
        double exploreSpeed,
        double attackRange,
        CognitiveTier tier
) {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static MobBehaviorProfile forMob(Mob mob) {
        EntityType<?> type = mob.getType();

        if (type == EntityType.WOLF) return wolf();
        if (type == EntityType.AXOLOTL) return axolotl();
        if (type == EntityType.VILLAGER) return villager();
        if (type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED) return zombie();
        if (type == EntityType.PIG) return pig();
        if (type == EntityType.COW || type == EntityType.SHEEP || type == EntityType.CHICKEN) return herdGrazer();
        if (type == EntityType.HORSE || type == EntityType.DONKEY || type == EntityType.MULE || type == EntityType.LLAMA) return herdMount();
        if (type == EntityType.CAT || type == EntityType.OCELOT) return skittishHunter();
        if (type == EntityType.FOX) return fox();
        if (type == EntityType.BEE) return bee();
        if (type == EntityType.RABBIT) return rabbit();
        if (type == EntityType.GOAT) return goat();
        if (type == EntityType.FROG) return amphibian();
        if (type == EntityType.TURTLE) return turtle();
        if (type == EntityType.DOLPHIN) return dolphin();
        if (type == EntityType.SQUID || type == EntityType.GLOW_SQUID || type == EntityType.COD || type == EntityType.SALMON || type == EntityType.TROPICAL_FISH || type == EntityType.PUFFERFISH) return aquaticAnimal();
        if (type == EntityType.SKELETON || type == EntityType.STRAY) return skeleton();
        if (type == EntityType.SPIDER || type == EntityType.CAVE_SPIDER) return spider();
        if (type == EntityType.CREEPER) return creeper();
        if (type == EntityType.ENDERMAN) return enderman();
        if (type == EntityType.PILLAGER || type == EntityType.VINDICATOR || type == EntityType.EVOKER || type == EntityType.WITCH) return raider();
        if (type == EntityType.IRON_GOLEM) return guardian();

        // H-12: unknown/modded mobs get PRIMITIVE tier (safest default) rather than SIMPLE.
        // SIMPLE would grant language and social exchange which are not appropriate for
        // arbitrary custom mobs. Log a warning so mod developers know to register their mob.
        LOGGER.warn("SimpleAGI: no behaviour profile for {}; using PRIMITIVE defaults.", type);
        return primitive();
    }

    public boolean allows(String capability) {
        return switch (capability) {
            case "build" -> canBuild;
            case "farm"  -> canFarm;
            case "tools" -> canUseTools;
            case "doors" -> canOpenDoors;
            // Trade requires both profile flag AND cognitive tier capability
            case "trade" -> canTrade && tier.canInitiateTrade;
            // M-16: unknown capability strings now default to FALSE — safer than silently allowing
            default -> false;
        };
    }

    /** Generic PRIMITIVE profile for unknown/modded mob types. */
    private static MobBehaviorProfile primitive() {
        return p("unknown", "generic", "unknown", "solitary", "passive",
                false, false, false, false, false, false, false, false, true, false, false, true,
                0.30f, 0.70f, 0.05f, 0.60, 4.0, CognitiveTier.PRIMITIVE);
    }

    // ── Species factory methods ───────────────────────────────────────────
    // Tier assignments follow biological cognitive complexity:
    //   PRIMITIVE   - fish, squid (reflex only)
    //   SIMPLE      - undead, spiders, creeper, wandering trader
    //   SOCIAL      - wolves, bees, dolphins, herd animals, axolotl, rabbit, bat, turtle, goat
    //   INTELLIGENT - fox, enderman, villager, raider, guardian
    //   SAPIENT     - BotEntity only (set in AIController, not here)

    private static MobBehaviorProfile wolf() {
        return p("pack_hunter", "forest/plains", "meat", "pack", "loyal_predator",
                false, false, false, false, false, false, false, true, false, false, true, true,
                0.55f, 0.35f, 0.65f, 1.05, 9.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile axolotl() {
        return p("water_dweller", "water/caves", "aquatic_prey", "small_group", "curious_waterbound",
                false, false, false, false, false, true, false, true, true, false, true, true,
                0.65f, 0.55f, 0.35f, 0.75, 7.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile villager() {
        return p("farmer_worker", "village", "crops", "community", "civilian_worker",
                false, true, true, true, true, false, false, true, true, false, true, true,
                0.35f, 0.8f, 0.05f, 0.65, 4.0, CognitiveTier.INTELLIGENT);
    }

    private static MobBehaviorProfile zombie() {
        return p("player_harasser", "darkness/ruins", "hostile", "horde", "relentless",
                false, false, false, false, false, false, true, true, false, true, false, false,
                0.25f, 0.25f, 0.9f, 0.9, 14.0, CognitiveTier.SIMPLE);
    }

    private static MobBehaviorProfile pig() {
        return p("grazer", "plains/farms", "plants", "herd", "timid_grazer",
                false, false, false, false, false, false, false, true, true, false, false, true,
                0.35f, 0.65f, 0.02f, 0.55, 3.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile herdGrazer() {
        return p("herd_grazer", "plains/farms", "plants", "herd", "timid",
                false, false, false, false, false, false, false, true, true, false, false, true,
                0.3f, 0.7f, 0.03f, 0.55, 3.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile herdMount() {
        return p("herd_mount", "plains/savanna", "plants", "herd", "flighty_strong",
                false, false, false, false, false, false, false, true, true, false, false, true,
                0.45f, 0.55f, 0.08f, 0.8, 4.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile skittishHunter() {
        return p("skittish_hunter", "village/forest", "small_prey", "solitary", "cautious_curious",
                false, false, false, false, false, false, false, false, true, false, false, true,
                0.75f, 0.8f, 0.15f, 0.9, 4.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile fox() {
        return p("opportunist", "taiga/forest", "mixed", "pair_or_solo", "sly_forager",
                false, false, false, false, false, false, false, false, true, false, false, true,
                0.85f, 0.65f, 0.25f, 0.9, 5.0, CognitiveTier.INTELLIGENT);
    }

    private static MobBehaviorProfile bee() {
        return p("hive_defender", "flower_forest", "nectar", "colony", "defensive_worker",
                false, false, false, false, false, false, false, true, true, false, true, true,
                0.5f, 0.45f, 0.4f, 0.75, 6.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile rabbit() {
        return p("prey_runner", "fields/desert", "plants", "loose_group", "very_timorous",
                false, false, false, false, false, false, false, true, true, false, false, true,
                0.55f, 0.9f, 0.01f, 0.95, 2.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile goat() {
        return p("mountain_ram", "mountains", "plants", "small_herd", "stubborn",
                false, false, false, false, false, false, false, true, true, false, true, true,
                0.55f, 0.45f, 0.35f, 0.8, 5.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile amphibian() {
        return p("amphibian", "swamp/water_edge", "small_prey", "loose_group", "water_seeking",
                false, false, false, false, false, true, false, true, true, false, false, true,
                0.55f, 0.55f, 0.12f, 0.65, 4.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile turtle() {
        return p("coastal_migrator", "beach/ocean", "seagrass", "loose_group", "slow_persistent",
                false, false, false, false, false, true, false, true, true, false, false, true,
                0.35f, 0.75f, 0.03f, 0.35, 3.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile dolphin() {
        return p("aquatic_scout", "ocean", "fish", "pod", "playful_social",
                false, false, false, false, false, true, false, true, false, false, true, true,
                0.9f, 0.35f, 0.25f, 1.2, 7.0, CognitiveTier.SOCIAL);
    }

    private static MobBehaviorProfile aquaticAnimal() {
        return p("aquatic_prey", "water", "aquatic", "school", "waterbound_prey",
                false, false, false, false, false, true, false, true, true, false, false, true,
                0.35f, 0.75f, 0.02f, 0.65, 2.0, CognitiveTier.PRIMITIVE);
    }

    private static MobBehaviorProfile skeleton() {
        return p("ranged_harasser", "darkness", "hostile", "loose_hostile", "calculating",
                false, false, false, false, false, false, true, false, false, true, false, false,
                0.3f, 0.35f, 0.75f, 0.85, 16.0, CognitiveTier.SIMPLE);
    }

    private static MobBehaviorProfile spider() {
        return p("ambush_hunter", "darkness/caves", "hostile", "loose_hostile", "ambusher",
                false, false, false, false, false, false, false, false, false, true, false, false,
                0.45f, 0.25f, 0.8f, 1.05, 10.0, CognitiveTier.SIMPLE);
    }

    private static MobBehaviorProfile creeper() {
        return p("stalker", "darkness", "hostile", "solitary", "silent_pressure",
                false, false, false, false, false, false, false, false, false, true, false, false,
                0.35f, 0.2f, 0.95f, 0.75, 12.0, CognitiveTier.SIMPLE);
    }

    private static MobBehaviorProfile enderman() {
        return p("territorial_wanderer", "end/overworld", "unknown", "solitary", "reactive_territorial",
                false, false, false, false, false, false, false, false, false, true, false, false,
                0.65f, 0.25f, 0.85f, 0.9, 14.0, CognitiveTier.INTELLIGENT);
    }

    private static MobBehaviorProfile raider() {
        return p("organized_raider", "outposts/villages", "hostile", "squad", "tactical_aggressor",
                false, false, true, true, false, false, false, true, false, true, true, false,
                0.45f, 0.35f, 0.85f, 0.85, 14.0, CognitiveTier.INTELLIGENT);
    }

    private static MobBehaviorProfile guardian() {
        return p("protector", "village", "none", "community_guardian", "defensive_guard",
                false, false, false, false, false, false, false, true, false, false, true, false,
                0.25f, 0.35f, 0.7f, 0.65, 16.0, CognitiveTier.INTELLIGENT);
    }

    private static MobBehaviorProfile wanderer() {
        return p("wanderer", "generic", "unknown", "loose", "cautious_wanderer",
                false, false, false, false, false, false, false, false, true, false, false, true,
                0.45f, 0.55f, 0.1f, 0.7, 5.0, CognitiveTier.SIMPLE);
    }

    private static MobBehaviorProfile p(
            String archetype,
            String habitat,
            String diet,
            String socialStyle,
            String temperament,
            boolean canBuild,
            boolean canFarm,
            boolean canUseTools,
            boolean canOpenDoors,
            boolean canTrade,
            boolean prefersWater,
            boolean avoidsSun,
            boolean packSocial,
            boolean avoidsPlayers,
            boolean harassesPlayers,
            boolean protectsAllies,
            boolean fleesFire,
            float baseCuriosity,
            float baseCaution,
            float baseAggression,
            double exploreSpeed,
            double attackRange,
            CognitiveTier tier
    ) {
        return new MobBehaviorProfile(
                archetype, habitat, diet, socialStyle, temperament,
                canBuild, canFarm, canUseTools, canOpenDoors, canTrade,
                prefersWater, avoidsSun, packSocial, avoidsPlayers, harassesPlayers,
                protectsAllies, fleesFire, baseCuriosity, baseCaution, baseAggression,
                exploreSpeed, attackRange, tier
        );
    }
}
