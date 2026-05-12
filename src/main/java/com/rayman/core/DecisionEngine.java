package com.rayman.core;

import com.rayman.action.ActionField;
import com.rayman.action.ActionIntent;
import com.rayman.personality.SelfModel;
import com.rayman.perception.PerceptionResult;
import com.rayman.perception.PerceptionResult.BodyState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Rule-based cognitive layer that translates a {@link MindContext} into
 * weighted action probabilities.
 *
 * All emotion, hormone, group-strength, and revenge inputs are factored in.
 * The result is a probability distribution (ActionField) that is then sampled
 * stochastically — not argmax — to produce the chosen intent.
 *
 * Phase 8: swap or chain this with NeuralCognitiveLayer via the CognitiveLayer interface.
 */
public class DecisionEngine implements CognitiveLayer {

    public static final DecisionEngine INSTANCE = new DecisionEngine();

    private static final Logger LOGGER = LogUtils.getLogger();

    // ── CognitiveLayer implementation ─────────────────────────────────────

    @Override
    public void process(MindContext ctx, ActionField field) {
        computeWeights(ctx, field);
    }

    // ── Core weight computation ────────────────────────────────────────────

    private static void computeWeights(MindContext ctx, ActionField field) {

        GroupCapabilityModel group = ctx.group;
        boolean hasThreat = ctx.nearestThreat != null;

        // ── FLEE ─────────────────────────────────────────────────────────
        double flee = 0.10
                + ctx.fear           * 0.45   // fear drives fleeing
                + ctx.cortisol       * 0.20   // chronic stress
                - ctx.confidence     * 0.25   // confidence reduces flee urge
                - group.strengthRatio * 0.30; // group reduces fear
        // Adrenaline panic spike only when already afraid
        if (ctx.adrenaline > 0.6f && ctx.fear > 0.4f) flee += ctx.adrenaline * 0.30;
        // Critical health
        if (ctx.healthRatio < 0.25f) flee += 1.8;
        else if (ctx.healthRatio < 0.45f) flee += 0.5;
        // Night time, non-aggressive
        if (ctx.isNight && ctx.aggressionTrait < 0.5f) flee += 0.15;
        // Revenge override: if dominant group, revenge kills flee urge.
        // BUG-FIX #9: ctx.group is NEVER null (MindContext constructor guarantees ALONE fallback),
        // so the outer null-check was dead code masking the real ALONE suppression path.
        float revengeAggression = ctx.revengeMotive > 0.3f ? revengeMotive(ctx) : 0f;
        flee -= revengeAggression * 0.60;
        if (hasThreat) field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), Math.max(0, flee));

        // ── ATTACK ───────────────────────────────────────────────────────
        if (hasThreat) {
            double attack = 0.05
                    + ctx.aggressionTrait    * 0.30
                    + ctx.hormoneAggression  * 0.35
                    + ctx.adrenaline         * 0.20   // fight-or-flight: adrenaline amplifies
                    - ctx.fear               * 0.25
                    - ctx.cortisol           * 0.15;  // chronic stress degrades combat
            // Group dominance → pack attack
            if (group.isDominant()) {
                attack += group.strengthRatio * 0.40;
                attack += group.groupMorale   * 0.20;
            }
            // Revenge: dominant group + active revenge → assault
            attack += revengeAggression * 0.80;
            // Night bonus for aggressive species
            if (ctx.isNight && ctx.aggressionTrait > 0.6f) attack += 0.30;
            // Close range: must fight
            if (ctx.threatDistanceSq < 9.0) attack += 0.60;

            LivingEntity target = ctx.revengeTargetEntity != null && ctx.revengeTargetEntity.isAlive()
                    ? ctx.revengeTargetEntity
                    : ctx.nearestThreat;
            // H-1: both revenge target and nearestThreat can be null → guard before attackEntity()
            if (target != null && target.isAlive()) {
                field.add(ActionIntent.attackEntity(target), Math.max(0, attack));
            }
        }

        // ── EXPLORE ──────────────────────────────────────────────────────
        double explore = 0.20
                + ctx.curiosityTrait * 0.30
                + ctx.dopamine       * 0.25  // dopamine drives exploration
                + ctx.loneliness     * 0.35  // loneliness → seeking social contact
                - ctx.grief          * 0.30  // grief → paralysis
                - ctx.fear           * 0.15;
        if (ctx.isSunrise)           explore += 0.25;
        if (ctx.isSunset || ctx.isNight) explore -= 0.20;
        field.add(ActionIntent.EXPLORE, Math.max(0.05, explore));

        // ── IDLE ─────────────────────────────────────────────────────────
        double idle = 0.10
                + ctx.grief    * 0.45  // grief → paralysis
                + ctx.cortisol * 0.15; // exhaustion → rest
        if (ctx.isNight && ctx.aggressionTrait < 0.5f) idle += 0.25;
        idle -= ctx.adrenaline * 0.20; // adrenaline → action, not rest
        field.add(ActionIntent.IDLE, Math.max(0.02, idle));

        // ── MOVE TO FOOD ─────────────────────────────────────────────────
        if (ctx.nearestFood != null) {
            double eatWeight = ctx.hungerRatio * 2.5
                    + (ctx.comfort < 0.3f ? 0.30 : 0)
                    - ctx.fear * 0.50; // fear suppresses feeding behaviour
            if (eatWeight > 0.1) {
                field.add(ActionIntent.moveTo(ctx.nearestFood), Math.max(0, eatWeight));
                field.add(ActionIntent.EAT, Math.max(0, eatWeight * 0.7));
            }
        }

        // ── SOCIAL MOVE (lonely → approach allies) ───────────────────────
        if (ctx.loneliness > 0.5f && ctx.sociability > 0.3f && group.allyCount == 0) {
            field.add(ActionIntent.EXPLORE, ctx.loneliness * ctx.sociability * 0.40);
        }

        // ── Phase 8: TEMPORAL THINKING ───────────────────────────────────
        // Night approaching → non-aggressive mobs seek shelter preemptively
        if (ctx.ticksToNight > 0 && ctx.ticksToNight < 3600 && !ctx.isNight) {
            float urgency = 1f - (ctx.ticksToNight / 3600f); // 0 = 3 min away, 1 = imminent
            if (ctx.aggressionTrait < 0.55f && ctx.homePosition != null) {
                field.add(ActionIntent.moveTo(ctx.homePosition), urgency * 0.90);
            }
            // Even aggressive mobs get a bit nervous as night falls
            if (ctx.isNight || urgency > 0.6f) {
                double shelterFlee = urgency * 0.25 * (1f - ctx.aggressionTrait);
                if (hasThreat) field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), shelterFlee);
            }
        }

        // Cave / low-light danger: underground with a danger memory → heightened fear
        if (ctx.isInCave) {
            double cavePenalty = ctx.lightLevel < 0.30f
                    ? 0.20 * (1f - ctx.lightLevel)  // very dark cave → extra flee urge
                    : 0.05;
            if (hasThreat) {
                field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), cavePenalty);
            }
            // Known threats are scarier than unknowns
            if (ctx.knownThreatNearby && hasThreat) {
                field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), 0.25);
                field.add(ActionIntent.attackEntity(ctx.nearestThreat), ctx.aggressionTrait * 0.40);
            }
        }

        // Semantic food memory: move toward an area with food history even without direct sight
        // C-5: hungerRatio=1 means FULL, =0 means STARVING → seek food only when hungry (<0.7)
        if (ctx.semanticFoodScore > 0.2f && ctx.nearestFood == null && ctx.hungerRatio < 0.7f) {
            field.add(ActionIntent.EXPLORE, ctx.semanticFoodScore * (1f - ctx.hungerRatio) * 0.60);
        }

        // ── Phase 7: LOCAL SIGNAL FIELD ──────────────────────────────────
        // DANGER signal: collective fear amplifies FLEE and ATTACK
        if (ctx.signalDanger > 0.2f) {
            if (hasThreat) {
                field.add(ActionIntent.attackEntity(ctx.nearestThreat), ctx.signalDanger * 0.30);
            }
            // Shared fear also raises personal flee urge even without direct sight
            double fleeBump = ctx.signalDanger * 0.50;
            if (hasThreat) field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), fleeBump);
        }

        // FOOD signal: follow social food-finding signal even if no personal sight
        if (ctx.signalFood > 0.2f && ctx.nearestFood == null) {
            double foodSignalWeight = ctx.signalFood * 0.80 * ctx.hungerRatio;
            if (foodSignalWeight > 0.05) field.add(ActionIntent.EXPLORE, foodSignalWeight);
        }

        // ATTACK signal: pack-attack coordination — push toward fighting the target
        if (ctx.signalAttack > 0.2f && hasThreat) {
            field.add(ActionIntent.attackEntity(ctx.nearestThreat), ctx.signalAttack * 0.60);
        }

        // HELP signal: rescue nearby wounded ally (requires sociability)
        if (ctx.signalHelp > 0.3f && ctx.sociability > 0.4f && hasThreat) {
            field.add(ActionIntent.attackEntity(ctx.nearestThreat),
                    ctx.signalHelp * ctx.sociability * 0.70);
        }

        // FIX B2: SAFE signal — nearby mobs broadcasting calm; promotes rest, reduces anxiety
        if (ctx.signalSafe > 0.3f) {
            field.add(ActionIntent.IDLE, ctx.signalSafe * 0.25);
            // Boost explore slightly — safe broadcast means "come here, it's OK"
            field.add(ActionIntent.EXPLORE, ctx.signalSafe * 0.10);
        }

        // FIX B2: RETREAT signal — shared-fear flee amplifier from panicking neighbours
        if (ctx.signalRetreat > 0.3f && hasThreat) {
            field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), ctx.signalRetreat * 0.50);
        }

        // ── Phase 9: WORLD MODEL BELIEFS ─────────────────────────────────
        // Current zone danger memory amplifies fear-based decisions
        if (ctx.zoneDanger > 0.35f) {
            double zoneFearBump = ctx.zoneDanger * 0.40;
            if (hasThreat) field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), zoneFearBump);
            // Suppress exploration in remembered danger zones
            field.add(ActionIntent.EXPLORE, -ctx.zoneDanger * 0.25);
        }
        // Unknown territory makes cautious mobs hesitate, curious ones explore
        if (ctx.zoneFamiliarity < 0.05f) {
            field.add(ActionIntent.EXPLORE, ctx.curiosityTrait * 0.30);
            if (ctx.aggressionTrait < 0.4f) {
                field.add(ActionIntent.IDLE, (1f - ctx.curiosityTrait) * 0.20);
            }
        }
        // Retreat to remembered safe zone at night or when zone is dangerous
        if (ctx.memorySafeZone != null) {
            boolean wantsRefuge = (ctx.isNight && ctx.aggressionTrait < 0.5f)
                    || ctx.zoneDanger > 0.50f
                    || (ctx.healthRatio < 0.35f && !hasThreat);
            if (wantsRefuge) {
                float refugeUrgency = ctx.isNight ? 0.70f : ctx.zoneDanger;
                field.add(ActionIntent.moveTo(ctx.memorySafeZone), refugeUrgency * 1.30);
            }
        }
        // Navigate toward remembered food zone when hungry and no food in sight
        // C-5: hunger < 0.60 means mob is at least 40% hungry — correct direction
        if (ctx.memoryFoodZone != null && ctx.nearestFood == null && ctx.hungerRatio < 0.60f) {
            double foodMemWeight = (1f - ctx.hungerRatio) * (1f - ctx.zoneFood) * 1.10;
            if (foodMemWeight > 0.10) field.add(ActionIntent.moveTo(ctx.memoryFoodZone), foodMemWeight);
        }
        // Rich food zone nearby → stay and forage (reduces explore urge)
        // C-5: hungerRatio < 0.80 = at least 20% hungry → correct direction
        if (ctx.zoneFood > 0.30f && ctx.hungerRatio < 0.80f) {
            field.add(ActionIntent.EXPLORE, -(ctx.zoneFood * 0.20));
        }

        // M-12: safety net — ensure field is never completely empty so softmax never divides by zero
        if (field.isEmpty()) {
            field.add(ActionIntent.IDLE, 0.10);
        }

        // ── Phase 10: LANGUAGE INFLUENCE ─────────────────────────────────
        // Heard words activate meaning vectors that nudge the decision field.
        // Only mobs with language (SOCIAL+) produce non-zero lang* values.
        if (ctx.cognitiveTier != null && ctx.cognitiveTier.hasLanguage()) {
            // Danger word heard → extra flee and/or attack weight
            if (ctx.langDanger > 0.2f && hasThreat) {
                field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), ctx.langDanger * 0.25);
                field.add(ActionIntent.attackEntity(ctx.nearestThreat),    ctx.langDanger * 0.15);
            }
            // Food word heard → explore toward food when hungry and no direct sight
            // C-5: hungerRatio < 0.75 means at least 25% hungry — correct direction
            if (ctx.langFood > 0.2f && ctx.nearestFood == null && ctx.hungerRatio < 0.75f) {
                field.add(ActionIntent.EXPLORE, ctx.langFood * 0.40 * (1f - ctx.hungerRatio));
            }
            // Safe word heard → reduce anxiety, promote idle rest
            if (ctx.langSafe > 0.2f) {
                field.add(ActionIntent.IDLE, ctx.langSafe * 0.20);
            }
            // Attack word heard → pack-attack coordination
            if (ctx.langAttack > 0.2f && hasThreat) {
                field.add(ActionIntent.attackEntity(ctx.nearestThreat), ctx.langAttack * 0.35);
            }
            // Retreat word heard → shared-fear flee amplifier
            if (ctx.langRetreat > 0.2f && hasThreat) {
                field.add(ActionIntent.FLEE.withTarget(ctx.nearestThreat), ctx.langRetreat * 0.40);
            }
            // Contact word heard → seek social proximity when lonely
            if (ctx.langContact > 0.2f && ctx.loneliness > 0.3f) {
                field.add(ActionIntent.EXPLORE, ctx.langContact * ctx.loneliness * 0.30);
            }
        }

        // ── Phase 4: HOME PULL ────────────────────────────────────────────
        if (ctx.homesickness > 0.3f && ctx.homePosition != null) {
            field.add(ActionIntent.moveTo(ctx.homePosition), ctx.homesickness * 1.20);
        }

        // ── ADRENALINE: amplify whatever is already winning ──────────────
        if (ctx.adrenaline > 0.5f) {
            field.amplifyLeading(ctx.adrenaline * 0.25f);
        }

        // ── COGNITIVE LOAD dampening (Phase 8 hook) ──────────────────────
        if (ctx.cognitiveLoad > 0.5f) {
            field.addNoise(ctx.cognitiveLoad * 0.10);
        }

        LOGGER.debug("DecisionEngine: fear={} conf={} revenge={} group={} adr={} sigD={} sigA={} home={}",
                ctx.fear, ctx.confidence, ctx.revengeMotive, group.state,
                ctx.adrenaline, ctx.signalDanger, ctx.signalAttack, ctx.homesickness);
    }

    /** Compute effective revenge aggression boost given group state. */
    private static float revengeMotive(MindContext ctx) {
        return switch (ctx.group.state) {
            case DOMINANT  -> ctx.revengeMotive * 0.85f;
            case CONTESTED -> ctx.revengeMotive * 0.40f;
            // FIX C1: ALONE mobs still have partial revenge drive (was 0 before)
            case ALONE     -> ctx.revengeMotive * 0.20f;
            default        -> 0f;
        };
    }

    // ── Legacy API ────────────────────────────────────────────────────────

    /**
     * Legacy entry point used by AIController for BotEntity decisions.
     * Builds a best-effort MindContext from perception and SelfModel,
     * then delegates to {@link #process(MindContext, ActionField)}.
     *
     * @deprecated Build a proper {@link MindContext} and call
     *             {@link #INSTANCE#process(MindContext, ActionField)} directly.
     */
    @Deprecated
    public static void populateActionField(
            PerceptionResult perception,
            ActionField field,
            SelfModel personality) {

        if (perception == null || perception.bodyState == null) {
            field.add(ActionIntent.IDLE, 1.0);
            return;
        }

        BodyState state = perception.bodyState;
        float healthRatio = state.health / state.maxHealth;
        float hungerRatio = 1.0f - (state.hunger / 20.0f);

        // Nearest hostile from visible + peripheral
        List<LivingEntity> candidates = new ArrayList<>();
        if (perception.visibleEntities  != null) candidates.addAll(perception.visibleEntities);
        if (perception.peripheralEntities != null) candidates.addAll(perception.peripheralEntities);

        LivingEntity nearestHostile = null;
        double nearestHostileDist   = Double.MAX_VALUE;
        for (LivingEntity entity : candidates) {
            if (entity == null || !entity.isAlive()) continue;
            double dist = entity.distanceToSqr(state.position.x, state.position.y, state.position.z);
            boolean isHostile = false;
            if (entity instanceof Mob mob && mob.getTarget() == perception.bot) isHostile = true;
            // BUG-FIX #21: dist is distanceToSqr, not linear distance.
            // 16.0 sq ≈ 4 blocks — original comment intended "within 4 blocks = must react".
            // Renamed threshold to 256.0 to match the intended "within 16 blocks" detection range.
            if (dist < 256.0) isHostile = true;
            if (isHostile && dist < nearestHostileDist) { nearestHostileDist = dist; nearestHostile = entity; }
        }

        // Nearest food
        Vec3 nearestFood = null;
        for (ItemEntity item : perception.nearbyItems) {
            if (item != null && item.getItem().isEdible()) { nearestFood = item.position(); break; }
        }

        // Build minimal MindContext from legacy inputs
        MindContext.Builder b = MindContext.builder()
                .nearestThreat(nearestHostile)
                .threatDistanceSq(nearestHostileDist)
                .nearestFood(nearestFood)
                .healthRatio(healthRatio)
                .hungerRatio(hungerRatio);

        if (personality != null) {
            b.aggressionTrait((float) personality.aggression)
             .curiosityTrait((float) personality.curiosity)
             .riskTolerance((float) personality.riskTolerance)
             .boredom((float) personality.getBoredom())
             .confidence((float) personality.getConfidence())
             .fear(personality.getStress() > 0.5f ? (personality.getStress() - 0.5f) * 0.6f : 0f);
        }

        // Temporal from body state (day/night approximate)
        // (Full temporal info requires ServerLevel access; use defaults here)

        INSTANCE.process(b.build(), field);
    }
}
