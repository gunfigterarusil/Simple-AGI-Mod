package com.rayman.action;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/**
 * Represents a specific intention the bot wants to perform.
 * Use the static factory methods on each enum value to create instances with targets.
 */
public class ActionIntent {
    public enum Type {
        IDLE,
        MOVE_FORWARD, MOVE_BACKWARD, MOVE_LEFT, MOVE_RIGHT,
        MOVE_TO_TARGET,
        LOOK_AT,
        ATTACK_ENTITY,
        USE_ITEM,
        BREAK_BLOCK,
        EAT,
        FLEE,
        EXPLORE,
        PLACE_BLOCK,
        BUILD_PHASE,
        /** Drop an item stack toward a target entity (resource exchange initiation). */
        OFFER_ITEM,
        /** Move toward and pick up an item previously offered (resource exchange acceptance). */
        ACCEPT_ITEM
    }

    private final Type type;
    private final Object target;

    private ActionIntent(Type type, Object target) {
        this.type = type;
        this.target = target;
    }

    public Type getType() { return type; }

    public Object getTarget() { return target; }

    @SuppressWarnings("unchecked")
    public <T> T getTarget(Class<T> clazz) {
        if (target != null && clazz.isInstance(target)) {
            return (T) target;
        }
        return null;
    }

    public ActionIntent withTarget(Object newTarget) {
        return new ActionIntent(this.type, newTarget);
    }

    /**
     * Two intents are equal if they have the same type and the same logical target.
     * LivingEntity targets are compared by UUID (stable across tick boundaries).
     * Vec3 and all other targets use their own equals().
     * This is required for ActionField's HashMap to merge duplicate factory-created intents.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ActionIntent ai)) return false;
        if (type != ai.type) return false;
        if (target == ai.target) return true;
        if (target == null || ai.target == null) return false;
        // Entity targets: compare by UUID so the same entity referenced twice merges correctly
        if (target instanceof LivingEntity le1 && ai.target instanceof LivingEntity le2) {
            return le1.getUUID().equals(le2.getUUID());
        }
        return Objects.equals(target, ai.target);
    }

    @Override
    public int hashCode() {
        int h = type.hashCode();
        if (target == null) return h;
        // Use UUID hash for entities, otherwise standard hash
        if (target instanceof LivingEntity le) return 31 * h + le.getUUID().hashCode();
        return 31 * h + target.hashCode();
    }

    @Override
    public String toString() {
        return "ActionIntent[" + type + ", target=" + target + "]";
    }

    // --- Static constants (no target) ---
    public static final ActionIntent IDLE = new ActionIntent(Type.IDLE, null);
    public static final ActionIntent MOVE_FORWARD = new ActionIntent(Type.MOVE_FORWARD, null);
    public static final ActionIntent MOVE_BACKWARD = new ActionIntent(Type.MOVE_BACKWARD, null);
    public static final ActionIntent MOVE_LEFT = new ActionIntent(Type.MOVE_LEFT, null);
    public static final ActionIntent MOVE_RIGHT = new ActionIntent(Type.MOVE_RIGHT, null);
    public static final ActionIntent USE_ITEM = new ActionIntent(Type.USE_ITEM, null);
    public static final ActionIntent EXPLORE = new ActionIntent(Type.EXPLORE, null);
    public static final ActionIntent EAT = new ActionIntent(Type.EAT, null);
    public static final ActionIntent MOVE_TO_TARGET = new ActionIntent(Type.MOVE_TO_TARGET, null);
    public static final ActionIntent LOOK_AT = new ActionIntent(Type.LOOK_AT, null);
    public static final ActionIntent ATTACK_ENTITY = new ActionIntent(Type.ATTACK_ENTITY, null);
    public static final ActionIntent BREAK_BLOCK = new ActionIntent(Type.BREAK_BLOCK, null);
    public static final ActionIntent FLEE = new ActionIntent(Type.FLEE, null);
    public static final ActionIntent BUILD_PHASE = new ActionIntent(Type.BUILD_PHASE, null);

    // --- Factory methods for targeted intents ---
    public static ActionIntent moveTo(Vec3 target) {
        return new ActionIntent(Type.MOVE_TO_TARGET, target);
    }

    public static ActionIntent moveTo(BlockPos target) {
        return new ActionIntent(Type.MOVE_TO_TARGET, Vec3.atCenterOf(target));
    }

    public static ActionIntent lookAt(Vec3 target) {
        return new ActionIntent(Type.LOOK_AT, target);
    }

    public static ActionIntent lookAt(BlockPos target) {
        return new ActionIntent(Type.LOOK_AT, Vec3.atCenterOf(target));
    }

    public static ActionIntent attackEntity(net.minecraft.world.entity.LivingEntity target) {
        return new ActionIntent(Type.ATTACK_ENTITY, target);
    }

    public static ActionIntent breakBlock(BlockPos target) {
        return new ActionIntent(Type.BREAK_BLOCK, target);
    }

    public static ActionIntent fleeFrom(Vec3 target) {
        return new ActionIntent(Type.FLEE, target);
    }

    public static ActionIntent fleeFrom(net.minecraft.world.entity.LivingEntity target) {
        return new ActionIntent(Type.FLEE, target);
    }

    // --- Build system factory methods ---
    public static ActionIntent placeBlock(BlockPos pos, Block blockType) {
        return new ActionIntent(Type.PLACE_BLOCK, new PlaceBlockTarget(pos, blockType));
    }

    /**
     * Internal record for PLACE_BLOCK target data.
     */
    public record PlaceBlockTarget(BlockPos pos, Block blockType) {}

    // --- Resource exchange factory methods ---

    /**
     * Intent to offer an item stack to a specific target entity.
     * The item will be dropped in the world with a pickup delay so the target can collect it.
     */
    public static ActionIntent offerItem(ItemStack stack, LivingEntity target) {
        return new ActionIntent(Type.OFFER_ITEM, new OfferItemTarget(stack, target));
    }

    /**
     * Intent to move toward and pick up an item at the given world position.
     */
    public static ActionIntent acceptItem(Vec3 itemPos) {
        return new ActionIntent(Type.ACCEPT_ITEM, itemPos);
    }

    /**
     * Target data for OFFER_ITEM actions.
     */
    public record OfferItemTarget(ItemStack stack, LivingEntity target) {}
}
