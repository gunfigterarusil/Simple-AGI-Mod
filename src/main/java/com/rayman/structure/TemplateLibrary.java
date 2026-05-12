package com.rayman.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.Map;

/**
 * Static factory for predefined building templates.
 * Provides common survival structures: shelter, house, farm, wall, pillar.
 */
public class TemplateLibrary {

    private static final Map<String, StructureTemplate> REGISTERED_TEMPLATES = new HashMap<>();

    // --- Static registration of built-in templates ---
    static {
        registerTemplate("small_house", createSmallHouse());
        registerTemplate("shelter", createShelter());
        registerTemplate("farm", createFarm());
        registerTemplate("wall", createWall());
        registerTemplate("pillar", createPillar());
    }

    public static void registerTemplate(String name, StructureTemplate template) {
        REGISTERED_TEMPLATES.put(name, template);
    }

    public static StructureTemplate getTemplate(String name) {
        return REGISTERED_TEMPLATES.get(name);
    }

    /**
     * Retrieves a template by name, falling back to shelter if not found.
     */
    public static StructureTemplate getOrDefault(String name) {
        StructureTemplate template = REGISTERED_TEMPLATES.get(name);
        return template != null ? template : createShelter();
    }

    // ====================
    // Template Definitions
    // ====================

    /**
     * Small House: 3x3 floor, 4 walls (2 high), roof, door opening.
     */
    public static StructureTemplate createSmallHouse() {
        StructureTemplate template = new StructureTemplate("small_house");
        Block floorBlock = Blocks.OAK_PLANKS;
        Block wallBlock = Blocks.COBBLESTONE;
        Block roofBlock = Blocks.OAK_PLANKS;

        // Floor: 3x3 at y=0
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                template.addBlock(new BlockPos(x, 0, z), floorBlock, true);
            }
        }

        // Walls: height 1 and 2, perimeter only, skip door at x=1, z=0
        for (int h = 1; h <= 2; h++) {
            // Front and back walls
            for (int x = 0; x < 3; x++) {
                if (h == 1 && x == 1) continue; // door opening
                template.addBlock(new BlockPos(x, h, 0), wallBlock, true);
            }
            for (int x = 0; x < 3; x++) {
                template.addBlock(new BlockPos(x, h, 2), wallBlock, true);
            }
            // Side walls
            for (int z = 0; z < 3; z++) {
                template.addBlock(new BlockPos(0, h, z), wallBlock, true);
                template.addBlock(new BlockPos(2, h, z), wallBlock, true);
            }
        }

        // Roof (y=3): filled over the walls
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                template.addBlock(new BlockPos(x, 3, z), roofBlock, true);
            }
        }

        return template;
    }

    /**
     * Emergency Shelter: a 3x3 box with roof for temporary survival.
     */
    public static StructureTemplate createShelter() {
        StructureTemplate template = new StructureTemplate("shelter");
        Block block = Blocks.OAK_PLANKS;

        // Floor: 3x3 at y=0
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                template.addBlock(new BlockPos(x, 0, z), block, true);
            }
        }

        // Walls: height 1 and 2, leave front open for access
        for (int h = 1; h <= 2; h++) {
            // Back wall
            for (int x = 0; x < 3; x++) {
                template.addBlock(new BlockPos(x, h, 2), block, true);
            }
            // Side walls
            template.addBlock(new BlockPos(0, h, 0), block, true);
            template.addBlock(new BlockPos(0, h, 1), block, true);
            template.addBlock(new BlockPos(2, h, 0), block, true);
            template.addBlock(new BlockPos(2, h, 1), block, true);
        }

        // Roof (y=3): 3x3 solid
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                template.addBlock(new BlockPos(x, 3, z), block, true);
            }
        }

        return template;
    }

    /**
     * Farm: 2x2 dirt plot with boundary markers.
     */
    public static StructureTemplate createFarm() {
        StructureTemplate template = new StructureTemplate("farm");
        Block dirt = Blocks.DIRT;
        Block boundary = Blocks.OAK_LOG;

        // 2x2 dirt plot at y=0
        for (int x = 0; x < 2; x++) {
            for (int z = 0; z < 2; z++) {
                template.addBlock(new BlockPos(x, 0, z), dirt, true);
            }
        }

        // Corner boundary markers
        template.addBlock(new BlockPos(-1, 0, -1), boundary, false);
        template.addBlock(new BlockPos(2, 0, -1), boundary, false);
        template.addBlock(new BlockPos(-1, 0, 2), boundary, false);
        template.addBlock(new BlockPos(2, 0, 2), boundary, false);

        return template;
    }

    /**
     * Wall: 1 wide, 5 long, 2 high defensive wall.
     */
    public static StructureTemplate createWall() {
        StructureTemplate template = new StructureTemplate("wall");
        Block block = Blocks.COBBLESTONE;

        for (int z = 0; z < 5; z++) {
            for (int y = 0; y < 2; y++) {
                template.addBlock(new BlockPos(0, y, z), block, true);
            }
        }

        return template;
    }

    /**
     * Pillar: 1 block wide, 3 high (for marking or torch placement).
     */
    public static StructureTemplate createPillar() {
        StructureTemplate template = new StructureTemplate("pillar");
        Block block = Blocks.OAK_LOG;

        for (int y = 0; y < 3; y++) {
            template.addBlock(new BlockPos(0, y, 0), block, true);
        }

        return template;
    }
}
