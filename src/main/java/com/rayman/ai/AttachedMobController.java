package com.rayman.ai;

import com.mojang.logging.LogUtils;
import com.rayman.Config;
import com.rayman.SimpleAgi;
import com.rayman.action.ActionField;
import com.rayman.action.ActionIntent;
import com.rayman.body.MobAgentBody;
import com.rayman.body.core.BodyState;
import com.rayman.body.core.HormoneSystem;
import com.rayman.body.core.Homeostasis;
import com.rayman.core.DecisionEngine;
import com.rayman.core.GroupCapabilityModel;
import com.rayman.core.MindContext;
import com.rayman.core.RevengeMotive;
import com.rayman.core.MicroBehaviorSystem;
import com.rayman.core.RoleSystem;
import com.rayman.language.LanguageSystem;
import com.rayman.language.LexiconEntry;
import com.rayman.language.SpeciesLexicon;
import com.rayman.language.Utterance;
import com.rayman.memory.MemorySystem;
import com.rayman.memory.PersistentMemoryManager;
import com.rayman.personality.FeelingsSystem;
import com.rayman.social.AttachmentSystem;
import com.rayman.social.CognitiveTier;
import com.rayman.social.LocalSignalField;
import com.rayman.social.MobBehaviorProfile;
import com.rayman.social.ResourceExchangeSystem;
import com.rayman.social.SocialExchangeSystem;
import com.rayman.social.SocialMemory;
import com.rayman.social.SpeciesKnowledgeStore;
import com.rayman.social.SpeciesMind;
import com.rayman.world.WorldModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = SimpleAgi.MODID)
public class AttachedMobController {
    private static final Logger LOGGER = LogUtils.getLogger();
    // C-2: all static maps use ConcurrentHashMap — Forge event callbacks (LivingDeathEvent,
    // EntityJoinLevelEvent) can fire on threads other than the main server tick thread,
    // causing ConcurrentModificationException with plain HashMap.
    private static final Map<UUID, ControlledMob>      AGENTS           = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3>               EXPLORE_TARGETS  = new ConcurrentHashMap<>();

    // ── Per-mob caches (avoids recomputing every tick) ────────────────────
    private static final Map<UUID, Vec3>               CACHED_FOOD_POS  = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3>               CACHED_SAFE_ZONE = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3>               CACHED_FOOD_ZONE = new ConcurrentHashMap<>();
    private static final Map<UUID, GroupCapabilityModel> CACHED_GROUP   = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3>               CACHED_WATER_POS = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean>            PREV_HAD_THREAT  = new ConcurrentHashMap<>();

    // ── Throttle intervals (game-ticks; AI-ticked every Config.aiTickInterval) ──
    // Staggered by mob.getId() so the load is spread across many game-ticks.
    private static final int SOCIAL_INTERVAL  = 40;   // social exchange ~every 2 s per mob
    private static final int FOOD_INTERVAL    = 25;   // food scan ~every 1.25 s per mob
    private static final int GROUP_INTERVAL   = 30;   // group model ~every 1.5 s per mob
    private static final int ZONE_INTERVAL    = 40;   // WorldModel zone queries ~every 2 s per mob
    private static final int WM_TICK_INTERVAL = 20;   // WorldModel belief decay ~every 1 s per mob

    /**
     * Hard cap on simultaneously active AGI agents. Prevents OOM on large worlds.
     * Configurable via common config (Config.maxAgents, default 150).
     */
    private static int maxAgents() {
        int v = Config.maxAgents;
        return v > 0 ? v : 150;
    }

    private static int tickCounter = 0;

    /**
     * PERF: LOD (Level of Detail) thresholds.
     * Mobs within NEAR_SQ of a player → full AI.
     * Between NEAR_SQ and FAR_SQ                → half rate (skip every other AI tick).
     * Beyond FAR_SQ                              → quarter rate (skip 3 of 4 AI ticks).
     * This dramatically reduces entity-scan cost for mobs outside player view distance.
     */
    private static final double LOD_NEAR_SQ = 32.0 * 32.0;   // 32 blocks
    private static final double LOD_FAR_SQ  = 64.0 * 64.0;   // 64 blocks
    private static int lodCounter = 0;  // global LOD sub-cycle counter

    private AttachedMobController() {}

    // ── Attach / Detach ───────────────────────────────────────────────────

    public static boolean attach(Mob mob) {
        if (mob == null || !mob.isAlive()) return false;
        if (AGENTS.size() >= maxAgents()) return false;          // configurable hard cap

        MobBehaviorProfile profile = MobBehaviorProfile.forMob(mob);
        PersistentMemoryManager pmm = PersistentMemoryManager.getInstance();

        AgiGoal agiGoal = new AgiGoal();
        mob.goalSelector.addGoal(0, agiGoal);
        mob.targetSelector.removeAllGoals(g -> true);

        // Tier-aware construction: memory depth and WorldModel resolution scale with cognition
        CognitiveTier tier = profile.tier();
        SpeciesLexicon speciesLexicon = SpeciesKnowledgeStore.lineageFor(mob.getType()).getSpeciesLexicon();
        LanguageSystem language = tier.hasLanguage() ? new LanguageSystem(tier, speciesLexicon) : null;

        // Load species lexicon from disk if PMM is available (bootstrap on first spawn per session)
        if (pmm != null && language != null) {
            SpeciesLexicon loaded = pmm.loadSpeciesLexicon(mob.getType().toString());
            if (loaded.size() > 0) {
                // Merge loaded lexicon into the live species lexicon
                for (LexiconEntry e : loaded.topEntries(SpeciesLexicon.MAX_ENTRIES)) {
                    speciesLexicon.absorb(e, 1.0f);
                }
            }
        }

        ControlledMob controlled = new ControlledMob(
                new MobAgentBody(mob), profile,
                new SocialMemory(), SpeciesKnowledgeStore.createMind(mob, profile),
                agiGoal, new MemorySystem(tier.memoryCapacity),
                new FeelingsSystem(), new RevengeMotive(),
                new AttachmentSystem(mob.position()), new MicroBehaviorSystem(),
                new WorldModel(tier.worldModelResolution),
                language,
                new ResourceExchangeSystem());

        // Re-attach storage with the tier-aware memory
        if (pmm != null) {
            controlled.memory().loadFromPersistent(pmm, mob.getUUID());
            controlled.memory().attachStorage(pmm, mob.getUUID());
        }

        AGENTS.put(mob.getUUID(), controlled);
        mob.setPersistenceRequired();

        LOGGER.info("Attached SimpleAGI to {} ({}) as {} [{}/{}]",
                mob.getName().getString(), mob.getUUID(),
                profile.archetype(), AGENTS.size(), maxAgents());
        return true;
    }

    public static boolean detach(Mob mob) {
        if (mob == null) return false;
        UUID id = mob.getUUID();
        ControlledMob controlled = AGENTS.remove(id);
        if (controlled == null) return false;
        clearPerMobCaches(id);
        controlled.memory().flushToPersistent();
        controlled.memory().detachStorage();
        mob.goalSelector.removeGoal(controlled.agiGoal());
        mob.getNavigation().stop();
        mob.setTarget(null);
        return true;
    }

    public static boolean isAttached(Mob mob) {
        return mob != null && AGENTS.containsKey(mob.getUUID());
    }

    public static int detachAll() {
        int count = AGENTS.size();
        for (ControlledMob controlled : AGENTS.values()) {
            controlled.memory().flushToPersistent();
            controlled.memory().detachStorage();
            Mob mob = controlled.body().mob();
            mob.goalSelector.removeGoal(controlled.agiGoal());
            controlled.body().stopMoving();
            mob.setTarget(null);
        }
        AGENTS.clear();
        EXPLORE_TARGETS.clear();
        CACHED_FOOD_POS.clear();
        CACHED_SAFE_ZONE.clear();
        CACHED_FOOD_ZONE.clear();
        CACHED_GROUP.clear();
        CACHED_WATER_POS.clear();
        PREV_HAD_THREAT.clear();
        LocalSignalField.clearAll();
        return count;
    }

    public static int count() { return AGENTS.size(); }

    // ── Server tick ───────────────────────────────────────────────────────

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (AGENTS.isEmpty()) return;

        tickCounter++;
        int interval = Config.aiTickInterval;
        if (interval <= 0) interval = 5;
        if (tickCounter < interval) return;
        tickCounter = 0;

        // Tick LocalSignalField for each active dimension (once per dimension per AI-tick)
        Set<net.minecraft.resources.ResourceKey<Level>> tickedLevels = new HashSet<>();
        for (ControlledMob c : AGENTS.values()) {
            Level lvl = c.body().mob().level();
            if (tickedLevels.add(lvl.dimension())) {
                LocalSignalField.forLevel(lvl).tick();
            }
        }

        lodCounter++;

        Iterator<Map.Entry<UUID, ControlledMob>> iterator = AGENTS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, ControlledMob> entry = iterator.next();
            UUID            uuid       = entry.getKey();
            ControlledMob   controlled = entry.getValue();
            MobAgentBody    body       = controlled.body();

            if (body.isRemoved()) {
                controlled.memory().flushToPersistent();
                controlled.memory().detachStorage();
                clearPerMobCaches(uuid);
                EXPLORE_TARGETS.remove(uuid);
                iterator.remove();
                continue;
            }

            Mob mob = controlled.body().mob();
            // H-2: mob() can return null if entity was deleted without going through isRemoved()
            if (mob == null) { clearPerMobCaches(uuid); iterator.remove(); continue; }

            // PERF: chunk boundary — skip mobs in unloaded chunks (shouldn't happen, but safeguard)
            if (!mob.level().isLoaded(mob.blockPosition())) continue;

            // PERF: LOD — reduce tick rate for mobs far from all players
            double nearestPlayerSq = nearestPlayerDistSq(mob);
            if (nearestPlayerSq > LOD_FAR_SQ) {
                // Quarter rate: only tick on lodCounter % 4 == 0
                if (lodCounter % 4 != 0) continue;
            } else if (nearestPlayerSq > LOD_NEAR_SQ) {
                // Half rate: only tick on lodCounter % 2 == 0
                if (lodCounter % 2 != 0) continue;
            }
            // else: within 32 blocks — full tick rate

            // gameTime is unique per mob's level and monotonically increasing —
            // safe for staggering regardless of aiTickInterval.
            long gameTime = mob.level().getGameTime();

            controlled.mind().tick();
            controlled.social().decay();
            // PERF: wrap in try-catch — a single bad mob must NOT crash the whole server tick
            try {
                tickAgent(controlled, gameTime);
            } catch (Exception e) {
                LOGGER.warn("[SimpleAGI] tickAgent failed for {} ({}): {}",
                        mob.getType(), mob.getUUID(), e.getMessage());
            }
        }
    }

    /** Returns squared distance to the nearest player in the same level, or MAX_VALUE if none. */
    private static double nearestPlayerDistSq(Mob mob) {
        double best = Double.MAX_VALUE;
        for (Player p : mob.level().getEntitiesOfClass(Player.class,
                mob.getBoundingBox().inflate(64.0 * 1.1), Player::isAlive)) {  // radius (not squared)
            double d = mob.distanceToSqr(p);
            if (d < best) best = d;
        }
        return best;
    }

    // ── Death event ───────────────────────────────────────────────────────

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        UUID mobId = mob.getUUID();
        ControlledMob controlled = AGENTS.remove(mobId);
        if (controlled == null) return;

        clearPerMobCaches(mobId);
        EXPLORE_TARGETS.remove(mobId);

        controlled.memory().logEvent(
                MemorySystem.MemoryEvent.Type.DEATH.name(),
                mob.position(), 1.0f,
                "Killed by " + event.getSource().getMsgId(), null);
        controlled.memory().flushToPersistent();

        PersistentMemoryManager pmm = PersistentMemoryManager.getInstance();
        if (pmm != null) {
            String key = mob.getType().toString();
            PersistentMemoryManager.SpeciesKnowledge sk = pmm.loadSpeciesMemory(key);
            sk.inheritFrom(controlled.memory(), mob.level().getGameTime());
            pmm.saveSpeciesMemory(key, sk);
        }
        // ── Language inheritance ───────────────────────────────────────────
        if (controlled.language() != null) {
            float lifeWeight = Math.min(1f, controlled.mind().livedTicks() / 2400f);
            SpeciesKnowledgeStore.Lineage lineage = SpeciesKnowledgeStore.lineageFor(mob.getType());
            lineage.inheritLanguage(controlled.language().getInheritableEntries(), lifeWeight);
            if (pmm != null) {
                pmm.saveSpeciesLexicon(mob.getType().toString(), lineage.getSpeciesLexicon());
            }
        }

        controlled.memory().detachStorage();
        SpeciesKnowledgeStore.inheritFromDeath(mob, controlled.profile(), controlled.mind(), event.getSource());

        // ── Trauma propagation ─────────────────────────────────────────────
        LivingEntity killer = event.getSource().getEntity() instanceof LivingEntity le ? le : null;
        AABB traumaZone = mob.getBoundingBox().inflate(24.0);
        int witnessCount = 0;
        for (ControlledMob witness : AGENTS.values()) {
            Mob wMob = witness.body().mob();
            if (!wMob.isAlive() || !wMob.getBoundingBox().intersects(traumaZone)) continue;

            float distance    = wMob.distanceTo(mob);
            float attenuation = Math.max(0.1f, 1.0f - distance / 24.0f);
            float allyBonus   = wMob.getType() == mob.getType() ? 0.25f : 0f;

            float bondGrief      = witness.attachment().griefFor(mob.getUUID());
            float griefIntensity = (0.30f + allyBonus + bondGrief * 0.5f) * attenuation;

            witness.feelings().feel("fear",  (0.40f + allyBonus) * attenuation);
            witness.feelings().feel("grief", griefIntensity);
            witness.revenge().trigger(killer, (0.60f + allyBonus) * attenuation);

            Homeostasis h = witness.body().getHomeostasis();
            if (h != null) h.getHormones().trigger("adrenaline", 0.35f * attenuation);

            float emotionalWeight = witness.feelings().getFear()
                    + (h != null ? h.getHormones().getAdrenaline() * 0.5f : 0f);
            witness.memory().logEventEmotional(
                    MemorySystem.MemoryEvent.Type.DANGER.name(),
                    mob.position(), 0.75f * attenuation,
                    "Witnessed death of " + mob.getName().getString(),
                    killer != null ? killer.getUUID() : null,
                    emotionalWeight);

            witness.worldModel().observe("DEATH", mob.position(), attenuation);
            witnessCount++;
        }

        LOGGER.info("Trauma: {} ({}) died, {} witnesses",
                mob.getType(), mobId, witnessCount);
        LOGGER.info("SimpleAGI: inherited memories from {} lineage={}",
                mob.getType(), SpeciesKnowledgeStore.lineageFor(mob.getType()).generations());
    }

    // ── Per-mob tick ──────────────────────────────────────────────────────
    // gameTime = mob.level().getGameTime() — monotonically increasing, used for staggering.

    private static void tickAgent(ControlledMob controlled, long gameTime) {
        MobAgentBody        body       = controlled.body();
        MobBehaviorProfile  profile    = controlled.profile();
        SpeciesMind         mind       = controlled.mind();
        MemorySystem        memory     = controlled.memory();
        FeelingsSystem      feelings   = controlled.feelings();
        RevengeMotive       revenge    = controlled.revenge();
        AttachmentSystem    attachment = controlled.attachment();
        MicroBehaviorSystem microBeh   = controlled.microBehavior();
        WorldModel          worldModel = controlled.worldModel();
        LanguageSystem      language   = controlled.language();   // null for PRIMITIVE
        ResourceExchangeSystem resEx   = controlled.resourceExchange();
        Mob mob  = body.mob();
        // H-2: guard — entity may have been deleted between the isRemoved() check and here
        if (mob == null || mob.isRemoved()) return;
        UUID uid = mob.getUUID();

        // Stagger phase: different for each mob, spreads load across many game-ticks
        long phase = gameTime + mob.getId();

        // ── 1. Body systems tick ─────────────────────────────────────────
        Homeostasis homeostasis = body.getHomeostasis();
        homeostasis.quickTick(mob);
        BodyState bodyState = homeostasis.getCurrentState();
        feelings.tick(bodyState);
        revenge.tick();
        feelings.decayPlaceFeelings();
        // BUG-FIX: advance MemorySystem internal clock so timestamps, recency,
        // cullOldEvents() and AUTO_FLUSH_COOLDOWN all work correctly.
        memory.incrementTick();

        // FIX A1: compute real hungerRatio early (used in MindContext, food vocalization, OFFER_ITEM gate)
        float hungerRatio = (bodyState != null) ? 1f - bodyState.getHunger() : 0f;

        // FIX A4: restore hydration while mob is submerged in water
        if (mob.isInWater() && bodyState != null) {
            bodyState.restoreHydration(0.002f);
        }

        // ── 1b. Language + resource exchange tick ────────────────────────
        if (language != null) language.tick();
        resEx.tick();

        HormoneSystem hormones = homeostasis.getHormones();

        // ── 2. Social exchange — throttled + staggered, O(local) ────────
        if (phase % SOCIAL_INTERVAL == 0) {
            doSocialExchange(controlled, mob, hormones);
            // Language exchange every 8 ticks alongside social exchange
            if (phase % (SOCIAL_INTERVAL * 8) == 0) {
                doLanguageExchange(controlled, mob);
            }
        }

        // ── 3. Find nearest threat (O(local), always fresh for responsiveness) ──
        boolean prevHadThreat = Boolean.TRUE.equals(PREV_HAD_THREAT.get(uid)); // FIX B5
        LivingEntity threat = findNearestThreat(controlled);

        if (threat != null) {
            mind.sawThreat(threat instanceof Player);
            controlled.social().rememberHarm(threat, 0.02f);
            feelings.feel("fear", 0.015f);
            hormones.trigger("adrenaline", 0.08f);

            memory.rememberEntity(threat.getUUID(), threat.getType().toString(), 0.8f, threat.position());

            // Log danger event at most every 20 game-ticks per mob — prevents flooding the event list
            if (phase % 20 == 0) {
                boolean inCaveDanger = !mob.level().canSeeSky(mob.blockPosition());
                String  dangerDesc   = (inCaveDanger ? "cave:" : "") + "Threat: " + threat.getName().getString();
                float   baseImportance  = 0.55f + (1f - mob.getHealth() / mob.getMaxHealth()) * 0.3f;
                float   emotionalWeight = feelings.getFear() + hormones.getAdrenaline() * 0.5f;
                memory.logEventEmotional(MemorySystem.MemoryEvent.Type.DANGER.name(),
                        mob.position(), baseImportance, dangerDesc, threat.getUUID(), emotionalWeight);
            }

            // Vocalize DANGER when afraid enough (emergent language)
            if (language != null && feelings.getFear() > 0.5f) {
                Utterance dangerWord = language.vocalize(LexiconEntry.SLOT_DANGER, mob.getRandom(), true);
                if (dangerWord != null) {
                    broadcastUtterance(controlled, mob, dangerWord, LexiconEntry.SLOT_DANGER);
                }
            }

            LocalSignalField threatSf = LocalSignalField.forLevel(mob.level());
            threatSf.broadcast(LocalSignalField.SignalType.DANGER, threat.position(), 0.70f,
                    uid, threat.getUUID());
            if (mob.getHealth() / mob.getMaxHealth() < 0.4f) {
                threatSf.broadcast(LocalSignalField.SignalType.HELP, mob.position(), 0.80f,
                        uid, threat.getUUID());
            }

            float dangerIntensity = 0.55f + (1f - mob.getHealth() / mob.getMaxHealth()) * 0.3f;
            worldModel.observe("DANGER", threat.position(), dangerIntensity);
            // NOTE: saveWorldZone intentionally removed from this hot path (disk I/O per-tick is too costly)

        } else {
            mind.survivedCalmTick();
            feelings.feel("calm", 0.008f);
            worldModel.observe("SAFE", mob.position(), 0.05f);
            // FIX B5: dopamine spike when danger has passed (threat gone after being present)
            if (prevHadThreat) {
                homeostasis.getHormones().trigger("dopamine", 0.15f);
            }
            // FIX B2: broadcast SAFE signal so nearby mobs can calm down too
            if (feelings.getComfort() > 0.6f) {
                LocalSignalField threatSf2 = LocalSignalField.forLevel(mob.level());
                threatSf2.broadcast(LocalSignalField.SignalType.SAFE, mob.position(), 0.40f, uid, null);
            }
        }
        PREV_HAD_THREAT.put(uid, threat != null); // FIX B5: persist for next tick

        // ── 3b. WorldModel visit + decay (staggered) ────────────────────
        worldModel.markVisited(mob.position());
        if (phase % WM_TICK_INTERVAL == 0) {
            worldModel.tick();
        }

        // ── 4. Build temporal state ──────────────────────────────────────
        long dayTime = mob.level().getDayTime() % 24000L;
        // BUG-FIX #7: isSunrise must be a sub-window of isNight and have an upper bound.
        // Sunrise = last ~1500 ticks of night (23000–24000/0) and very first ticks of day.
        // Night = full dark period 13800–23000. Separating them prevents double-bonuses.
        boolean isSunrise = dayTime >= 23000 || dayTime < 500;
        boolean isNight   = (dayTime >= 13800 && dayTime < 23000);   // strict: excludes sunrise window
        boolean isSunset  = dayTime >= 12000 && dayTime < 13800;
        if (isNight || isSunrise) hormones.onNighttime();

        // ── 5. Group capability model — throttled + staggered ────────────
        if (phase % GROUP_INTERVAL == 0) {
            CACHED_GROUP.put(uid, GroupCapabilityModel.assess(mob, 20f, mob.level()));
        }
        GroupCapabilityModel group = CACHED_GROUP.getOrDefault(uid, GroupCapabilityModel.ALONE);

        // ── 6. Resolve revenge target entity ────────────────────────────
        LivingEntity revengeEntity = revenge.getKillerEntity();
        if (revengeEntity == null && revenge.getKillerUUID() != null) {
            revengeEntity = findEntityByUUID(mob, revenge.getKillerUUID(), 48f);
        }

        // ── 7. Read LocalSignalField ─────────────────────────────────────
        LocalSignalField sf = LocalSignalField.forLevel(mob.level());
        float sigDanger  = sf.senseIntensity(LocalSignalField.SignalType.DANGER,   mob.position(), 20f);
        float sigFood    = sf.senseIntensity(LocalSignalField.SignalType.FOOD,     mob.position(), 20f);
        float sigAttack  = sf.senseIntensity(LocalSignalField.SignalType.ATTACK,   mob.position(), 20f);
        float sigHelp    = sf.senseIntensity(LocalSignalField.SignalType.HELP,     mob.position(), 20f);
        // FIX B2: read SAFE and RETREAT signals (were declared but never consumed)
        float sigSafe    = sf.senseIntensity(LocalSignalField.SignalType.SAFE,     mob.position(), 20f);
        float sigRetreat = sf.senseIntensity(LocalSignalField.SignalType.RETREAT,  mob.position(), 20f);
        float homePull  = attachment.homePull(mob.position(), isNight, threat != null);

        // ── 7a. Water scan — throttled + staggered (FIX C7) ─────────────
        if (phase % FOOD_INTERVAL == 1) {   // offset by 1 so it doesn't collide with food scan
            Vec3 wp = findNearbyWater(mob, 16);
            if (wp != null) CACHED_WATER_POS.put(uid, wp);
            else CACHED_WATER_POS.remove(uid);
        }

        // ── 7b. Temporal thinking ────────────────────────────────────────
        long ticksToNight = (!isNight && !isSunrise && !isSunset) ? 13800 - dayTime : 0L;
        // BUG-FIX #8: ticksToDay must be non-zero even when dayTime < 500 (still early morning).
        long ticksToDay   = isNight  ? (23000 - dayTime)       // night → wait for sunrise window
                          : isSunrise ? (dayTime >= 23000 ? 24500 - dayTime : 500 - dayTime) // sunrise → a few ticks to full day
                          : 0L;                                 // already daytime

        // ── 7c. Environment ──────────────────────────────────────────────
        BlockPos eyePos    = mob.blockPosition().above();
        boolean  isInCave  = !mob.level().canSeeSky(eyePos);
        int  skyLight   = mob.level().getBrightness(LightLayer.SKY,   eyePos);
        int  blockLight = mob.level().getBrightness(LightLayer.BLOCK, eyePos);
        float lightLevel   = Math.max(skyLight, blockLight) / 15f;

        // ── 7d. Entity continuity check ──────────────────────────────────
        boolean knownThreatNearby = threat != null && memory.isKnownThreat(threat.getUUID());
        float   semanticFood      = memory.computeFoodScore(mob.position());

        // ── 7e. WorldModel zone beliefs — throttled + staggered ──────────
        if (phase % ZONE_INTERVAL == 0) {
            CACHED_SAFE_ZONE.put(uid, worldModel.findSafeZone(mob.position(), 80f));
            CACHED_FOOD_ZONE.put(uid, worldModel.findFoodZone(mob.position(), 64f));
        }
        WorldModel.ZoneBelief zone    = worldModel.query(mob.position()); // cheap O(1) lookup
        Vec3 memorySafeZone = CACHED_SAFE_ZONE.get(uid);
        Vec3 memoryFoodZone = CACHED_FOOD_ZONE.get(uid);

        // ── 7f. Food item scan — throttled + staggered ───────────────────
        if (phase % FOOD_INTERVAL == 0) {
            Vec3 foundFood = scanNearestFood(mob);
            if (foundFood != null) {
                CACHED_FOOD_POS.put(uid, foundFood);
                worldModel.observe("FOOD_FOUND", foundFood, 1f);
                memory.logEvent(MemorySystem.MemoryEvent.Type.FOOD_FOUND.name(),
                        foundFood, 0.4f, "Food nearby", null);
                sf.broadcast(LocalSignalField.SignalType.FOOD, foundFood, 0.50f, uid, null);

                // Vocalize FOOD when hungry enough (emergent language)
                // FIX B6: was using health ratio as hunger proxy — use real hungerRatio computed in step 1
                if (language != null && hungerRatio > 0.4f) {
                    Utterance foodWord = language.vocalize(LexiconEntry.SLOT_FOOD, mob.getRandom(), true);
                    if (foodWord != null) {
                        broadcastUtterance(controlled, mob, foodWord, LexiconEntry.SLOT_FOOD);
                    }
                }
            } else {
                CACHED_FOOD_POS.remove(uid);
            }
        }
        Vec3 nearestFoodPos = CACHED_FOOD_POS.get(uid);

        // ── 8. Build MindContext ─────────────────────────────────────────
        MindContext.Builder ctxBuilder = MindContext.builder()
                .nearestThreat(threat)
                .threatDistanceSq(threat != null ? mob.distanceToSqr(threat) : Double.MAX_VALUE)
                .nearestFood(nearestFoodPos)
                .healthRatio(mob.getHealth() / mob.getMaxHealth())
                .hungerRatio(hungerRatio)  // FIX A1: was hardcoded 0f
                .fear(feelings.getFear())
                .confidence(feelings.getConfidence())
                .grief(feelings.getGrief())
                .loneliness(feelings.getLoneliness())
                .comfort(feelings.getComfort())
                .peacefulness(feelings.getPeacefulness())
                .adrenaline(hormones.getAdrenaline())
                .cortisol(hormones.getCortisol())
                .dopamine(hormones.getDopamine())
                .serotonin(hormones.getSerotonin())
                .oxytocin(hormones.getOxytocin())
                .hormoneAggression(hormones.getAggression())
                .aggressionTrait(mind.aggression())
                .curiosityTrait(mind.curiosity())
                .riskTolerance(1f - mind.caution())
                .sociability(profile.packSocial() ? 0.7f : 0.2f)
                .group(group)
                .revengeMotive(revenge.getIntensity())
                .revengeTargetEntity(revengeEntity)
                .locationDangerScore(memory.computeDangerScore(mob.position()))
                .isNight(isNight)
                .isSunset(isSunset)
                .isSunrise(isSunrise)
                .dayTime(dayTime)
                .ticksToNight(ticksToNight)
                .ticksToDay(ticksToDay)
                .isInCave(isInCave)
                .lightLevel(lightLevel)
                .knownThreatNearby(knownThreatNearby)
                .semanticFoodScore(semanticFood)
                .signalDanger(sigDanger)
                .signalFood(sigFood)
                .signalAttack(sigAttack)
                .signalHelp(sigHelp)
                .signalSafe(sigSafe)          // FIX B2
                .signalRetreat(sigRetreat)    // FIX B2
                .boredom(mind.getBoredom())   // FIX B3: was never wired from SpeciesMind
                .homesickness(homePull)
                .homePosition(attachment.getHome())
                .zoneDanger(zone.danger)
                .zoneFood(zone.food)
                .zoneFamiliarity(zone.familiarity)
                .memorySafeZone(memorySafeZone)
                .memoryFoodZone(memoryFoodZone)
                .cognitiveTier(profile.tier());

        // Language meaning snapshot (from active-meaning vector accumulated this tick)
        if (language != null) {
            float[] lang = language.getActiveMeaning();
            ctxBuilder
                    .langDanger (lang[LexiconEntry.SLOT_DANGER])
                    .langFood   (lang[LexiconEntry.SLOT_FOOD])
                    .langSafe   (lang[LexiconEntry.SLOT_SAFE])
                    .langAttack (lang[LexiconEntry.SLOT_ATTACK])
                    .langRetreat(lang[LexiconEntry.SLOT_RETREAT])
                    .langContact(lang[LexiconEntry.SLOT_CONTACT]);
        }

        MindContext ctx = ctxBuilder.build();

        // ── 9. Decision via CognitiveLayer ───────────────────────────────
        ActionField field = new ActionField();
        DecisionEngine.INSTANCE.process(ctx, field);

        // ── 10. Profile-specific overrides / biases ───────────────────────
        applyProfileBias(field, controlled, ctx, threat);

        // ── 11. Role emergence bias ──────────────────────────────────────
        RoleSystem.Role role = RoleSystem.assess(ctx, mind);
        RoleSystem.applyRoleBias(field, role, ctx);

        if (role == RoleSystem.Role.LEADER && threat != null) {
            sf.broadcast(LocalSignalField.SignalType.ATTACK, threat.position(), 0.90f,
                    uid, threat.getUUID());
        }

        field.softmaxNormalize();
        ActionIntent chosen = field.sample();

        // FIX B1-B: ACCEPT_ITEM override — if a suitable food offer is within reach and
        // mob is hungry, override chosen action to pick up the offered item.
        // C-5: hungerRatio < 0.7 = at least 30% hungry (was > 0.3 which meant "almost full")
        if (hungerRatio < 0.7f) {
            ResourceExchangeSystem.OfferRecord offer = resEx.findAcceptableOffer(mob, 8f);
            // H-4: verify the physical ItemEntity still exists — it may have been picked up
            // by another mob or destroyed (explosion, despawn) since the record was created.
            // ServerLevel.getEntity(UUID) is the correct UUID-based lookup in 1.20.1.
            boolean itemExists = offer != null && offer.position != null
                    && (!(mob.level() instanceof net.minecraft.server.level.ServerLevel sl)
                        || sl.getEntity(offer.itemEntityId) != null);
            if (itemExists) {
                chosen = ActionIntent.acceptItem(offer.position);
            }
        }

        // ── 12. Execute chosen intent ────────────────────────────────────
        executeForMob(body, chosen, controlled, threat);

        // FIX B3: record decision type so SpeciesMind can compute boredom from action diversity
        mind.recordDecision(chosen.getType().name());

        // FIX B2: broadcast RETREAT when fleeing with low health (panic spread)
        if (chosen.getType() == ActionIntent.Type.FLEE && mob.getHealth() / mob.getMaxHealth() < 0.4f) {
            sf.broadcast(LocalSignalField.SignalType.RETREAT, mob.position(), 0.60f, uid, null);
        }

        // ── 13. Micro-behaviors during IDLE / low-action states ──────────
        if (chosen.getType() == ActionIntent.Type.IDLE
                || chosen.getType() == ActionIntent.Type.EXPLORE) {
            microBeh.tick(mob, ctx.fear, ctx.curiosityTrait, ctx.boredom);
        }

        // ── 14. Periodic memory maintenance ─────────────────────────────
        memory.decayEntityRecords();
        // BUG-FIX #19: decay event importance so old memories fade (staggered per mob)
        if (phase % WM_TICK_INTERVAL == 0) {
            memory.decayImportance();
        }
    }

    // ── Profile bias (hardcoded species instincts on top of DecisionEngine) ──

    private static void applyProfileBias(ActionField field, ControlledMob controlled,
                                         MindContext ctx, LivingEntity threat) {
        MobBehaviorProfile profile = controlled.profile();
        SpeciesMind mind = controlled.mind();
        Mob mob = controlled.body().mob();

        // FIX B1-A: OFFER_ITEM — trade-capable mobs with food nearby can share with trusted allies
        // ctx.hungerRatio < 0.4 means mob is not itself hungry (it can afford to give)
        if (profile.tier().canInitiateTrade && ctx.hungerRatio < 0.4f && ctx.oxytocin > 0.3f) {
            // Find nearest allied agent to offer to
            AABB tradeZone = mob.getBoundingBox().inflate(8.0);
            for (Mob candidate : mob.level().getEntitiesOfClass(Mob.class, tradeZone)) {
                if (candidate == mob || !candidate.isAlive()) continue;
                ControlledMob otherAgent = AGENTS.get(candidate.getUUID());
                if (otherAgent == null) continue;
                // Only offer to allied same-species members
                if (!candidate.getType().equals(mob.getType())) continue;
                // Look for a food item nearby that can be offered
                Vec3 nearFood = ctx.nearestFood;
                if (nearFood != null) {
                    List<ItemEntity> foodItems = mob.level().getEntitiesOfClass(ItemEntity.class,
                            mob.getBoundingBox().inflate(4.0),
                            e -> !e.isRemoved() && e.getItem().isEdible());
                    if (!foodItems.isEmpty()) {
                        field.add(ActionIntent.offerItem(foodItems.get(0).getItem().copy(), candidate), 0.30);
                        break; // only one offer at a time
                    }
                }
            }
        }

        if ((profile.prefersWater() || mind.waterAffinity() > 0.55f) && !mob.isInWater()) {
            // FIX C7: use cached water position instead of live scan
            Vec3 water = CACHED_WATER_POS.get(mob.getUUID());
            if (water == null) water = findNearbyWater(mob, 12); // fallback on first tick
            if (water != null) field.add(ActionIntent.moveTo(water), 0.8);
        }

        if (profile.packSocial()) {
            LivingEntity allyTarget = findPackTarget(mob);
            if (allyTarget != null) {
                field.add(ActionIntent.attackEntity(allyTarget), 1.2);
            }
        }

        if (profile.harassesPlayers()) {
            Player player = findNearestPlayer(mob, profile.attackRange() + mind.playerHostility() * 6.0);
            if (player != null) {
                Vec3 offset = player.position().subtract(mob.position()).normalize().scale(1.5);
                field.add(ActionIntent.moveTo(player.position().subtract(offset)), 1.0);
                field.add(ActionIntent.attackEntity(player), 1.2);
            }
        }
    }

    // ── Execute ActionIntent via MobAgentBody ─────────────────────────────

    private static void executeForMob(MobAgentBody body, ActionIntent intent,
                                      ControlledMob controlled, LivingEntity nearestThreat) {
        Mob mob = body.mob();
        switch (intent.getType()) {
            case FLEE -> {
                LivingEntity target = intent.getTarget(LivingEntity.class);
                Vec3 fleeFrom = target != null ? target.position()
                        : nearestThreat != null ? nearestThreat.position()
                        : null;
                if (fleeFrom != null) body.moveAwayFrom(fleeFrom, 1.3);
            }
            case ATTACK_ENTITY -> {
                LivingEntity target = intent.getTarget(LivingEntity.class);
                if (target == null) target = nearestThreat;
                if (target != null) body.attack(target);
            }
            case MOVE_TO_TARGET -> {
                Vec3 pos = intent.getTarget(Vec3.class);
                if (pos != null) body.moveTo(pos, controlled.profile().exploreSpeed());
            }
            case EAT -> {
                // FIX A2-B: consume nearest edible item entity and restore hunger
                List<ItemEntity> edibles = mob.level().getEntitiesOfClass(ItemEntity.class,
                        mob.getBoundingBox().inflate(2.0),
                        e -> !e.isRemoved() && e.getItem().isEdible());
                if (!edibles.isEmpty()) {
                    ItemEntity food = edibles.get(0);
                    // H-6: another mob in the same tick may have already discarded this item
                    if (!food.isRemoved()) {
                        food.discard();
                        Homeostasis h = body.getHomeostasis();
                        if (h != null) {
                            BodyState bs = h.getCurrentState();
                            if (bs != null) {
                                bs.restoreHunger(0.35f);
                                bs.restoreHydration(0.05f);
                            }
                            // H-6: null-check hormones separately — bs and hormones are independent
                            HormoneSystem hs = h.getHormones();
                            if (hs != null) hs.trigger("dopamine", 0.25f);
                        }
                    }
                }
            }
            case IDLE -> body.stopMoving();
            case EXPLORE -> {
                UUID mobId = mob.getUUID();
                Vec3 exploreTarget = EXPLORE_TARGETS.get(mobId);
                if (exploreTarget == null
                        || mob.position().distanceToSqr(exploreTarget) < 9.0
                        || mob.getNavigation().isDone()) {
                    exploreTarget = nextExploreTarget(mob, controlled.profile());
                    EXPLORE_TARGETS.put(mobId, exploreTarget);
                }
                body.moveTo(exploreTarget, controlled.profile().exploreSpeed());
            }
            case OFFER_ITEM -> {
                ActionIntent.OfferItemTarget offerTarget = intent.getTarget(ActionIntent.OfferItemTarget.class);
                if (offerTarget != null && offerTarget.target() != null && offerTarget.target().isAlive()) {
                    controlled.resourceExchange().offer(mob, offerTarget.stack(), offerTarget.target().getUUID());
                }
            }
            case ACCEPT_ITEM -> {
                Vec3 itemPos = intent.getTarget(Vec3.class);
                if (itemPos != null) body.moveTo(itemPos, controlled.profile().exploreSpeed() * 1.2);
            }
            default -> {}
        }
    }

    // ── Language exchange — throttled, O(local) ───────────────────────────

    /**
     * Share lexicon entries between this mob and all nearby AGI-controlled mobs.
     * Called every (SOCIAL_INTERVAL × 8) game-ticks per mob.
     */
    private static void doLanguageExchange(ControlledMob controlled, Mob mob) {
        LanguageSystem myLang = controlled.language();
        if (myLang == null) return;

        AABB langZone = mob.getBoundingBox().inflate(16.0);
        for (Mob otherMob : mob.level().getEntitiesOfClass(Mob.class, langZone)) {
            if (otherMob == mob || !otherMob.isAlive()) continue;
            ControlledMob other = AGENTS.get(otherMob.getUUID());
            if (other == null || other.language() == null) continue;

            // FIX C4: use attachment-aware trust (includes bond strength)
            float trust = SocialExchangeSystem.calculateTrust(mob, otherMob, controlled.attachment());
            SocialExchangeSystem.exchangeLanguage(myLang, other.language(), trust);
        }
    }

    /**
     * Propagate an utterance to all AGI mobs within 16 blocks.
     * INTELLIGENT+ senders supply the semantic hint (slot index) for accelerated learning.
     */
    private static void broadcastUtterance(ControlledMob controlled, Mob mob,
                                           Utterance word, int slot) {
        if (word == null) return;
        boolean canTeach = controlled.profile().tier().canTeach();
        int hint = canTeach ? slot : -1;

        AABB zone = mob.getBoundingBox().inflate(16.0);
        for (Mob listener : mob.level().getEntitiesOfClass(Mob.class, zone)) {
            if (listener == mob || !listener.isAlive()) continue;
            ControlledMob other = AGENTS.get(listener.getUUID());
            if (other == null || other.language() == null) continue;

            float dist = mob.distanceTo(listener);
            float conf = Math.max(0f, 1f - dist / 16f); // confidence attenuates with distance
            other.language().hear(word, hint, conf);

            // If the listener also detects a threat in the same tick, reinforce the association
            if (slot == LexiconEntry.SLOT_DANGER) {
                LivingEntity listenerThreat = findNearestThreat(other);
                if (listenerThreat != null) {
                    other.language().reinforce(LexiconEntry.SLOT_DANGER, 0.15f);
                }
            }
        }
        LOGGER.debug("[vocalize] {} uttered {} for slot={}", mob.getType(), word, slot);
    }

    // ── Social exchange — O(local) via level entity scan ──────────────────

    private static void doSocialExchange(ControlledMob controlled, Mob mob, HormoneSystem hormones) {
        AABB socialZone = mob.getBoundingBox().inflate(12.0);
        // Use level entity scan (O(local)) instead of iterating all AGENTS (O(N))
        List<Mob> nearby = mob.level().getEntitiesOfClass(Mob.class, socialZone);

        // FIX C2-B: track who we see this tick so absent bonds decay
        Set<UUID> seenIds = new HashSet<>();
        boolean foundAlly = false;

        for (Mob otherMob : nearby) {
            if (otherMob == mob || !otherMob.isAlive()) continue;
            ControlledMob other = AGENTS.get(otherMob.getUUID());
            if (other == null || other.body().isRemoved()) continue;

            seenIds.add(otherMob.getUUID());
            foundAlly = true;

            // FIX C8: capture returned exchange to record shared memories
            SocialExchangeSystem.SocialExchange exc = SocialExchangeSystem.exchange(mob, otherMob,
                    controlled.feelings(), other.feelings());

            // Record each shared memory packet in BOTH mobs' MemorySystems
            for (SocialExchangeSystem.MemoryPacket pkt : exc.sharedMemories) {
                controlled.memory().logEvent(pkt.type, pkt.location, pkt.intensity * 0.7f,
                        "Shared: " + pkt.type, otherMob.getUUID());
                other.memory().logEvent(pkt.type, pkt.location, pkt.intensity * 0.7f,
                        "Shared: " + pkt.type, mob.getUUID());
            }

            hormones.trigger("oxytocin", 0.01f);
            controlled.feelings().feel("attachment", 0.01f);

            float dist      = mob.distanceTo(otherMob);
            float closeness = Math.max(0f, 1f - dist / 12f);
            controlled.attachment().reinforceBond(otherMob.getUUID(), closeness);

            if (other.feelings().getFear() > 0.6f) {
                controlled.memory().logEvent(
                        MemorySystem.MemoryEvent.Type.DANGER.name(),
                        otherMob.position(), other.feelings().getFear() * 0.5f,
                        "Social signal: ally is afraid", otherMob.getUUID());
            }
        }

        // FIX C2-B: decay bonds for allies no longer in range
        controlled.attachment().decayAbsentBonds(seenIds);

        // FIX A3-B: if no allies found nearby, loneliness rises
        if (!foundAlly) {
            controlled.feelings().addLoneliness(0.008f);
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    private static LivingEntity findNearestThreat(ControlledMob controlled) {
        Mob mob = controlled.body().mob();
        AABB area = mob.getBoundingBox().inflate(16.0);
        LivingEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (LivingEntity entity : mob.level().getEntitiesOfClass(LivingEntity.class, area)) {
            if (entity == mob || !entity.isAlive()) continue;
            if (!isThreat(entity, mob, controlled)) continue;
            double dist = mob.distanceToSqr(entity);
            if (dist < nearestDist) { nearestDist = dist; nearest = entity; }
        }
        return nearest;
    }

    private static boolean isThreat(LivingEntity entity, Mob mob, ControlledMob controlled) {
        float disposition = controlled.social().dispositionToward(mob, entity, controlled.profile());
        if (disposition > 0.35f) return false;
        if (entity instanceof Player player && !player.isCreative() && mob.getTarget() == player) return true;
        if (entity instanceof Enemy) return true;
        return entity instanceof Mob other && other.getTarget() == mob;
    }

    /** Scan for nearest edible item entity within 12 blocks. */
    private static Vec3 scanNearestFood(Mob mob) {
        AABB area = mob.getBoundingBox().inflate(12.0);
        for (ItemEntity item : mob.level().getEntitiesOfClass(ItemEntity.class, area)) {
            if (item.isAlive() && item.getItem().isEdible()) return item.position();
        }
        return null;
    }

    private static Player findNearestPlayer(Mob mob, double radius) {
        Player nearest = null;
        double nearestDist = radius * radius;
        for (Player p : mob.level().getEntitiesOfClass(Player.class, mob.getBoundingBox().inflate(radius))) {
            if (!p.isAlive() || p.isCreative()) continue;
            double dist = mob.distanceToSqr(p);
            if (dist < nearestDist) { nearestDist = dist; nearest = p; }
        }
        return nearest;
    }

    private static LivingEntity findPackTarget(Mob mob) {
        for (Mob other : mob.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(12.0))) {
            if (other == mob || other.getType() != mob.getType() || !isAttached(other)) continue;
            LivingEntity target = other.getTarget();
            if (target != null && target.isAlive()) return target;
        }
        return null;
    }

    private static Vec3 findNearbyWater(Mob mob, int radius) {
        Level level = mob.level();
        BlockPos origin = mob.blockPosition();
        for (int y = -2; y <= 2; y++)
            for (int x = -radius; x <= radius; x++)
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    if (level.getFluidState(pos).is(FluidTags.WATER)) return Vec3.atCenterOf(pos);
                }
        return null;
    }

    private static Vec3 nextExploreTarget(Mob mob, MobBehaviorProfile profile) {
        double angle = mob.getRandom().nextDouble() * Math.PI * 2.0;
        double dist  = profile.prefersWater() ? 6.0 : 8.0 + mob.getRandom().nextDouble() * 10.0;
        return mob.position().add(Math.cos(angle) * dist, 0.0, Math.sin(angle) * dist);
    }

    private static LivingEntity findEntityByUUID(Mob self, UUID uuid, float radius) {
        for (LivingEntity e : self.level().getEntitiesOfClass(LivingEntity.class,
                self.getBoundingBox().inflate(radius))) {
            if (e.getUUID().equals(uuid) && e.isAlive()) return e;
        }
        return null;
    }

    /** Remove all per-mob cache entries for a given UUID. */
    private static void clearPerMobCaches(UUID id) {
        CACHED_FOOD_POS.remove(id);
        CACHED_SAFE_ZONE.remove(id);
        CACHED_FOOD_ZONE.remove(id);
        CACHED_GROUP.remove(id);
        CACHED_WATER_POS.remove(id);
        PREV_HAD_THREAT.remove(id);
    }

    // ── ControlledMob record ──────────────────────────────────────────────

    private record ControlledMob(
            MobAgentBody           body,
            MobBehaviorProfile     profile,
            SocialMemory           social,
            SpeciesMind            mind,
            AgiGoal                agiGoal,
            MemorySystem           memory,
            FeelingsSystem         feelings,
            RevengeMotive          revenge,
            AttachmentSystem       attachment,
            MicroBehaviorSystem    microBehavior,
            WorldModel             worldModel,
            LanguageSystem         language,          // null for PRIMITIVE tier
            ResourceExchangeSystem resourceExchange
    ) {}
}
