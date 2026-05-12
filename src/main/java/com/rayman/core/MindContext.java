package com.rayman.core;

import com.rayman.social.CognitiveTier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The full subjective mental state of an entity at one decision tick.
 *
 * All inputs — perception, emotions, hormones, group assessment, memory,
 * spatial signals, and attachment — are aggregated here before being passed
 * to a {@link CognitiveLayer}.
 *
 * Phase 8 note: {@code cognitiveLoad} and {@code uncertaintyLevel} are
 * reserved for the neural layer / HTN planner.
 */
public final class MindContext {

    // ── Perception snapshot ───────────────────────────────────────────────
    public final LivingEntity nearestThreat;
    public final double       threatDistanceSq;   // squared, cheap to compute
    public final Vec3         nearestFood;         // null if no food visible
    public final float        healthRatio;         // 0–1
    public final float        hungerRatio;         // 0 = full, 1 = starving

    // ── Emotional state (from FeelingsSystem) ────────────────────────────
    public final float fear;
    public final float confidence;
    public final float grief;
    public final float loneliness;
    public final float comfort;
    public final float peacefulness;

    // ── Hormonal state (from HormoneSystem) ──────────────────────────────
    public final float adrenaline;         // fight-or-flight amplifier
    public final float cortisol;           // chronic stress, degrades decisions
    public final float dopamine;           // reward / exploration drive
    public final float serotonin;          // stability and mood baseline
    public final float oxytocin;           // social trust and bonding
    public final float hormoneAggression;  // combat readiness hormone

    // ── Personality traits ────────────────────────────────────────────────
    public final float aggressionTrait;
    public final float curiosityTrait;
    public final float riskTolerance;
    public final float sociability;
    public final float boredom;

    // ── Group state ───────────────────────────────────────────────────────
    public final GroupCapabilityModel group;

    // ── Revenge / dominance motive ────────────────────────────────────────
    public final float        revengeMotive;       // 0–1
    public final LivingEntity revengeTargetEntity; // live reference, may be null

    // ── Memory-derived ────────────────────────────────────────────────────
    public final float locationDangerScore;

    // ── Temporal state ────────────────────────────────────────────────────
    public final boolean isNight;   // dayTime 13800–24000
    public final boolean isSunset;  // dayTime 12000–13800
    public final boolean isSunrise; // FIX D1: sunrise window is 23000–24000/0, NOT 22000–24000
    public final long    dayTime;   // raw 0–24000

    // ── Phase 8: Temporal thinking ────────────────────────────────────────
    /** Ticks until nightfall; 0 if already night. */
    public final long  ticksToNight;
    /** Ticks until dawn; 0 if already day. */
    public final long  ticksToDay;
    /** True when the entity is underground (no sky access). */
    public final boolean isInCave;
    /** Sky light level 0–15 normalized to 0–1. */
    public final float lightLevel;
    /** True if a UUID-recognized threat is nearby (entity continuity). */
    public final boolean knownThreatNearby;
    /** Remembered food density near current position (from SemanticMemory). */
    public final float semanticFoodScore;

    // ── Phase 7: Local signal field readings ─────────────────────────────
    /** Combined DANGER signal intensity sensed within perception radius (0–1). */
    public final float signalDanger;
    /** Combined FOOD signal intensity sensed within perception radius (0–1). */
    public final float signalFood;
    /** Combined ATTACK (pack-attack) signal intensity (0–1). */
    public final float signalAttack;
    /** Combined HELP signal intensity from nearby wounded allies (0–1). */
    public final float signalHelp;
    /** FIX B2: SAFE signal — nearby mobs broadcasting that this area is calm (0–1). */
    public final float signalSafe;
    /** FIX B2: RETREAT signal — nearby mobs signalling shared danger and withdrawal (0–1). */
    public final float signalRetreat;

    // ── Phase 4: Attachment ───────────────────────────────────────────────
    /** How strongly pulled toward home right now (0 = at home, 1 = very far/night). */
    public final float homesickness;
    /** Home position from AttachmentSystem, null if no home set. */
    public final Vec3  homePosition;

    // ── Phase 9: WorldModel beliefs ──────────────────────────────────────
    /** Danger belief for the current grid zone (from WorldModel). */
    public final float zoneDanger;
    /** Food belief for the current grid zone. */
    public final float zoneFood;
    /** Familiarity of the current zone (0 = unknown, 1 = home territory). */
    public final float zoneFamiliarity;
    /** Nearest remembered safe zone; null if none in memory. */
    public final Vec3  memorySafeZone;
    /** Nearest remembered food zone; null if none in memory. */
    public final Vec3  memoryFoodZone;

    // ── Phase 8 reserved ─────────────────────────────────────────────────
    public final float cognitiveLoad;    // 0 = clear, 1 = overwhelmed
    public final float uncertaintyLevel; // 0 = certain, 1 = very uncertain

    // ── Phase 10: Emergent language meanings ──────────────────────────────
    /** Heard-word activation for DANGER slot (0–1). Drives extra flee/attack urgency. */
    public final float langDanger;
    /** Heard-word activation for FOOD slot. Nudges toward exploration when hungry. */
    public final float langFood;
    /** Heard-word activation for SAFE slot. Reduces anxiety, promotes rest. */
    public final float langSafe;
    /** Heard-word activation for ATTACK slot. Amplifies coordinated aggression. */
    public final float langAttack;
    /** Heard-word activation for RETREAT slot. Adds shared-fear flee weight. */
    public final float langRetreat;
    /** Heard-word activation for CONTACT slot. Promotes approach when lonely. */
    public final float langContact;
    /** Cognitive tier of this mob — null for mobs not in the tier system. */
    public final CognitiveTier cognitiveTier;

    // ─────────────────────────────────────────────────────────────────────

    private MindContext(Builder b) {
        this.nearestThreat        = b.nearestThreat;
        this.threatDistanceSq     = b.threatDistanceSq;
        this.nearestFood          = b.nearestFood;
        this.healthRatio          = b.healthRatio;
        this.hungerRatio          = b.hungerRatio;
        this.fear                 = b.fear;
        this.confidence           = b.confidence;
        this.grief                = b.grief;
        this.loneliness           = b.loneliness;
        this.comfort              = b.comfort;
        this.peacefulness         = b.peacefulness;
        this.adrenaline           = b.adrenaline;
        this.cortisol             = b.cortisol;
        this.dopamine             = b.dopamine;
        this.serotonin            = b.serotonin;
        this.oxytocin             = b.oxytocin;
        this.hormoneAggression    = b.hormoneAggression;
        this.aggressionTrait      = b.aggressionTrait;
        this.curiosityTrait       = b.curiosityTrait;
        this.riskTolerance        = b.riskTolerance;
        this.sociability          = b.sociability;
        this.boredom              = b.boredom;
        this.group                = b.group != null ? b.group : GroupCapabilityModel.ALONE;
        this.revengeMotive        = b.revengeMotive;
        this.revengeTargetEntity  = b.revengeTargetEntity;
        this.locationDangerScore  = b.locationDangerScore;
        this.isNight              = b.isNight;
        this.isSunset             = b.isSunset;
        this.isSunrise            = b.isSunrise;
        this.dayTime              = b.dayTime;
        this.ticksToNight         = b.ticksToNight;
        this.ticksToDay           = b.ticksToDay;
        this.isInCave             = b.isInCave;
        this.lightLevel           = b.lightLevel;
        this.knownThreatNearby    = b.knownThreatNearby;
        this.semanticFoodScore    = b.semanticFoodScore;
        this.signalDanger         = b.signalDanger;
        this.signalFood           = b.signalFood;
        this.signalAttack         = b.signalAttack;
        this.signalHelp           = b.signalHelp;
        this.signalSafe           = b.signalSafe;
        this.signalRetreat        = b.signalRetreat;
        this.homesickness         = b.homesickness;
        this.homePosition         = b.homePosition;
        this.zoneDanger           = b.zoneDanger;
        this.zoneFood             = b.zoneFood;
        this.zoneFamiliarity      = b.zoneFamiliarity;
        this.memorySafeZone       = b.memorySafeZone;
        this.memoryFoodZone       = b.memoryFoodZone;
        this.cognitiveLoad        = b.cognitiveLoad;
        this.uncertaintyLevel     = b.uncertaintyLevel;
        this.langDanger           = b.langDanger;
        this.langFood             = b.langFood;
        this.langSafe             = b.langSafe;
        this.langAttack           = b.langAttack;
        this.langRetreat          = b.langRetreat;
        this.langContact          = b.langContact;
        this.cognitiveTier        = b.cognitiveTier;
    }

    public static Builder builder() { return new Builder(); }

    // ─────────────────────────── Builder ─────────────────────────────────

    public static final class Builder {
        LivingEntity nearestThreat     = null;
        double       threatDistanceSq  = Double.MAX_VALUE;
        Vec3         nearestFood       = null;
        float        healthRatio       = 1f;
        float        hungerRatio       = 0f;
        float        fear              = 0f;
        float        confidence        = 0.5f;
        float        grief             = 0f;
        float        loneliness        = 0f;
        float        comfort           = 0.5f;
        float        peacefulness      = 0.5f;
        float        adrenaline        = 0f;
        float        cortisol          = 0f;
        float        dopamine          = 0.5f;
        float        serotonin         = 0.5f;
        float        oxytocin          = 0f;
        float        hormoneAggression = 0f;
        float        aggressionTrait   = 0.3f;
        float        curiosityTrait    = 0.5f;
        float        riskTolerance     = 0.5f;
        float        sociability       = 0.3f;
        float        boredom           = 0f;
        GroupCapabilityModel group     = null;
        float        revengeMotive     = 0f;
        LivingEntity revengeTargetEntity = null;
        float        locationDangerScore = 0f;
        boolean      isNight           = false;
        boolean      isSunset          = false;
        boolean      isSunrise         = false;
        long         dayTime           = 0L;
        long         ticksToNight      = 0L;
        long         ticksToDay        = 0L;
        boolean      isInCave          = false;
        float        lightLevel        = 1f;
        boolean      knownThreatNearby = false;
        float        semanticFoodScore = 0f;
        float        signalDanger      = 0f;
        float        signalFood        = 0f;
        float        signalAttack      = 0f;
        float        signalHelp        = 0f;
        float        signalSafe        = 0f;
        float        signalRetreat     = 0f;
        float        homesickness      = 0f;
        Vec3         homePosition      = null;
        float        zoneDanger        = 0f;
        float        zoneFood          = 0f;
        float        zoneFamiliarity   = 0f;
        Vec3         memorySafeZone    = null;
        Vec3         memoryFoodZone    = null;
        float        cognitiveLoad     = 0f;
        float        uncertaintyLevel  = 0f;
        float        langDanger        = 0f;
        float        langFood          = 0f;
        float        langSafe          = 0f;
        float        langAttack        = 0f;
        float        langRetreat       = 0f;
        float        langContact       = 0f;
        CognitiveTier cognitiveTier    = null;

        public Builder nearestThreat(LivingEntity v)      { nearestThreat = v; return this; }
        public Builder threatDistanceSq(double v)          { threatDistanceSq = v; return this; }
        public Builder nearestFood(Vec3 v)                 { nearestFood = v; return this; }
        public Builder healthRatio(float v)                { healthRatio = clamp(v); return this; }
        public Builder hungerRatio(float v)                { hungerRatio = clamp(v); return this; }
        public Builder fear(float v)                       { fear = clamp(v); return this; }
        public Builder confidence(float v)                 { confidence = clamp(v); return this; }
        public Builder grief(float v)                      { grief = clamp(v); return this; }
        public Builder loneliness(float v)                 { loneliness = clamp(v); return this; }
        // BUG-FIX #24: comfort has bipolar range -1..1 (FeelingsSystem allows -1 for misery).
        // Using the standard clamp(0..1) erases all negative comfort → always looks neutral.
        public Builder comfort(float v)                    { comfort = Math.max(-1f, Math.min(1f, v)); return this; }
        public Builder peacefulness(float v)               { peacefulness = clamp(v); return this; }
        public Builder adrenaline(float v)                 { adrenaline = clamp(v); return this; }
        public Builder cortisol(float v)                   { cortisol = clamp(v); return this; }
        public Builder dopamine(float v)                   { dopamine = clamp(v); return this; }
        public Builder serotonin(float v)                  { serotonin = clamp(v); return this; }
        public Builder oxytocin(float v)                   { oxytocin = clamp(v); return this; }
        public Builder hormoneAggression(float v)          { hormoneAggression = clamp(v); return this; }
        public Builder aggressionTrait(float v)            { aggressionTrait = clamp(v); return this; }
        public Builder curiosityTrait(float v)             { curiosityTrait = clamp(v); return this; }
        public Builder riskTolerance(float v)              { riskTolerance = clamp(v); return this; }
        public Builder sociability(float v)                { sociability = clamp(v); return this; }
        public Builder boredom(float v)                    { boredom = clamp(v); return this; }
        public Builder group(GroupCapabilityModel v)       { group = v; return this; }
        public Builder revengeMotive(float v)              { revengeMotive = clamp(v); return this; }
        public Builder revengeTargetEntity(LivingEntity v) { revengeTargetEntity = v; return this; }
        public Builder locationDangerScore(float v)        { locationDangerScore = v; return this; }
        public Builder isNight(boolean v)                  { isNight = v; return this; }
        public Builder isSunset(boolean v)                 { isSunset = v; return this; }
        public Builder isSunrise(boolean v)                { isSunrise = v; return this; }
        public Builder dayTime(long v)                     { dayTime = v; return this; }
        public Builder ticksToNight(long v)                { ticksToNight = Math.max(0, v); return this; }
        public Builder ticksToDay(long v)                  { ticksToDay = Math.max(0, v); return this; }
        public Builder isInCave(boolean v)                 { isInCave = v; return this; }
        public Builder lightLevel(float v)                 { lightLevel = clamp(v); return this; }
        public Builder knownThreatNearby(boolean v)        { knownThreatNearby = v; return this; }
        public Builder semanticFoodScore(float v)          { semanticFoodScore = clamp(v); return this; }
        public Builder signalDanger(float v)               { signalDanger = clamp(v); return this; }
        public Builder signalFood(float v)                 { signalFood = clamp(v); return this; }
        public Builder signalAttack(float v)               { signalAttack = clamp(v); return this; }
        public Builder signalHelp(float v)                 { signalHelp = clamp(v); return this; }
        public Builder signalSafe(float v)                 { signalSafe = clamp(v); return this; }
        public Builder signalRetreat(float v)              { signalRetreat = clamp(v); return this; }
        public Builder homesickness(float v)               { homesickness = clamp(v); return this; }
        public Builder homePosition(Vec3 v)                { homePosition = v; return this; }
        public Builder zoneDanger(float v)                 { zoneDanger = clamp(v); return this; }
        public Builder zoneFood(float v)                   { zoneFood = clamp(v); return this; }
        public Builder zoneFamiliarity(float v)            { zoneFamiliarity = clamp(v); return this; }
        public Builder memorySafeZone(Vec3 v)              { memorySafeZone = v; return this; }
        public Builder memoryFoodZone(Vec3 v)              { memoryFoodZone = v; return this; }
        public Builder cognitiveLoad(float v)              { cognitiveLoad = clamp(v); return this; }
        public Builder uncertaintyLevel(float v)           { uncertaintyLevel = clamp(v); return this; }
        public Builder langDanger(float v)                 { langDanger = clamp(v); return this; }
        public Builder langFood(float v)                   { langFood = clamp(v); return this; }
        public Builder langSafe(float v)                   { langSafe = clamp(v); return this; }
        public Builder langAttack(float v)                 { langAttack = clamp(v); return this; }
        public Builder langRetreat(float v)                { langRetreat = clamp(v); return this; }
        public Builder langContact(float v)                { langContact = clamp(v); return this; }
        public Builder cognitiveTier(CognitiveTier v)      { cognitiveTier = v; return this; }

        public MindContext build() { return new MindContext(this); }

        private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }
    }
}
