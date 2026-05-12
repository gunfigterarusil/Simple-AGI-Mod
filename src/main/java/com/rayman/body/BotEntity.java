package com.rayman.body;

import com.mojang.authlib.GameProfile;
import com.rayman.body.core.Homeostasis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

import java.util.UUID;

public class BotEntity extends FakePlayer {
    public static final UUID BOT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final String BOT_NAME = "SimpleAGI";

    private Vec3 targetLook;
    private Vec3 moveDelta;
    private boolean shouldAttack;
    private boolean shouldUseItem;
    private BlockPos targetBreakPos;
    private BlockPos targetPlacePos;
    private Block targetPlaceBlockType;
    private final Homeostasis homeostasis;

    public BotEntity(ServerLevel level) {
        super(level, new GameProfile(BOT_UUID, BOT_NAME));
        this.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        this.targetLook = null;
        this.moveDelta = Vec3.ZERO;
        this.shouldAttack = false;
        this.shouldUseItem = false;
        this.targetBreakPos = null;
        this.targetPlacePos = null;
        this.targetPlaceBlockType = null;
        this.homeostasis = new Homeostasis();
    }

    public static BotEntity spawn(ServerLevel level, BlockPos pos) {
        BotEntity bot = new BotEntity(level);
        bot.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(bot);
        return bot;
    }

    @Override
    public void tick() {
        // Handle movement
        if (this.moveDelta != null && !this.moveDelta.equals(Vec3.ZERO)) {
            this.setDeltaMovement(this.moveDelta);
            this.moveDelta = Vec3.ZERO;
        }

        // Handle looking
        if (this.targetLook != null) {
            this.lookAt(targetLook);
            this.targetLook = null;
        }

        // Handle attacking
        if (this.shouldAttack) {
            this.swing(InteractionHand.MAIN_HAND);
            this.shouldAttack = false;
        }

        // Handle using item (generic)
        if (this.shouldUseItem) {
            ItemStack stack = this.getMainHandItem();
            if (!stack.isEmpty()) {
                stack.use(this.level(), this, InteractionHand.MAIN_HAND);
            }
            this.shouldUseItem = false;
        }

        // Handle breaking blocks
        if (this.targetBreakPos != null) {
            // Check if the block is already air before breaking
            if (!this.level().isEmptyBlock(this.targetBreakPos)) {
                this.level().destroyBlock(targetBreakPos, true, this);
            }
            this.targetBreakPos = null;
        }

        // Handle placing blocks
        if (this.targetPlacePos != null && this.targetPlaceBlockType != null) {
            placeBlockInternal();
            this.targetPlacePos = null;
            this.targetPlaceBlockType = null;
        }

        super.tick();
    }

    public void setTargetLook(Vec3 target) {
        this.targetLook = target;
    }

    public void setMoveDelta(Vec3 delta) {
        this.moveDelta = delta;
    }

    public void triggerAttack() {
        this.shouldAttack = true;
    }

    public void triggerUseItem() {
        this.shouldUseItem = true;
    }

    public void setTargetBreakPos(BlockPos pos) {
        this.targetBreakPos = pos;
    }

    // ==============================
    // New Block Placement Methods
    // ==============================

    /**
     * Places the specified block at the given position.
     * The bot must have the block in its main hand.
     *
     * @param pos   the position to place the block at
     * @param block the block type to place
     */
    public void placeBlockAt(BlockPos pos, Block block) {
        // Ensure correct block type is equipped
        ItemStack handStack = this.getMainHandItem();
        if (handStack.isEmpty() || !(handStack.getItem() instanceof BlockItem) ||
            ((BlockItem) handStack.getItem()).getBlock() != block) {
            // Try to equip the block
            if (!InventorySystem.equipBlock(this, block)) {
                return; // Could not equip the block
            }
        }

        this.targetPlacePos = pos;
        this.targetPlaceBlockType = block;
    }

    /**
     * Checks if the bot has the given block in its inventory.
     *
     * @param block the block to check
     * @return true if the bot has at least one of this block
     */
    public boolean hasBlock(Block block) {
        ItemStack handStack = this.getMainHandItem();
        if (!handStack.isEmpty() && handStack.getItem() == block.asItem()) {
            return true;
        }

        for (int i = 0; i < this.getInventory().getContainerSize(); i++) {
            ItemStack stack = this.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getItem() == block.asItem()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Internal method to handle actual block placement logic.
     * Looks at the adjacent face of the target and uses the item.
     */
    private void placeBlockInternal() {
        if (this.targetPlacePos == null || this.targetPlaceBlockType == null) return;
        if (!this.level().isEmptyBlock(this.targetPlacePos)) {
            if (this.level().getBlockState(this.targetPlacePos).is(this.targetPlaceBlockType)) {
                return;
            }
            return;
        }

        ItemStack stack = this.getMainHandItem();
        if (!(stack.getItem() instanceof BlockItem blockItem) || blockItem.getBlock() != this.targetPlaceBlockType) {
            return;
        }

        for (Direction face : Direction.values()) {
            BlockPos clickedPos = this.targetPlacePos.relative(face.getOpposite());
            if (this.level().isEmptyBlock(clickedPos)) {
                continue;
            }

            Vec3 hitLocation = Vec3.atCenterOf(clickedPos).add(
                    face.getStepX() * 0.5,
                    face.getStepY() * 0.5,
                    face.getStepZ() * 0.5
            );
            BlockHitResult hitResult = new BlockHitResult(hitLocation, face, clickedPos, false);

            this.lookAt(Vec3.atCenterOf(this.targetPlacePos));
            this.swing(InteractionHand.MAIN_HAND);

            InteractionResult result = blockItem.useOn(new UseOnContext(this, InteractionHand.MAIN_HAND, hitResult));
            if (result.consumesAction()) {
                return;
            }
        }
    }

    /**
     * Equips a block type as the current main hand item.
     *
     * @param block the block to equip
     */
    public void equipBlock(Block block) {
        InventorySystem.equipBlock(this, block);
    }

    /**
     * Get the homeostasis system for this bot (live body state).
     */
    public Homeostasis getHomeostasis() {
        return homeostasis;
    }

    private void lookAt(Vec3 target) {
        double dx = target.x - this.getX();
        double dy = target.y - (this.getY() + this.getEyeHeight());
        double dz = target.z - this.getZ();
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * (180 / Math.PI)) - 90;
        float pitch = (float) (-(Math.atan2(dy, horizontalDist) * (180 / Math.PI)));
        this.setYRot(yaw);
        this.setXRot(pitch);
    }
}
