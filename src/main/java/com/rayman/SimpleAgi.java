package com.rayman;

import com.mojang.logging.LogUtils;
import com.rayman.ai.AttachedMobController;
import com.rayman.ai.AIController;
import com.rayman.social.LocalSignalField;
import com.rayman.body.BotEntity;
import com.rayman.memory.PersistentMemoryManager;
import com.rayman.structure.TemplateLibrary;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

import com.mojang.brigadier.arguments.IntegerArgumentType;

@Mod(SimpleAgi.MODID)
public class SimpleAgi {

    public static final String MODID = "simple_agi";

    /** Global gamerule: when true, AGI cognition is active for all attached mobs. */
    public static final GameRules.Key<GameRules.BooleanValue> GLOBAL_COGNITION =
            GameRules.register("globalCognition", GameRules.Category.MOBS,
                    GameRules.BooleanValue.create(false));
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<Block> EXAMPLE_BLOCK = BLOCKS.register("example_block", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.STONE)));
    public static final RegistryObject<Item> EXAMPLE_BLOCK_ITEM = ITEMS.register("example_block", () -> new BlockItem(EXAMPLE_BLOCK.get(), new Item.Properties()));
    public static final RegistryObject<Item> EXAMPLE_ITEM = ITEMS.register("example_item", () -> new Item(new Item.Properties().food(new FoodProperties.Builder()
            .alwaysEat().nutrition(1).saturationMod(2f).build())));

    public static final RegistryObject<CreativeModeTab> EXAMPLE_TAB = CREATIVE_MODE_TABS.register("example_tab", () -> CreativeModeTab.builder()
            .withTabsBefore(CreativeModeTabs.COMBAT)
            .icon(() -> EXAMPLE_ITEM.get().getDefaultInstance())
            .displayItems((parameters, output) -> {
                output.accept(EXAMPLE_ITEM.get());
            }).build());

    public SimpleAgi() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        modEventBus.addListener(this::commonSetup);

        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);

        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(AIController.class);

        modEventBus.addListener(this::addCreative);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("HELLO FROM COMMON SETUP");
        LOGGER.info("DIRT BLOCK >> {}", ForgeRegistries.BLOCKS.getKey(Blocks.DIRT));

        if (Config.logDirtBlock)
            LOGGER.info("DIRT BLOCK >> {}", ForgeRegistries.BLOCKS.getKey(Blocks.DIRT));

        LOGGER.info(Config.magicNumberIntroduction + Config.magicNumber);

        Config.items.forEach((item) -> LOGGER.info("ITEM >> {}", item.toString()));
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS)
            event.accept(EXAMPLE_BLOCK_ITEM);
    }

    /**
     * Phase 2 — EntityBrainProvider: auto-attach AGI to mobs that join the world
     * when the globalCognition gamerule is enabled.
     */
    @SubscribeEvent
    public void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (!mob.isAlive()) return;
        if (AttachedMobController.isAttached(mob)) return;
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) return;
        if (serverLevel.getGameRules().getBoolean(GLOBAL_COGNITION)) {
            AttachedMobController.attach(mob);
        }
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        PersistentMemoryManager.getOrCreate(event.getServer());
        LOGGER.info("SimpleAGI PersistentMemoryManager initialised");
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        PersistentMemoryManager pmm = PersistentMemoryManager.getInstance();
        if (pmm != null) {
            pmm.flushAll();
            PersistentMemoryManager.reset();
        }
        // BUG-FIX #25: clear signal field instances so stale signals don't carry over
        // if the server is restarted in the same JVM (integrated/dev environment)
        LocalSignalField.clearAll();
        AttachedMobController.detachAll();
        LOGGER.info("SimpleAGI memories flushed to disk, signal field cleared");
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
            Commands.literal("simpleagi")
                .then(Commands.literal("spawn")
                    .executes(context -> {
                        if (context.getSource().getPlayer() != null) {
                            BlockPos pos = context.getSource().getPlayer().blockPosition();
                            BotEntity bot = BotEntity.spawn(context.getSource().getLevel(), pos);
                            AIController.setBot(bot);
                            context.getSource().sendSuccess(() -> Component.literal("Bot spawned!"), true);
                        }
                        return 1;
                    }))
                .then(Commands.literal("kill")
                    .executes(context -> {
                        BotEntity bot = AIController.getBot();
                        if (bot != null) {
                            bot.remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
                            AIController.setBot(null);
                            context.getSource().sendSuccess(() -> Component.literal("Bot removed!"), true);
                        } else {
                            context.getSource().sendFailure(Component.literal("No bot to remove!"));
                        }
                        return 1;
                    }))
                .then(Commands.literal("attach")
                    .executes(context -> {
                        ServerPlayer player = context.getSource().getPlayer();
                        if (player == null) {
                            context.getSource().sendFailure(Component.literal("Only a player can attach SimpleAGI to a mob"));
                            return 0;
                        }

                        Mob target = findLookedAtMob(player, 24.0);
                        if (target == null) {
                            context.getSource().sendFailure(Component.literal("Look at a mob within 24 blocks first"));
                            return 0;
                        }

                        if (AttachedMobController.attach(target)) {
                            context.getSource().sendSuccess(() ->
                                    Component.literal("SimpleAGI attached to " + target.getName().getString()), true);
                            return 1;
                        }

                        context.getSource().sendFailure(Component.literal("Failed to attach SimpleAGI"));
                        return 0;
                    }))
                .then(Commands.literal("attach_type")
                    .then(Commands.argument("entity_type", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 128))
                            .executes(context -> {
                                ServerPlayer player = context.getSource().getPlayer();
                                if (player == null) {
                                    context.getSource().sendFailure(Component.literal("Only a player can attach SimpleAGI to nearby mobs"));
                                    return 0;
                                }

                                ResourceLocation id = context.getArgument("entity_type", ResourceLocation.class);
                                EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(id);
                                if (type == null) {
                                    context.getSource().sendFailure(Component.literal("Unknown entity type: " + id));
                                    return 0;
                                }

                                int radius = IntegerArgumentType.getInteger(context, "radius");
                                int attached = attachNearbyType(player, type, radius);
                                context.getSource().sendSuccess(() ->
                                        Component.literal("Attached SimpleAGI to " + attached + " mob(s) of type " + id), true);
                                return attached;
                            }))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayer();
                            if (player == null) {
                                context.getSource().sendFailure(Component.literal("Only a player can attach SimpleAGI to nearby mobs"));
                                return 0;
                            }

                            ResourceLocation id = context.getArgument("entity_type", ResourceLocation.class);
                            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(id);
                            if (type == null) {
                                context.getSource().sendFailure(Component.literal("Unknown entity type: " + id));
                                return 0;
                            }

                            int attached = attachNearbyType(player, type, 32);
                            context.getSource().sendSuccess(() ->
                                    Component.literal("Attached SimpleAGI to " + attached + " mob(s) of type " + id), true);
                            return attached;
                        })))
                .then(Commands.literal("detach")
                    .executes(context -> {
                        ServerPlayer player = context.getSource().getPlayer();
                        if (player == null) {
                            context.getSource().sendFailure(Component.literal("Only a player can detach SimpleAGI from a mob"));
                            return 0;
                        }

                        Mob target = findLookedAtMob(player, 24.0);
                        if (target == null) {
                            context.getSource().sendFailure(Component.literal("Look at an attached mob within 24 blocks first"));
                            return 0;
                        }

                        if (AttachedMobController.detach(target)) {
                            context.getSource().sendSuccess(() ->
                                    Component.literal("SimpleAGI detached from " + target.getName().getString()), true);
                            return 1;
                        }

                        context.getSource().sendFailure(Component.literal("That mob is not controlled by SimpleAGI"));
                        return 0;
                    }))
                .then(Commands.literal("detach_all")
                    .executes(context -> {
                        int count = AttachedMobController.detachAll();
                        context.getSource().sendSuccess(() ->
                                Component.literal("Detached SimpleAGI from " + count + " mob(s)"), true);
                        return count;
                    }))
                .then(Commands.literal("agents")
                    .executes(context -> {
                        context.getSource().sendSuccess(() ->
                                Component.literal("Attached mob agents: " + AttachedMobController.count()), false);
                        return AttachedMobController.count();
                    }))
                // --- Stage 3: Build System Commands ---
                .then(Commands.literal("build")
                    .then(Commands.argument("template", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                        .suggests((context, builder) ->
                            net.minecraft.commands.SharedSuggestionProvider.suggest(
                                java.util.Arrays.asList("shelter", "small_house", "farm", "wall", "pillar"),
                                builder
                            )
                        )
                        .executes(context -> {
                            String templateName = context.getArgument("template", net.minecraft.resources.ResourceLocation.class).toString();
                            boolean started = AIController.startBuild(templateName);
                            if (started) {
                                context.getSource().sendSuccess(() ->
                                        Component.literal("Started building template: " + templateName), true);
                                return 1;
                            } else {
                                context.getSource().sendFailure(
                                        Component.literal("Failed to start build (template not found or missing materials)"));
                                return 0;
                            }
                        }))
                    .executes(context -> {
                        // Default build command without argument
                        boolean started = AIController.startBuild("shelter");
                        if (started) {
                            context.getSource().sendSuccess(() ->
                                    Component.literal("Started building default template: shelter"), true);
                            return 1;
                        } else {
                            context.getSource().sendFailure(
                                    Component.literal("Failed to start build (no bot or missing materials)"));
                            return 0;
                        }
                    }))
                .then(Commands.literal("build_stop")
                    .executes(context -> {
                        AIController.stopBuild();
                        context.getSource().sendSuccess(() -> Component.literal("Build stopped"), true);
                        return 1;
                    }))
        );
    }

    private static Mob findLookedAtMob(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));
        AABB searchArea = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);

        Mob best = null;
        double bestDistance = range * range;
        for (Entity entity : player.level().getEntities(player, searchArea, e -> e instanceof Mob && e.isAlive())) {
            AABB box = entity.getBoundingBox().inflate(0.4);
            var hit = box.clip(eye, end);
            if (hit.isEmpty()) continue;

            double distance = eye.distanceToSqr(hit.get());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = (Mob) entity;
            }
        }
        return best;
    }

    private static int attachNearbyType(ServerPlayer player, EntityType<?> type, int radius) {
        int count = 0;
        AABB area = player.getBoundingBox().inflate(radius);
        for (Mob mob : player.level().getEntitiesOfClass(Mob.class, area, mob -> mob.getType() == type && mob.isAlive())) {
            if (AttachedMobController.attach(mob)) {
                count++;
            }
        }
        return count;
    }

    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            LOGGER.info("HELLO FROM CLIENT SETUP");
        }
    }
}
