package com.appliedmoremachines.adaptive;

import appeng.api.config.PowerUnit;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import com.appliedmoremachines.integration.FakeDataFlow;

/** Shapeless counterfeiting catalogue. Quantities may span input slots. */
public final class FakeRecipes {
    public static final int ENERGY = 4000;
    private static final String PATH_PREFIX = "fake/";
    private static final String FLOATING_MATTER = "floating_matter";
    private static final String FIRMAMENT_DUST = "firmament_dust";
    public record Entry(ResourceLocation id, FakeTier tier, List<ItemStack> inputs, ItemStack output,
            FluidStack fluidInput, FluidStack fluidOutput, double energy, boolean custom) {
        public Entry {
            inputs = inputs.stream().map(ItemStack::copy).toList(); output = output.copy();
            fluidInput = fluidInput.copy(); fluidOutput = fluidOutput.copy();
        }
        public Entry(ResourceLocation id, FakeTier tier, List<ItemStack> inputs, ItemStack output) {
            this(id, tier, inputs, output, FluidStack.EMPTY, FluidStack.EMPTY);
        }
        public Entry(ResourceLocation id, FakeTier tier, List<ItemStack> inputs, ItemStack output, FluidStack fluidInput, FluidStack fluidOutput) {
            this(id, tier, inputs, output, fluidInput, fluidOutput, ENERGY, false);
        }
        @Override public List<ItemStack> inputs() { return inputs.stream().map(ItemStack::copy).toList(); }
        @Override public ItemStack output() { return output.copy(); }
        @Override public FluidStack fluidInput() { return fluidInput.copy(); }
        @Override public FluidStack fluidOutput() { return fluidOutput.copy(); }
        public int dataFlow() { return !custom && id.equals(FakeDataFlow.RECIPE) ? 1000 : 0; }
        public boolean directNetworkPower() {
            return !custom && id.getNamespace().equals("ae2mm")
                    && (id.getPath().equals(PATH_PREFIX + FLOATING_MATTER) || id.getPath().equals(PATH_PREFIX + FIRMAMENT_DUST));
        }
        public List<ItemStack> displayInputs() {
            if (custom) return inputs();
            if (dataFlow() > 0) {
                var grid = new ArrayList<>(java.util.Collections.nCopies(5, ItemStack.EMPTY));
                grid.set(4, inputs.getFirst().copy());
                return List.copyOf(grid);
            }
            if (output.is(Items.BEDROCK)) {
                var grid = new ArrayList<ItemStack>();
                for (int i = 0; i < 9; i++) grid.add(s(i == 4 ? Items.DEEPSLATE : Items.STONE, 512));
                return List.copyOf(grid);
            }
            return switch (id.getPath()) {
                case PATH_PREFIX + "matter_ball_nugget" -> ring(Items.IRON_NUGGET, Items.WHITE_DYE);
                case PATH_PREFIX + "matter_ball_ingot" -> ring(Items.IRON_INGOT, Items.WHITE_DYE);
                case PATH_PREFIX + "matter_ball_block" -> ring(Items.IRON_BLOCK, Items.WHITE_DYE);
                case PATH_PREFIX + "singularity" -> ring(item("ae2:fluix_pearl"), item("ae2:matter_ball"));
                case PATH_PREFIX + "creeper_head", PATH_PREFIX + "skeleton_skull", PATH_PREFIX + "zombie_head" ->
                        ring(inputs.getFirst().getItem(), inputs.get(1).getItem());
                case PATH_PREFIX + "piglin_head" -> java.util.stream.IntStream.range(0, 9).mapToObj(i -> switch (i) {
                    case 3, 5 -> s(Items.PORKCHOP, 1);
                    case 4 -> s(Items.SKELETON_SKULL, 1);
                    default -> s(Items.LEATHER, 1);
                }).toList();
                case PATH_PREFIX + "enderman_head" -> java.util.stream.IntStream.range(0, 9).mapToObj(i -> switch (i) {
                    case 3, 5 -> s(Items.ENDER_PEARL, 1);
                    case 4 -> s(Items.SKELETON_SKULL, 1);
                    case 7 -> ItemStack.EMPTY;
                    default -> s(Items.BLACK_DYE, 1);
                }).toList();
                case PATH_PREFIX + "data_meteorite_0", PATH_PREFIX + "data_meteorite_1", PATH_PREFIX + "data_meteorite_2" ->
                        java.util.stream.IntStream.range(0, 9).mapToObj(i -> i == 4 ? inputs.get(2).copy()
                                : inputs.get(i % 2).copyWithCount(1)).toList();
                case PATH_PREFIX + "cobweb" -> java.util.stream.IntStream.range(0, 9)
                        .mapToObj(i -> s(i % 2 == 0 ? Items.STICK : Items.WHITE_DYE, 1)).toList();
                case PATH_PREFIX + "poppy", PATH_PREFIX + "dandelion", PATH_PREFIX + "cornflower", PATH_PREFIX + "blue_orchid" ->
                        List.of(ItemStack.EMPTY, inputs.getFirst().copyWithCount(1), ItemStack.EMPTY,
                                s(Items.GREEN_DYE, 1), s(Items.STICK, 1), s(Items.GREEN_DYE, 1),
                                s(Items.GREEN_DYE, 1), s(Items.STICK, 1), s(Items.GREEN_DYE, 1));
                case PATH_PREFIX + "rose_bush" -> List.of(s(Items.POPPY, 1), s(Items.POPPY, 1), ItemStack.EMPTY,
                        s(Items.POPPY, 1), s(Items.POPPY, 1));
                default -> inputs.stream().map(ItemStack::copy).toList();
            };
        }
        private static List<ItemStack> ring(Item center, Item surround) {
            var grid = new ArrayList<ItemStack>(9);
            for (int i = 0; i < 9; i++) grid.add(s(i == 4 ? center : surround, 1));
            return List.copyOf(grid);
        }
        public NativeRecipes.Entry nativeEntry() {
            return new NativeRecipes.Entry(id, this,
                    inputs.stream().map(s -> new NativeRecipes.Need(stack -> custom ? ItemStack.isSameItemSameComponents(s, stack) : stack.is(s.getItem())
                            && (!s.has(DataComponents.POTION_CONTENTS) || java.util.Objects.equals(
                                    s.get(DataComponents.POTION_CONTENTS), stack.get(DataComponents.POTION_CONTENTS))), s.getCount())).toList(),
                    f -> FluidStack.isSameFluidSameComponents(f, fluidInput), fluidInput.getAmount(),
                    output.isEmpty() ? List.of() : List.of(output.copy()), fluidOutput.copy(), energy, 0, null);
        }
    }
    private static final class Catalog {
        private static final List<Entry> ALL = create();
    }
    public static List<Entry> all() { return Catalog.ALL; }

    public static ResourceLocation legacyNetworkPowerRecipe(List<ItemStack> products, List<ItemStack> reserved, double total, boolean boosted) {
        if (products.size() != 1 || reserved.isEmpty()) return null;
        var product = products.getFirst();
        var item = BuiltInRegistries.ITEM.getKey(product.getItem());
        if (!item.getNamespace().equals("ae2lt") || !item.getPath().equals(FLOATING_MATTER) && !item.getPath().equals(FIRMAMENT_DUST)) return null;
        int unit = boosted ? 96 : 64;
        if (product.getCount() <= 0 || product.getCount() % unit != 0) return null;
        int copies = product.getCount() / unit;
        for (var entry : all()) {
            if (!entry.directNetworkPower() || !product.is(entry.output.getItem()) || total != entry.energy() * copies) continue;
            var used = entry.nativeEntry().match(reserved, FluidStack.EMPTY, copies);
            if (used != null && java.util.stream.IntStream.range(0, used.length).allMatch(i -> used[i] == reserved.get(i).getCount())) return entry.id();
        }
        return null;
    }
    public static List<Entry> available(FakeTier tier) { return all().stream().filter(r -> tier.supports(r.tier())).toList(); }
    public static List<Entry> available(Level level, FakeTier tier) {
        var catalog = MachineProcessingRecipes.forMachine(level, tier.id);
        if (catalog.additions().isEmpty() && catalog.disabled().isEmpty()) return available(tier);
        List<Entry> entries = new ArrayList<>();
        for (var holder : catalog.additions()) {
            var custom = holder.value();
            var inputs = custom.inputs().stream().filter(stack -> stack.what() instanceof AEItemKey)
                    .map(MachineProcessingRecipe::item).toList();
            var output = custom.outputs().stream().filter(stack -> stack.what() instanceof AEItemKey)
                    .map(MachineProcessingRecipe::item).findFirst().orElse(ItemStack.EMPTY);
            entries.add(new Entry(holder.id(), tier, inputs, output, fluid(custom.inputs()), fluid(custom.outputs()),
                    custom.energy() < 0 ? ENERGY : custom.energy(), true));
        }
        available(tier).stream().filter(entry -> entry.output().isEmpty()
                ? catalog.allowsPrimary(entry.fluidOutput().isEmpty() ? null : AEFluidKey.of(entry.fluidOutput()).getId())
                : catalog.allowsPrimary(entry.output())).forEach(entries::add);
        return List.copyOf(entries);
    }
    private static FluidStack fluid(List<appeng.api.stacks.GenericStack> stacks) {
        return stacks.stream().filter(stack -> stack.what() instanceof AEFluidKey)
                .map(stack -> ((AEFluidKey) stack.what()).toStack((int) stack.amount())).findFirst().orElse(FluidStack.EMPTY);
    }
    public static boolean isOutput(Level level, FakeTier tier, ItemStack stack) {
        return !stack.isEmpty() && available(level, tier).stream().anyMatch(recipe ->
                ItemStack.isSameItemSameComponents(recipe.output(), stack));
    }
    public static boolean isCorrosionInput(Level level, ItemStack stack) {
        return available(level, FakeTier.REAL).stream().anyMatch(recipe -> recipe.dataFlow() > 0
                && stack.is(recipe.inputs.getFirst().getItem()));
    }
    public static List<NativeRecipes.Entry> selectedNativeEntries(Level level, FakeTier tier, ItemStack selector) {
        return select(nativeEntries(level, tier), selector);
    }
    static List<NativeRecipes.Entry> select(List<NativeRecipes.Entry> recipes, ItemStack selector) {
        var matches = recipes.stream().filter(recipe -> recipe.outputs().stream().anyMatch(output ->
                ItemStack.isSameItemSameComponents(output, selector))).toList();
        if (matches.size() <= 1) return matches;
        return matches.stream().filter(recipe -> recipe.outputs().stream().anyMatch(output ->
                output.getCount() == selector.getCount())).toList();
    }
    public static List<NativeRecipes.Entry> nativeEntries(FakeTier tier) {
        return nativeEntries(null, tier);
    }
    public static List<NativeRecipes.Entry> nativeEntries(Level level, FakeTier tier) {
        // Prefer the fuller recipe before a single-dye recipe can consume its ingredients.
        return available(level, tier).stream().sorted(java.util.Comparator
                .<Entry>comparingInt(r -> r.inputs.size()).reversed()
                .thenComparing(java.util.Comparator.<Entry>comparingInt(
                        r -> r.inputs.stream().mapToInt(ItemStack::getCount).sum()).reversed()))
                .map(Entry::nativeEntry).toList();
    }
    private static ItemStack s(Item item, int count) { return new ItemStack(item, count); }
    private static ItemStack ponder() {
        return InstrumentItem.create(Items.GOAT_HORN, BuiltInRegistries.INSTRUMENT.getHolderOrThrow(Instruments.PONDER_GOAT_HORN));
    }
    private static ItemStack water() { return PotionContents.createItemStack(Items.POTION, Potions.WATER); }
    private static void add(List<Entry> list, FakeTier tier, String path, ItemStack output, ItemStack... inputs) {
        list.add(new Entry(ResourceLocation.fromNamespaceAndPath("ae2mm", PATH_PREFIX + path), tier, List.of(inputs), output));
    }

    private static void addFlower(List<Entry> recipes, String path, Item flower, Item dye) {
        add(recipes, FakeTier.FLAWED, path, s(flower, 1), s(dye, 1), s(Items.GREEN_DYE, 4), s(Items.STICK, 2));
    }

    private static void addIce(List<Entry> recipes, FakeTier tier, String path, Item output, Item glass) {
        recipes.add(new Entry(ResourceLocation.fromNamespaceAndPath("ae2mm", PATH_PREFIX + path), tier,
                List.of(s(glass, 8), s(Items.SNOW_BLOCK, 1)), s(output, 8), new FluidStack(Fluids.WATER, 1000), FluidStack.EMPTY));
    }
    private static List<Entry> create() {
        var certusId = ResourceLocation.parse("ae2:certus_quartz_crystal");
        if (!BuiltInRegistries.ITEM.containsKey(certusId)) throw new IllegalStateException("Missing required AE2 certus crystal");
        var certus = BuiltInRegistries.ITEM.get(certusId);
        var result = new ArrayList<Entry>();
        add(result, FakeTier.FLAWED, "clay_from_1", s(Items.CLAY, 8), s(Items.DIRT, 8), s(Items.SUGAR, 1));
        add(result, FakeTier.FLAWED, "clay_from_2", s(Items.CLAY, 64), s(Items.DIRT, 64), s(Items.SLIME_BALL, 1));
        add(result, FakeTier.FLAWED, "gravel_from_3", s(Items.GRAVEL, 64), s(Items.COBBLESTONE, 64), s(Items.GRAY_DYE, 8));
        add(result, FakeTier.FLAWED, "sand_from_4", s(Items.SAND, 64), s(Items.GRAVEL, 64), s(Items.YELLOW_DYE, 8));
        add(result, FakeTier.FLAWED, "dirt_from_5", s(Items.DIRT, 64), s(Items.GRAVEL, 64), s(Items.BROWN_DYE, 8));
        add(result, FakeTier.FLAWED, "slime_ball_from_6", s(Items.SLIME_BALL, 16), s(Items.CLAY_BALL, 64), s(Items.LIME_DYE, 8));
        add(result, FakeTier.FLAWED, "coal_from_7", s(Items.COAL, 8), s(Items.FLINT, 8), s(Items.BLACK_DYE, 8));
        add(result, FakeTier.PERFECT, "emerald_from_8", s(Items.EMERALD, 1), s(Items.SLIME_BALL, 8), s(Items.LIME_DYE, 8));
        add(result, FakeTier.FLAWED, "lapis_lazuli_from_9", s(Items.LAPIS_LAZULI, 16), s(Items.BLUE_DYE, 8), s(Items.GREEN_DYE, 8));
        add(result, FakeTier.PERFECT, "diamond_from_10", s(Items.DIAMOND, 8), s(Items.COAL, 64), s(Items.LIGHT_BLUE_DYE, 8), s(Items.BLUE_DYE, 8));
        add(result, FakeTier.FLAWED, "quartz_from_11", s(Items.QUARTZ, 16), new ItemStack(certus, 8), s(Items.LIGHT_GRAY_DYE, 8));
        add(result, FakeTier.PERFECT, "amethyst_shard_from_12", s(Items.AMETHYST_SHARD, 1), s(Items.STICK, 8), s(Items.PURPLE_DYE, 8));
        add(result, FakeTier.PERFECT, "turtle_scute_from_13", s(Items.TURTLE_SCUTE, 1), s(Items.LIME_DYE, 8));
        add(result, FakeTier.PERFECT, "armadillo_scute_from_14", s(Items.ARMADILLO_SCUTE, 1), s(Items.BROWN_DYE, 8));
        add(result, FakeTier.FLAWED, "prismarine_shard_from_15", s(Items.PRISMARINE_SHARD, 8), s(Items.FLINT, 8), s(Items.GLOW_INK_SAC, 8));
        add(result, FakeTier.FLAWED, "glow_ink_sac_from_16", s(Items.GLOW_INK_SAC, 8), s(Items.INK_SAC, 8), s(Items.GLOWSTONE_DUST, 1));
        add(result, FakeTier.FLAWED, "ink_sac_from_17", s(Items.INK_SAC, 8), s(Items.LEATHER, 1), s(Items.BLACK_DYE, 8));
        add(result, FakeTier.FLAWED, "prismarine_crystals_from_18", s(Items.PRISMARINE_CRYSTALS, 8), s(Items.NETHER_WART, 8), s(Items.GLOW_INK_SAC, 8));
        add(result, FakeTier.FLAWED, "iron_ingot_from_19", s(Items.IRON_INGOT, 8), s(Items.BRICK, 8), s(Items.WHITE_DYE, 8));
        add(result, FakeTier.FLAWED, "copper_ingot_from_20", s(Items.COPPER_INGOT, 8), s(Items.BRICK, 8), s(Items.BROWN_DYE, 8));
        add(result, FakeTier.FLAWED, "gold_ingot_from_21", s(Items.GOLD_INGOT, 8), s(Items.BRICK, 8), s(Items.YELLOW_DYE, 8));
        add(result, FakeTier.PERFECT, "netherite_scrap_from_22", s(Items.NETHERITE_SCRAP, 1), s(Items.FIRE_CHARGE, 1), s(Items.BROWN_DYE, 1), s(Items.NETHER_BRICK, 1));
        add(result, FakeTier.PERFECT, "netherite_ingot_from_23", s(Items.NETHERITE_INGOT, 1), s(Items.IRON_INGOT, 64), s(Items.BLACK_DYE, 64));
        add(result, FakeTier.PERFECT, "nautilus_shell_from_24", s(Items.NAUTILUS_SHELL, 1), s(Items.CHEST, 8), s(Items.PUFFERFISH, 1));
        add(result, FakeTier.PERFECT, "heart_of_the_sea_from_25", s(Items.HEART_OF_THE_SEA, 1), s(Items.CHEST, 8), s(Items.GLOW_INK_SAC, 1));
        add(result, FakeTier.FLAWED, "blaze_rod_from_26", s(Items.BLAZE_ROD, 1), s(Items.STICK, 8), s(Items.ORANGE_DYE, 8));
        add(result, FakeTier.PERFECT, "breeze_rod_from_27", s(Items.BREEZE_ROD, 1), s(Items.STICK, 8), s(Items.LIGHT_BLUE_DYE, 8));
        add(result, FakeTier.PERFECT, "heavy_core_from_28", s(Items.HEAVY_CORE, 1), s(Items.IRON_BLOCK, 512), s(Items.GRAY_DYE, 64));
        add(result, FakeTier.PERFECT, "nether_star_from_29", s(Items.NETHER_STAR, 1), s(Items.PRISMARINE_SHARD, 64), s(Items.WHITE_DYE, 512));
        add(result, FakeTier.PERFECT, "shulker_shell_from_30", s(Items.SHULKER_SHELL, 8), s(Items.CHEST, 8), s(Items.PURPLE_DYE, 8));
        add(result, FakeTier.PERFECT, "echo_shard_from_31", s(Items.ECHO_SHARD, 1), s(Items.AMETHYST_SHARD, 1), s(Items.BLACK_DYE, 8));
        add(result, FakeTier.PERFECT, "ponder_from_32", ponder(), s(Items.BONE, 8), s(Items.BLACK_DYE, 8));
        add(result, FakeTier.FLAWED, "leather_from_33", s(Items.LEATHER, 1), s(Items.BROWN_DYE, 1), s(Items.PAPER, 1));
        add(result, FakeTier.PERFECT, "phantom_membrane_from_34", s(Items.PHANTOM_MEMBRANE, 1), s(Items.LEATHER, 1), s(Items.LIGHT_GRAY_DYE, 1));
        add(result, FakeTier.PERFECT, "netherite_upgrade_smithing_template_from_35", s(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1), s(Items.NETHERRACK, 1), s(Items.DIAMOND, 1), s(Items.LIGHT_BLUE_STAINED_GLASS_PANE, 1), s(Items.NETHERITE_INGOT, 1));
        add(result, FakeTier.FLAWED, "rabbit_foot", s(Items.RABBIT_FOOT, 16), s(Items.RABBIT_HIDE, 8), s(Items.LEATHER_BOOTS, 1));
        add(result, FakeTier.PERFECT, "bedrock", s(Items.BEDROCK, 1), s(Items.DEEPSLATE, 512), s(Items.STONE, 4096));
        add(result, FakeTier.PERFECT, "ghast_tear", s(Items.GHAST_TEAR, 8), s(Items.NETHER_WART, 8), s(Items.SUGAR, 8));
        add(result, FakeTier.PERFECT, "dragon_breath", s(Items.DRAGON_BREATH, 1), water(), s(Items.GLOW_INK_SAC, 8));
        add(result, FakeTier.REAL, "dragon_egg", s(Items.DRAGON_EGG, 1), s(Items.EGG, 1), s(Items.BLACK_DYE, 8));
        add(result, FakeTier.REAL, "end_portal_frame", s(Items.END_PORTAL_FRAME, 1), s(Items.ENDER_EYE, 1), s(Items.END_STONE, 1), s(Items.ENCHANTING_TABLE, 1));
        add(result, FakeTier.REAL, "reinforced_deepslate", s(Items.REINFORCED_DEEPSLATE, 1), s(Items.BEDROCK, 1), s(Items.BONE_BLOCK, 1), s(Items.DEEPSLATE, 1));
        add(result, FakeTier.REAL, "elytra", s(Items.ELYTRA, 1), s(Items.PHANTOM_MEMBRANE, 2), s(Items.STICK, 1));
        add(result, FakeTier.REAL, "dragon_head", s(Items.DRAGON_HEAD, 1), s(Items.DRAGON_EGG, 1), s(Items.BLACK_DYE, 1), s(Items.BONE_BLOCK, 1));
        add(result, FakeTier.REAL, "creeper_head", s(Items.CREEPER_HEAD, 1), s(Items.TURTLE_HELMET, 1), s(Items.GUNPOWDER, 8));
        add(result, FakeTier.REAL, "skeleton_skull", s(Items.SKELETON_SKULL, 1), s(Items.IRON_HELMET, 1), s(Items.BONE, 8));
        add(result, FakeTier.REAL, "zombie_head", s(Items.ZOMBIE_HEAD, 1), s(Items.TURTLE_HELMET, 1), s(Items.ROTTEN_FLESH, 8));
        add(result, FakeTier.REAL, "piglin_head", s(Items.PIGLIN_HEAD, 1),
                s(Items.LEATHER, 6), s(Items.PORKCHOP, 2), s(Items.SKELETON_SKULL, 1));
        if (ModList.get() != null && ModList.get().isLoaded("enderio")) {
            var endermanHead = optionalItem("enderio:enderman_head");
            if (endermanHead != Items.AIR) add(result, FakeTier.REAL, "enderman_head", s(endermanHead, 1),
                    s(Items.BLACK_DYE, 5), s(Items.ENDER_PEARL, 2), s(Items.SKELETON_SKULL, 1));
        }
        result.add(new Entry(ResourceLocation.parse("ae2mm:fake/lava"), FakeTier.FLAWED,
                List.of(s(Items.ORANGE_DYE, 1)), ItemStack.EMPTY,
                new FluidStack(Fluids.WATER, 1000), new FluidStack(Fluids.LAVA, 1000)));
        add(result, FakeTier.FLAWED, "obsidian", s(Items.OBSIDIAN, 1), s(Items.COBBLESTONE, 1), s(Items.BLACK_DYE, 1));
        add(result, FakeTier.FLAWED, "ochre_froglight", s(Items.OCHRE_FROGLIGHT, 1), s(Items.SEA_LANTERN, 1), s(Items.YELLOW_DYE, 1));
        add(result, FakeTier.FLAWED, "verdant_froglight", s(Items.VERDANT_FROGLIGHT, 1), s(Items.SEA_LANTERN, 1), s(Items.LIME_DYE, 1));
        add(result, FakeTier.FLAWED, "pearlescent_froglight", s(Items.PEARLESCENT_FROGLIGHT, 1), s(Items.SEA_LANTERN, 1), s(Items.PINK_DYE, 1));
        add(result, FakeTier.PERFECT, "crying_obsidian", s(Items.CRYING_OBSIDIAN, 1),
                s(Items.OBSIDIAN, 1), s(Items.PURPLE_DYE, 1), s(Items.GHAST_TEAR, 1));
        var matterBall = item("ae2:matter_ball");
        var singularity = item("ae2:singularity");
        var fluixPearl = item("ae2:fluix_pearl");
        add(result, FakeTier.FLAWED, "matter_ball_nugget", s(matterBall, 1), s(Items.IRON_NUGGET, 1), s(Items.WHITE_DYE, 8));
        add(result, FakeTier.PERFECT, "matter_ball_ingot", s(matterBall, 8), s(Items.IRON_INGOT, 1), s(Items.WHITE_DYE, 8));
        add(result, FakeTier.REAL, "matter_ball_block", s(matterBall, 64), s(Items.IRON_BLOCK, 1), s(Items.WHITE_DYE, 8));
        add(result, FakeTier.PERFECT, "singularity", s(singularity, 8), s(matterBall, 8), s(fluixPearl, 1));
        add(result, FakeTier.FLAWED, "bee_nest", s(Items.BEE_NEST, 1), s(Items.HONEYCOMB_BLOCK, 1), s(Items.OAK_LOG, 1));
        add(result, FakeTier.FLAWED, "cobbled_deepslate", s(Items.COBBLED_DEEPSLATE, 1), s(Items.COBBLESTONE, 1), s(Items.FLINT, 1));
        add(result, FakeTier.FLAWED, "basalt", s(Items.BASALT, 1), s(Items.DEEPSLATE, 1), s(Items.FLINT, 1));
        add(result, FakeTier.FLAWED, "red_sand", s(Items.RED_SAND, 8), s(Items.SAND, 8), s(Items.RED_DYE, 1));
        add(result, FakeTier.FLAWED, "tuff", s(Items.TUFF, 8), s(Items.GRAVEL, 8), s(Items.GRAY_DYE, 1));
        add(result, FakeTier.FLAWED, "dripstone_block", s(Items.DRIPSTONE_BLOCK, 8), s(Items.STONE, 8), s(Items.BROWN_DYE, 1));
        add(result, FakeTier.FLAWED, "granite", s(Items.GRANITE, 8), s(Items.GRAVEL, 8), s(Items.BROWN_DYE, 1));
        add(result, FakeTier.FLAWED, "diorite", s(Items.DIORITE, 8), s(Items.GRAVEL, 8), s(Items.WHITE_DYE, 1));
        add(result, FakeTier.FLAWED, "andesite", s(Items.ANDESITE, 16), s(Items.STONE, 8), s(Items.GRAVEL, 8));
        add(result, FakeTier.FLAWED, "calcite", s(Items.CALCITE, 8), s(Items.DIORITE, 8), s(Items.QUARTZ, 1));
        add(result, FakeTier.FLAWED, "blackstone", s(Items.BLACKSTONE, 8), s(Items.COBBLED_DEEPSLATE, 8), s(Items.BLACK_DYE, 1));
        addIce(result, FakeTier.FLAWED, "ice", Items.ICE, Items.CYAN_STAINED_GLASS);
        add(result, FakeTier.FLAWED, "acacia_log", s(Items.ACACIA_LOG, 8), s(Items.OAK_LOG, 8), s(Items.BRICK, 1));
        add(result, FakeTier.FLAWED, "honeycomb", s(Items.HONEYCOMB, 8), s(Items.SUGAR, 8), s(Items.ORANGE_DYE, 1));
        add(result, FakeTier.FLAWED, "cobweb", s(Items.COBWEB, 1), s(Items.STICK, 5), s(Items.WHITE_DYE, 4));
        addFlower(result, "poppy", Items.POPPY, Items.RED_DYE);
        add(result, FakeTier.FLAWED, "rose_bush", s(Items.ROSE_BUSH, 1), s(Items.POPPY, 4));
        add(result, FakeTier.FLAWED, "brown_mushroom_block", s(Items.BROWN_MUSHROOM_BLOCK, 1), s(Items.BROWN_MUSHROOM, 4));
        add(result, FakeTier.FLAWED, "shroomlight", s(Items.SHROOMLIGHT, 1), s(Items.BROWN_MUSHROOM_BLOCK, 1), s(Items.GLOWSTONE, 1));
        addFlower(result, "dandelion", Items.DANDELION, Items.YELLOW_DYE);
        addFlower(result, "cornflower", Items.CORNFLOWER, Items.BLUE_DYE);
        addFlower(result, "blue_orchid", Items.BLUE_ORCHID, Items.LIGHT_BLUE_DYE);
        addIce(result, FakeTier.PERFECT, "packed_ice", Items.PACKED_ICE, Items.LIGHT_BLUE_STAINED_GLASS);
        add(result, FakeTier.PERFECT, "wither_rose", s(Items.WITHER_ROSE, 1), s(Items.POPPY, 1), s(Items.BLACK_DYE, 1));
        addIce(result, FakeTier.REAL, "blue_ice", Items.BLUE_ICE, Items.BLUE_STAINED_GLASS);
        addLightningTechProduct(result, FLOATING_MATTER, 1_000_000_000L, s(Items.PHANTOM_MEMBRANE, 64), s(Items.SHEARS, 1));
        addLightningTechProduct(result, FIRMAMENT_DUST, 1_000_000L, s(Items.GLOWSTONE_DUST, 64), s(Items.FEATHER, 64));
        addMeteorite(result, FakeTier.FLAWED, 0, "entro_crystal", "1k", 8);
        addMeteorite(result, FakeTier.PERFECT, 1, "entro_block", "64k", 16);
        addMeteorite(result, FakeTier.REAL, 2, "entro_ingot", "256k", 64);
        var meteorite = optionalItem("data_energistics:data_meteorite_2");
        var corrosion = FakeDataFlow.CORROSION_FLUID;
        if (meteorite != Items.AIR && BuiltInRegistries.FLUID.containsKey(corrosion) && FakeDataFlow.key() != null) {
            result.add(new Entry(FakeDataFlow.RECIPE, FakeTier.REAL, List.of(s(meteorite, 1)), ItemStack.EMPTY,
                    new FluidStack(Fluids.WATER, 1000), new FluidStack(BuiltInRegistries.FLUID.get(corrosion), 1000)));
        }
        return List.copyOf(result);
    }
    private static void addLightningTechProduct(List<Entry> recipes, String path, long energyFe, ItemStack... inputs) {
        Item output = optionalItem("ae2lt:" + path);
        if (output != Items.AIR) recipes.add(new Entry(ResourceLocation.fromNamespaceAndPath("ae2mm", PATH_PREFIX + path),
                FakeTier.REAL, List.of(inputs), s(output, 64), FluidStack.EMPTY, FluidStack.EMPTY,
                PowerUnit.FE.convertTo(PowerUnit.AE, energyFe), false));
    }
    private static void addMeteorite(List<Entry> recipes, FakeTier tier, int grade, String entro, String component, int count) {
        String path = "data_meteorite_" + grade;
        Item output = optionalItem("data_energistics:" + path);
        Item material = optionalItem("extendedae:" + entro);
        if (output != Items.AIR && material != Items.AIR) {
            add(recipes, tier, path, s(output, count), s(material, 4), s(item("ae2:cell_component_" + component), 4),
                    s(item("ae2:sky_stone_block"), count));
        }
    }
    private static Item optionalItem(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); }
    private static Item item(String id) {
        var key = ResourceLocation.parse(id);
        if (!BuiltInRegistries.ITEM.containsKey(key)) throw new IllegalStateException("Missing required item " + id);
        return BuiltInRegistries.ITEM.get(key);
    }
    private FakeRecipes() {}
}
