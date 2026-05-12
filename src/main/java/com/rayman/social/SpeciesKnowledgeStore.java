package com.rayman.social;

import com.rayman.language.LexiconEntry;
import com.rayman.language.SpeciesLexicon;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SpeciesKnowledgeStore {
    private static final Map<EntityType<?>, Lineage> LINEAGES = new HashMap<>();

    private SpeciesKnowledgeStore() {
    }

    public static SpeciesMind createMind(Mob mob, MobBehaviorProfile profile) {
        return new SpeciesMind(profile, lineageFor(mob.getType()));
    }

    public static void inheritFromDeath(Mob mob, MobBehaviorProfile profile, SpeciesMind mind, DamageSource source) {
        if (mob == null || profile == null || mind == null) return;
        Lineage lineage = lineageFor(mob.getType());
        boolean killedByPlayer = source != null && source.getEntity() instanceof Player;
        lineage.inherit(profile, mind, killedByPlayer);
    }

    public static Lineage lineageFor(EntityType<?> type) {
        return LINEAGES.computeIfAbsent(type, ignored -> new Lineage());
    }

    public static class Lineage {
        private int generations;
        private int inheritedDeaths;
        private float inheritedCaution;
        private float inheritedAggression;
        private float inheritedCuriosity;
        private float inheritedPlayerHostility;
        private float inheritedWaterAffinity;

        /** Shared vocabulary that survives across generations (linguistic inheritance). */
        private final SpeciesLexicon speciesLexicon = new SpeciesLexicon();

        public SpeciesLexicon getSpeciesLexicon() { return speciesLexicon; }

        /**
         * Absorb inheritable language entries from a dying mob into the species lexicon.
         * {@code lifeWeight} scales how strongly the words are inherited
         * (longer-lived mobs contribute more confidently).
         */
        public void inheritLanguage(List<LexiconEntry> entries, float lifeWeight) {
            if (entries == null || entries.isEmpty()) return;
            long approxTick = System.currentTimeMillis() / 50; // approximate if no game tick available
            for (LexiconEntry e : entries) {
                speciesLexicon.absorb(e, lifeWeight * 0.70f);
            }
            speciesLexicon.decay(approxTick);
        }

        private void inherit(MobBehaviorProfile profile, SpeciesMind mind, boolean killedByPlayer) {
            generations++;
            inheritedDeaths++;

            float lifeWeight = Math.min(1.0f, mind.livedTicks() / 2400.0f);
            float threatWeight = Math.min(1.0f, mind.threatEncounters() / 8.0f);
            inheritedCaution = blend(inheritedCaution, (mind.caution() * 0.6f) + (threatWeight * 0.3f), 0.12f + lifeWeight * 0.08f);
            inheritedAggression = blend(inheritedAggression, mind.aggression() * 0.35f, 0.08f);
            inheritedCuriosity = blend(inheritedCuriosity, mind.curiosity() * 0.2f, 0.06f);
            inheritedWaterAffinity = blend(inheritedWaterAffinity, mind.waterAffinity() * 0.25f, profile.prefersWater() ? 0.12f : 0.03f);

            if (killedByPlayer) {
                inheritedPlayerHostility = blend(inheritedPlayerHostility, 0.65f, 0.18f);
                inheritedCaution = blend(inheritedCaution, 0.8f, 0.12f);
            } else {
                inheritedPlayerHostility = blend(inheritedPlayerHostility, mind.playerHostility() * 0.45f, 0.05f);
            }
        }

        public int generations() {
            return generations;
        }

        public int inheritedDeaths() {
            return inheritedDeaths;
        }

        public float inheritedCaution() {
            return inheritedCaution;
        }

        public float inheritedAggression() {
            return inheritedAggression;
        }

        public float inheritedCuriosity() {
            return inheritedCuriosity;
        }

        public float inheritedPlayerHostility() {
            return inheritedPlayerHostility;
        }

        public float inheritedWaterAffinity() {
            return inheritedWaterAffinity;
        }

        private float blend(float current, float learned, float rate) {
            float value = current + ((learned - current) * rate);
            return Math.max(0.0f, Math.min(1.0f, value));
        }
    }
}
