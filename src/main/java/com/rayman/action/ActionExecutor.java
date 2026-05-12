package com.rayman.action;

import com.rayman.body.BotEntity;
import com.rayman.perception.PerceptionSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Executes action intents. Manages persistent exploration direction and routing.
 * Routes build-related intents (PLACE_BLOCK, BREAK_BLOCK) to BuildExecutor.
 * Handles move, attack, eat, flee, explore and other basic actions.
 */
public class ActionExecutor {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Random RANDOM = new Random();

    // Persistent state for EXPLORE
    private static final Map<BotEntity, ExploreState> exploreStates = new HashMap<>();

    /**
     * New unified execution method: routes any intent to the appropriate bot action.
     * Keeps old static methods for backward compatibility.
     */
    public static void execute(BotEntity bot, ActionIntent intent, PerceptionSystem.PerceptionResult perception) {
        if (intent == null) return;

        switch (intent.getType()) {
            case IDLE -> {
                bot.setMoveDelta(Vec3.ZERO);
            }
            case MOVE_FORWARD -> {
                Direction dir = bot.getDirection();
                double speed = 0.3;
                Vec3 delta = new Vec3(dir.getStepX() * speed, 0, dir.getStepZ() * speed);
                bot.setMoveDelta(delta);
            }
            case MOVE_BACKWARD -> {
                Direction dir = bot.getDirection().getOpposite();
                double speed = 0.3;
                Vec3 delta = new Vec3(dir.getStepX() * speed, 0, dir.getStepZ() * speed);
                bot.setMoveDelta(delta);
            }
            case MOVE_LEFT -> {
                Direction dir = bot.getDirection().getCounterClockWise();
                double speed = 0.3;
                Vec3 delta = new Vec3(dir.getStepX() * speed, 0, dir.getStepZ() * speed);
                bot.setMoveDelta(delta);
            }
            case MOVE_RIGHT -> {
                Direction dir = bot.getDirection().getClockWise();
                double speed = 0.3;
                Vec3 delta = new Vec3(dir.getStepX() * speed, 0, dir.getStepZ() * speed);
                bot.setMoveDelta(delta);
            }
            case MOVE_TO_TARGET -> {
                Vec3 target = (Vec3) intent.getTarget(Vec3.class);
                if (target != null) {
                    Vec3 diff = target.subtract(bot.position());
                    if (diff.lengthSqr() > 0.01) {
                        Vec3 dir = diff.normalize();
                        Vec3 delta = new Vec3(dir.x * 0.3, 0, dir.z * 0.3);
                        bot.setMoveDelta(delta);
                        bot.setTargetLook(target);
                    } else {
                        bot.setMoveDelta(Vec3.ZERO);
                    }
                }
            }
            case LOOK_AT -> {
                Vec3 target = (Vec3) intent.getTarget(Vec3.class);
                if (target != null) {
                    bot.setTargetLook(target);
                }
            }
            case ATTACK_ENTITY -> {
                Object target = intent.getTarget();
                if (target instanceof LivingEntity living) {
                    bot.setTargetLook(living.position());
                    bot.triggerAttack();
                    if (living.distanceTo(bot) < 3.0) {
                        bot.attack(living);
                    }
                } else {
                    bot.triggerAttack();
                }
            }
            case USE_ITEM -> {
                bot.triggerUseItem();
            }
            case BREAK_BLOCK -> {
                BlockPos pos = (BlockPos) intent.getTarget(BlockPos.class);
                if (pos != null) {
                    bot.setTargetBreakPos(pos);
                }
            }
            case EAT -> {
                // Try eating from inventory first
                for (int i = 0; i < bot.getInventory().items.size(); i++) {
                    ItemStack stack = bot.getInventory().items.get(i);
                    if (stack.isEdible()) {
                        bot.setItemInHand(InteractionHand.MAIN_HAND, stack);
                        bot.triggerUseItem();
                        break;
                    }
                }
            }
            case FLEE -> {
                Object target = intent.getTarget();
                Vec3 fleeDir;
                if (target instanceof LivingEntity living) {
                    fleeDir = bot.position().subtract(living.position()).normalize();
                } else {
                    fleeDir = new Vec3(Math.random() - 0.5, 0, Math.random() - 0.5).normalize();
                }
                Vec3 fleeDelta = new Vec3(fleeDir.x * 0.6, 0, fleeDir.z * 0.6);
                bot.setMoveDelta(fleeDelta);
            }
            case EXPLORE -> {
                // Persistent direction for true exploration (not random twitching)
                ExploreState state = getOrCreateExploreState(bot);
                Vec3 delta = state.getDirection(bot);
                bot.setMoveDelta(delta);
                Vec3 lookTarget = bot.position().add(delta.scale(5.0));
                bot.setTargetLook(lookTarget);
            }
            case BUILD_PHASE -> {
                // BUILD_PHASE is handled by AIController, nothing to do here
            }
            default -> {
                LOGGER.warn("Unhandled intent: {}", intent);
            }
        }
    }

    private static ExploreState getOrCreateExploreState(BotEntity bot) {
        ExploreState state = exploreStates.get(bot);
        if (state == null) {
            state = new ExploreState();
            exploreStates.put(bot, state);
        }
        return state;
    }

    public static void clearExploreState(BotEntity bot) {
        exploreStates.remove(bot);
    }

    public static void execute(BotEntity bot) {
        // Legacy no-op; kept for backward compatibility.
    }

    public static void move(BotEntity bot, Direction direction) {
        double speed = 0.3;
        Vec3 delta = switch (direction) {
            case NORTH -> new Vec3(0, 0, -speed);
            case SOUTH -> new Vec3(0, 0, speed);
            case WEST -> new Vec3(-speed, 0, 0);
            case EAST -> new Vec3(speed, 0, 0);
            default -> Vec3.ZERO;
        };
        bot.setMoveDelta(delta);
    }

    public static void move(BotEntity bot, Vec3 delta) {
        bot.setMoveDelta(delta);
    }

    public static void lookAt(BotEntity bot, Vec3 target) {
        bot.setTargetLook(target);
    }

    public static void lookAt(BotEntity bot, LivingEntity target) {
        bot.setTargetLook(target.position());
    }

    public static void attack(BotEntity bot) {
        bot.triggerAttack();
    }

    public static void attackEntity(BotEntity bot, LivingEntity target) {
        bot.setTargetLook(target.position());
        bot.triggerAttack();
        if (target.distanceTo(bot) < 3.0) {
            bot.attack(target);
        }
    }

    public static void useItem(BotEntity bot) {
        bot.triggerUseItem();
    }

    public static void breakBlock(BotEntity bot, BlockPos pos) {
        bot.setTargetBreakPos(pos);
    }

    /**
     * Internal state for persistent explore direction.
     */
    private static class ExploreState {
        private double angle;
        private int ticksRemaining;
        private static final int DURATION_TICKS = 200; // ~10 seconds at 20 tps

        ExploreState() {
            this.angle = Math.random() * 2 * Math.PI;
            this.ticksRemaining = DURATION_TICKS + RANDOM.nextInt(100);
        }

        Vec3 getDirection(BotEntity bot) {
            ticksRemaining--;
            if (ticksRemaining <= 0) {
                // Pick a new random direction, slightly away from current
                angle += (Math.random() - 0.5) * Math.PI;
                ticksRemaining = DURATION_TICKS + RANDOM.nextInt(100);
            }

            // Slight randomness so it's not perfect straight-line robotic
            double effectiveAngle = angle + (Math.random() - 0.5) * 0.3;
            double speed = 0.3;
            return new Vec3(Math.cos(effectiveAngle) * speed, 0, Math.sin(effectiveAngle) * speed);
        }
    }
}
