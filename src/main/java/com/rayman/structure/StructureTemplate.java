package com.rayman.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Represents a building template as a list of block placements.
 * Templates define a 3D structure with blocks positioned relative to a template origin.
 */
public class StructureTemplate {

    private final String name;
    private final List<TemplateBlock> blocks = new ArrayList<>();

    public StructureTemplate(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    /**
     * Adds a block to the template at the given offset relative to the template origin.
     */
    public void addBlock(BlockPos offset, Block blockType, boolean required) {
        blocks.add(new TemplateBlock(offset, blockType, required));
    }

    /**
     * Returns an unmodifiable list of all blocks in this template.
     */
    public List<TemplateBlock> getBlocks() {
        return Collections.unmodifiableList(blocks);
    }

    /**
     * Returns the bounding box size of the template (max offset + 1 in each dimension).
     * Returns a BlockPos representing the (width, height, depth).
     */
    public BlockPos getBoundingBox() {
        int maxX = 0, maxY = 0, maxZ = 0;
        for (TemplateBlock block : blocks) {
            BlockPos pos = block.offset();
            if (pos.getX() > maxX) maxX = pos.getX();
            if (pos.getY() > maxY) maxY = pos.getY();
            if (pos.getZ() > maxZ) maxZ = pos.getZ();
        }
        return new BlockPos(maxX + 1, maxY + 1, maxZ + 1);
    }

    /**
     * Returns all required blocks (used for inventory/material checks).
     */
    public List<TemplateBlock> getRequiredBlocks() {
        List<TemplateBlock> required = new ArrayList<>();
        for (TemplateBlock block : blocks) {
            if (block.required()) {
                required.add(block);
            }
        }
        return required;
    }

    /**
     * Gets the count of a specific block type in the template (for material planning).
     */
    public int getBlockCount(Block blockType) {
        int count = 0;
        for (TemplateBlock block : blocks) {
            if (block.blockType() == blockType) {
                count++;
            }
        }
        return count;
    }

    /**
     * Internal record representing a single block placement within the template.
     */
    public record TemplateBlock(BlockPos offset, Block blockType, boolean required) {
    }
}
