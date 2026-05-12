package com.rayman.ai;

import com.rayman.action.ActionExecutor;
import com.rayman.action.ActionField;
import com.rayman.action.ActionIntent;
import com.rayman.build.BuildExecutor;
import com.rayman.build.BuildPlanner;
import com.rayman.core.ActionScheduler;
import com.rayman.core.AttentionSystem;
import com.rayman.core.DecisionEngine;
import com.rayman.core.FailureModel;
import com.rayman.core.GoalSystem;
import com.rayman.core.PredictionSystem;
import com.rayman.core.SkillSystem;
import com.rayman.core.StabilityGovernor;
import com.rayman.body.core.Homeostasis;
import com.rayman.core.GroupCapabilityModel;
import com.rayman.core.MindContext;
import com.rayman.memory.MemorySystem;
import com.rayman.memory.PersistentMemoryManager;
import com.rayman.perception.PerceptionSystem;
import com.rayman.personality.FeelingsSystem;
import com.rayman.personality.Personality;
import com.rayman.personality.SelfModel;
import com.rayman.structure.StructureTemplate;
import com.rayman.structure.TemplateLibrary;
import com.rayman.body.BotEntity;
import com.rayman.Config;
import com.rayman.SimpleAgi;
import com.rayman.world.WorldState;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = SimpleAgi.MODID)
public class AIController {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int DEFAULT_TICK_INTERVAL = 5;
    private static BotEntity botEntity;
    private static int tickCounter = 0;

    // --- Phase 2 Components ---
    private static final MemorySystem memory = new MemorySystem();
    private static final Personality personality = new Personality();
    private static final ActionScheduler scheduler = new ActionScheduler();
    private static final StabilityGovernor governor = new StabilityGovernor();
    private static final SkillSystem skills = new SkillSystem();

    // Body system handle (declared here to avoid the undeclared-variable compile error)
    private static Homeostasis homeostasis;

    // Tracking state for memory/events
    private static float lastHealth = -1.0f;
    private static int lastHunger = -1;
    private static ActionIntent lastLoggedIntent = null;

    // --- Phase 3 Build System ---
    private static boolean isBuilding = false;
    private static String buildTemplateName = null;
    private static BlockPos buildStartPos = null;
    private static List<ActionIntent> buildPlan = new ArrayList<>();
    private static int buildStepIndex = 0;
    private static ActionIntent activeBuildIntent = null;

    // --- Phase 10: Build Progress & Retry Tracking ---
    private static int buildRetryCount = 0;
    private static int buildStalledTicks = 0;
    private static final int MAX_BUILD_RETRIES = 3;
    private static final int BUILD_STALL_THRESHOLD = 40;

    public static void setBot(BotEntity bot) {
        // Flush memory of the previous bot session before swapping
        if (botEntity != null) {
            memory.flushToPersistent();
            memory.detachStorage();
        }
        botEntity = bot;
        if (bot != null) {
            lastHealth = bot.getHealth();
            lastHunger = bot.getFoodData().getFoodLevel();
            // Load persistent memory for this bot entity
            PersistentMemoryManager pmm = PersistentMemoryManager.getInstance();
            if (pmm != null) {
                memory.loadFromPersistent(pmm, bot.getUUID());
                memory.attachStorage(pmm, bot.getUUID());
            }
        }
    }

    public static BotEntity getBot() {
        return botEntity;
    }

    /**
     * Starts a build for the given template name at the bot's current position or nearby.
     *
     * @param templateName the name of the template from TemplateLibrary
     * @return true if a build was started
     */
    public static boolean startBuild(String templateName) {
        if (botEntity == null || botEntity.isRemoved()) {
            LOGGER.warn("Cannot start build: bot is null or removed");
            return false;
        }

        StructureTemplate template = TemplateLibrary.getTemplate(templateName);
        if (template == null) {
            LOGGER.warn("Cannot start build: unknown template '{}'", templateName);
            return false;
        }

        // Determine build start position: two blocks in front of the bot
        Vec3 lookDir = botEntity.getLookAngle().normalize();
        BlockPos startPos = botEntity.blockPosition().offset((int) lookDir.x * 2, 0, (int) lookDir.z * 2);

        // Check if building is possible
        List<ActionIntent> plan = BuildPlanner.planWithInventoryCheck(template, startPos, botEntity);
        if (plan.isEmpty()) {
            LOGGER.warn("Cannot start build '{}' — bot has insufficient materials", templateName);
            return false;
        }

        isBuilding = true;
        buildTemplateName = templateName;
        buildStartPos = startPos;
        buildPlan = plan;
        buildStepIndex = 0;

        LOGGER.info("Started building template '{}' at {}", templateName, startPos);
        return true;
    }

    public static void stopBuild() {
        isBuilding = false;
        buildTemplateName = null;
        buildStartPos = null;
        buildPlan.clear();
        buildStepIndex = 0;
        activeBuildIntent = null;
        scheduler.forceInterrupt();
        LOGGER.info("Build stopped");
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (botEntity == null || botEntity.isRemoved()) return;

        tickCounter++;
        int interval = Config.aiTickInterval;
        if (interval <= 0) interval = DEFAULT_TICK_INTERVAL;

        if (tickCounter >= interval) {
            tickCounter = 0;
            tick();
        }
    }

    private static void tick() {
        LOGGER.debug("AIController tick");

        // 1. Perception
        PerceptionSystem.PerceptionResult perception = PerceptionSystem.scan(botEntity);
        WorldState world = WorldState.from(botEntity, perception, memory);
        List<AttentionSystem.Focus> focus = AttentionSystem.selectTop(world, isBuilding, 3);

        // 2. Memory logging
        if (perception.bodyState != null) {
            logToMemory(perception);
        }

        // 3. Personality tick
        SelfModel self = personality.getSelfModel();
        self.tick(botEntity, perception);

        // Body system tick
        if (botEntity != null && botEntity.getHomeostasis() != null) {
            com.rayman.perception.PerceptionResult perceptionResult = PerceptionSystem.scan(botEntity);
            homeostasis = botEntity.getHomeostasis();
            homeostasis.tick(botEntity, perceptionResult);

            com.rayman.body.core.InstinctSystem.InstinctPriority demand = homeostasis.getCurrentDemand();
            if (demand != null) {
                LOGGER.info("Body override: {} (priority={})", demand.instinct().getId(), demand.priority());
            }
        }

        // 4. Action scheduling and decision logic
        boolean shouldInterrupt = scheduler.shouldInterrupt(botEntity, perception);
        ActionIntent chosen = null;

        if (isBuilding) {
            // --- BUILD mode: feed build plan into scheduler ---
            chosen = processBuildStep();
            if (chosen != null) {
                scheduler.start(chosen);
                activeBuildIntent = chosen;
            }
        } else if (scheduler.isFinished() || shouldInterrupt) {
            if (shouldInterrupt) {
                scheduler.forceInterrupt();
                self.updateAfterFailure("INTERRUPT", 0.1f);
            }

            // Build MindContext from all available subsystems
            LivingEntity nearestThreat = null;
            double nearestThreatDistSq = Double.MAX_VALUE;
            if (perception.visibleEntities != null) {
                for (var entity : perception.visibleEntities) {
                    if (entity == null || !entity.isAlive()) continue;
                    double d = entity.distanceToSqr(botEntity.position());
                    if (d < nearestThreatDistSq) { nearestThreatDistSq = d; nearestThreat = entity; }
                }
            }
            long dayTime  = botEntity.level().getDayTime() % 24000L;
            boolean nightCtx = dayTime >= 13800 || dayTime < 500;
            float hpRatio   = botEntity.getHealth() / botEntity.getMaxHealth();
            float hngRatio  = 1f - (botEntity.getFoodData().getFoodLevel() / 20f);
            float stressFear = self.getStress() > 0.5f ? (self.getStress() - 0.5f) * 1.2f : 0f;

            MindContext ctx = MindContext.builder()
                    .nearestThreat(nearestThreat)
                    .threatDistanceSq(nearestThreatDistSq)
                    .healthRatio(hpRatio)
                    .hungerRatio(hngRatio)
                    .confidence((float) self.getConfidence())
                    .fear(stressFear)
                    .boredom((float) self.getBoredom())
                    .group(GroupCapabilityModel.assess(botEntity, 20f, botEntity.level()))
                    .locationDangerScore(memory.computeDangerScore(botEntity.position()))
                    .isNight(nightCtx)
                    .isSunset(dayTime >= 12000 && dayTime < 13800)
                    .isSunrise(dayTime >= 22000)
                    .dayTime(dayTime)
                    .adrenaline(homeostasis != null ? homeostasis.getHormones().getAdrenaline() : 0f)
                    .cortisol(homeostasis != null ? homeostasis.getHormones().getCortisol() : 0f)
                    .dopamine(homeostasis != null ? homeostasis.getHormones().getDopamine() : 0.5f)
                    .hormoneAggression(homeostasis != null ? homeostasis.getHormones().getAggression() : 0f)
                    .build();

            // Build ActionField via CognitiveLayer
            ActionField field = new ActionField();
            DecisionEngine.INSTANCE.process(ctx, field);
            PredictionSystem.apply(world, field, isBuilding);

            // Apply personality bias
            for (ActionIntent intent : new java.util.ArrayList<>(field.getWeights().keySet())) {
                double bias = self.computeActionBias(intent.getType());
                double skillBias = skills.actionBias(intent);
                double reliabilityBias = FailureModel.weightMultiplier(intent, skills, world);
                double newWeight = field.getWeight(intent) * bias * skillBias * reliabilityBias;
                field.set(intent, newWeight);
            }

            // Apply StabilityGovernor
            field = governor.evaluate(field, botEntity);

            // Add personality noise for "human-like" suboptimal choices
            field.addNoise(0.02 + (self.getBoredom() * 0.05));

            // Ensure probabilities sum to 1
            field.softmaxNormalize();

            // Sample (not argmax!)
            chosen = field.sample();

            // Start scheduler
            scheduler.start(chosen);
            governor.registerAction(chosen);

            // Log decision
            memory.logEvent(
                    MemorySystem.MemoryEvent.Type.DECISION.name(),
                    botEntity.position(),
                    0.3f,
                    "Chose action: " + chosen.getType()
            );

            LOGGER.info("AIController tick - sampled intent: {}", chosen);
        }

        // 5. Scheduler tick
        scheduler.tick(botEntity);
        ActionIntent current = scheduler.getCurrent();

        // 6. Execute current action
        if (current != null) {
            // Route build-related intents through BuildExecutor
            switch (current.getType()) {
                case PLACE_BLOCK, BREAK_BLOCK -> {
                    BuildExecutor.execute(botEntity, current, perception);
                }
                default -> {
                    ActionExecutor.execute(botEntity, current, perception);
                }
            }
        }

        // 7. Log state
        if (perception.bodyState != null) {
            LOGGER.debug("AIController state: intent={}, focus={}, danger={}, food={}, health={}/{}, hunger={}, stress={}, bored={}",
                    current != null ? current.getType() : "null",
                    focus,
                    world.dangerScore,
                    world.foodScore,
                    perception.bodyState.health,
                    perception.bodyState.maxHealth,
                    perception.bodyState.hunger,
                    self.getStress(),
                    self.getBoredom()
            );
        }

        // Increment memory tick
        memory.incrementTick();
        memory.decayImportance();

        // Clear explore state if we switched away from EXPLORE
        if (current == null || current.getType() != ActionIntent.Type.EXPLORE) {
            ActionExecutor.clearExploreState(botEntity);
        }
    }

    /**
     * Processes the next step in the build plan.
     * Returns the intent to execute, or null if build is finished.
     */
    private static ActionIntent processBuildStep() {
        if (buildPlan == null || buildPlan.isEmpty()) {
            stopBuild();
            return null;
        }

        if (!scheduler.isFinished()) {
            return null;
        }

        if (activeBuildIntent != null) {
            if (!isBuildStepComplete(activeBuildIntent)) {
                return activeBuildIntent;
            }
            skills.recordOutcome(activeBuildIntent, true, 0.5f);
            buildStepIndex++;
            activeBuildIntent = null;
        }

        if (buildStepIndex >= buildPlan.size()) {
            LOGGER.info("Build of '{}' completed!", buildTemplateName);
            stopBuild();
            return null;
        }

        return buildPlan.get(buildStepIndex);
    }

    /**
     * Checks if the current build step is complete.
     */
    private static boolean isBuildStepComplete(ActionIntent intent) {
        if (intent == null || botEntity == null) return true;

        return switch (intent.getType()) {
            case MOVE_TO_TARGET -> {
                Vec3 target = (Vec3) intent.getTarget(Vec3.class);
                yield target != null && botEntity.position().distanceTo(target) < 2.0;
            }
            case PLACE_BLOCK, BREAK_BLOCK -> {
                yield true;
            }
            default -> true;
        };
    }

    private static void logToMemory(PerceptionSystem.PerceptionResult perception) {
        PerceptionSystem.PerceptionResult.BodyState state = perception.bodyState;

        // Health drop → DANGER
        if (lastHealth >= 0 && state.health < lastHealth) {
            memory.logEvent(
                    MemorySystem.MemoryEvent.Type.DANGER.name(),
                    state.position,
                    (lastHealth - state.health) / state.maxHealth,
                    "Health dropped from " + lastHealth + " to " + state.health
            );
            personality.getSelfModel().updateAfterFailure("DAMAGE", (lastHealth - state.health) / state.maxHealth);
        }
        lastHealth = state.health;

        // Very low hunger → FOOD_FOUND (or rather, NEED_FOOD — map to existing enum for now)
        if (state.hunger < lastHunger && lastHunger >= 0) {
            // Hunger decreased — ate something, good job
            if (state.hunger <= 6) {
                personality.getSelfModel().updateAfterSuccess("EAT", 0.2f);
                memory.logEvent(
                        MemorySystem.MemoryEvent.Type.FOOD_FOUND.name(),
                        state.position,
                        0.5f,
                        "Ate food, hunger now " + state.hunger
                );
            }
        } else if (state.hunger > lastHunger && lastHunger >= 0) {
            // Hunger increased — getting hungrier
        }
        lastHunger = state.hunger;

        // Nearby hostile entities
        if (perception.visibleEntities != null) {
            for (var e : perception.visibleEntities) {
                if (e != null && botEntity.distanceTo(e) < 10.0) {
                    memory.logEvent(
                            MemorySystem.MemoryEvent.Type.DANGER.name(),
                            e.position(),
                            0.6f,
                            "Nearby hostile: " + e.getName().getString()
                    );
                }
            }
        }
    }

    public static void resetTickCounter() {
        tickCounter = 0;
    }
}
