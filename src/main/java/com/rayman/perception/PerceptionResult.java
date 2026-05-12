package com.rayman.perception;

import com.rayman.body.BotEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Encapsulates everything the bot perceives in a single tick.
 * Replaces the old omniscient scan with a realistic vision model:
 * - central vision (clear details, cone-based)
 * - peripheral vision (motion/danger only)
 * - visual memory (recently seen things now out of view)
 * - attention focus (limited priority slots)
 */
public class PerceptionResult {

    /** The bot this perception belongs to. */
    public BotEntity bot;

    /** Entities clearly seen within the central vision cone (not occluded). */
    public List<LivingEntity> visibleEntities = new ArrayList<>();

    /** Entities detected in peripheral vision (motion/danger only, less detail). */
    public List<LivingEntity> peripheralEntities = new ArrayList<>();

    /** Items on the ground within the central vision cone. */
    public List<ItemEntity> nearbyItems = new ArrayList<>();

    /** Blocks within the field of view that the bot can see. */
    public List<BlockPos> visibleBlocks = new ArrayList<>();

    /** Current body state (health, hunger, inventory, etc.). */
    public BodyState bodyState;

    /** Raycast target directly in front of the bot (what the bot is looking at). */
    public HitResult raycastTarget;

    /** Recently-seen entities/blocks now out of view. */
    public VisualMemory visualMemory = new VisualMemory();

    /** Current attention focus slots. */
    public AttentionFocus attentionFocus = new AttentionFocus();

    /** Effective visibility range for this tick. */
    public float visibilityRange = 64.0f;

    /**
     * Legacy field for backward compatibility.
     * Maps to visibleEntities for old consumers.
     * @deprecated Use {@link #visibleEntities} or {@link #peripheralEntities} instead.
     */
    @Deprecated
    public List<LivingEntity> nearbyEntities = new ArrayList<>();

    /**
     * Legacy field for backward compatibility.
     * Maps to visibleBlocks for old consumers.
     * @deprecated Use {@link #visibleBlocks} instead.
     */
    @Deprecated
    public List<BlockPos> nearbyBlocks = new ArrayList<>();

    public static class BodyState {
        public float health;
        public float maxHealth;
        public int hunger;
        public List<ItemStack> inventory;
        public Vec3 position;
        public boolean onGround;
    }
}
