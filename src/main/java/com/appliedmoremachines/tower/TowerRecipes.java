package com.appliedmoremachines.tower;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.*;
import appeng.crafting.pattern.AEProcessingPattern;
import com.appliedmoremachines.AppliedMoreMachines;
import com.appliedmoremachines.factory.FactoryAmounts;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

public final class TowerRecipes {
    private static final String API = "blusunrize.immersiveengineering.api.crafting.";
    private static final List<String> TYPES = List.of("SawmillRecipe", "ArcFurnaceRecipe", "CrusherRecipe",
            "SqueezerRecipe", "BottlingMachineRecipe", "MixerRecipe", "FermenterRecipe", "MetalPressRecipe",
            "BlueprintCraftingRecipe", "RefineryRecipe", "CokeOvenRecipe");
    private static final Map<RecipeManager, Catalog> CACHE = new WeakHashMap<>();
    private record Catalog(int ieGeneration, Object recipes, List<Entry> entries) {}
    public record Input(long count, Predicate<AEKey> accepts, List<GenericStack> examples, boolean returned) {}
    public record Entry(ResourceLocation id, List<Input> inputs, List<GenericStack> products) {}
    public record Match(Entry entry, Map<AEKey, Long> inputs, Map<AEKey, Long> outputs) {}

    private TowerRecipes() {}

    public static List<Entry> entries(Level level) {
        if (level == null || ModList.get() == null || !ModList.get().isLoaded("immersiveengineering")) return List.of();
        var manager = level.getRecipeManager();
        if (manager == null) return List.of();
        synchronized (CACHE) {
            try {
                int generation = (int) Class.forName(API + "cache.CachedRecipeList").getMethod("getReloadCount").invoke(null);
                var current = CACHE.get(manager);
                var recipes = manager.getRecipes();
                if (current != null && current.ieGeneration() == generation && current.recipes() == recipes) return current.entries();
                var next = new ArrayList<Entry>();
                for (String type : TYPES) {
                    try {
                        var recipeClass = Class.forName(API + type);
                        Object cache = recipeClass.getField(type.equals("MetalPressRecipe") ? "STANDARD_RECIPES" : "RECIPES").get(null);
                        List<?> holders = (List<?>) cache.getClass().getMethod("getRecipes", Level.class).invoke(cache, level);
                        for (Object value : holders) {
                            var holder = (RecipeHolder<?>) value;
                            try {
                                var entry = adapt(type, holder);
                                if (entry != null) next.add(entry);
                            } catch (ReflectiveOperationException | RuntimeException ex) {
                                AppliedMoreMachines.LOGGER.warn("Skipping unsupported Immersive Tower recipe {}", holder.id(), ex);
                            }
                        }
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                        AppliedMoreMachines.LOGGER.warn("Cannot read Immersive Tower recipe category {}", type, ex);
                    }
                }
                addPacking(level,next);
                var result = next.stream().sorted(Comparator.comparing(e -> e.id().toString())).toList();
                CACHE.put(manager, new Catalog(generation, recipes, result));
                return result;
            } catch (ReflectiveOperationException | LinkageError ex) {
                return List.of();
            }
        }
    }

    private static void addPacking(Level level, List<Entry> entries) {
        var registry=net.minecraft.core.registries.BuiltInRegistries.ITEM;
        try {
            var press=Class.forName(API+"MetalPressRecipe").getMethod("findRecipe",ItemStack.class,ItemStack.class,Level.class);
            var seen=new HashSet<ResourceLocation>();
            entries.forEach(entry->seen.add(entry.id()));
            for (var holder:level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
                var crafting=holder.value();
                if (crafting.isSpecial()) continue;
                var ingredients=crafting.getIngredients().stream().filter(i->!i.isEmpty()).toList();
                int amount=ingredients.size();
                String kind=switch(amount) { case 1->"unpacking"; case 4->"packing_4"; case 9->"packing_9"; default->""; };
                if (kind.isEmpty()) continue;
                var mold=registry.getOptional(ResourceLocation.parse("immersiveengineering:mold_"+kind)).orElse(null);
                if (mold==null) continue;
                for (var example:ingredients.getFirst().getItems()) {
                    if (example.isEmpty() || ingredients.stream().anyMatch(i->!i.test(example))) continue;
                    Object found=press.invoke(null,example.copyWithCount(amount),new ItemStack(mold),level);
                    if (found instanceof RecipeHolder<?> recipe && seen.add(recipe.id())) {
                        var entry=adapt("MetalPressRecipe",recipe);
                        if (entry!=null) entries.add(entry);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            AppliedMoreMachines.LOGGER.warn("Cannot enumerate dynamic Immersive Tower packing recipes",ex);
        }
    }

    static Entry adapt(String type, RecipeHolder<?> holder) throws ReflectiveOperationException {
        var recipe = holder.value();
        if (holder.id().getPath().contains("potion")) return null;
        if (type.equals("ArcFurnaceRecipe")) {
            for (Class<?> kind = recipe.getClass(); kind != null; kind = kind.getSuperclass()) {
                if (kind.getName().equals(API + "ArcRecyclingRecipe")) return null;
            }
            if ("Recycling".equalsIgnoreCase((String) field(recipe, "specialRecipeType"))) return null;
        }
        var inputs = new ArrayList<Input>();
        var products = new ArrayList<GenericStack>();
        if (type.equals("CokeOvenRecipe")) {
            var ingredient = field(recipe, "input");
            itemInput(inputs, (Ingredient) call(ingredient, "getBaseIngredient"), (int) call(ingredient, "getCount"), false);
            products.addAll(outputs(field(recipe, "output")));
            int creosote = (int) field(recipe, "creosoteOutput");
            if (creosote > 0) {
                var fluid = net.minecraft.core.registries.BuiltInRegistries.FLUID.getOptional(
                        ResourceLocation.parse("immersiveengineering:creosote")).orElse(null);
                if (fluid == null) return null;
                products.add(new GenericStack(AEFluidKey.of(fluid), creosote));
            }
            return entry(holder.id(), inputs, products);
        }
        for (Object ingredient : list(call(recipe, "getItemInputs"))) {
            if (ingredient == null) continue;
            itemInput(inputs, (Ingredient)call(ingredient, "getBaseIngredient"), (int)call(ingredient, "getCount"), false);
        }
        for (Object ingredient : list(call(recipe, "getFluidInputs"))) if (ingredient instanceof SizedFluidIngredient fluid) {
            var examples = Arrays.stream(fluid.getFluids()).filter(s -> !s.isEmpty())
                    .map(s -> new GenericStack(AEFluidKey.of(s),fluid.amount())).toList();
            inputs.add(new Input(fluid.amount(), k -> k instanceof AEFluidKey key && fluid.test(key.toStack(fluid.amount())), examples, false));
        }
        switch (type) {
            case "SawmillRecipe" -> {
                if (inputs.isEmpty()) itemInput(inputs, (Ingredient)field(recipe,"input"),1,false);
                products.addAll(outputs(field(recipe,"output")));
                products.addAll(outputs(field(recipe,"secondaryStripping")));
                products.addAll(outputs(field(recipe,"secondaryOutputs")));
            }
            case "ArcFurnaceRecipe" -> {
                products.addAll(outputs(call(recipe,"getBaseOutputs")));
                products.addAll(outputs(field(recipe,"slag")));
                addChance(products, (List<?>)field(recipe,"secondaryOutputs"));
            }
            case "CrusherRecipe" -> {
                if (inputs.isEmpty()) itemInput(inputs, (Ingredient)field(recipe,"input"),1,false);
                products.addAll(outputs(field(recipe,"output")));
                addChance(products, (List<?>)field(recipe,"secondaryOutputs"));
            }
            default -> products.addAll(outputs(call(recipe,"getItemOutputs")));
        }
        products.addAll(outputs(call(recipe,"getFluidOutputs")));
        if (type.equals("MetalPressRecipe")) {
            var mold = (Item) field(recipe,"mold");
            itemInput(inputs, Ingredient.of(mold), 1, true);
        }
        if (type.equals("RefineryRecipe")) {
            var catalyst = (Ingredient)field(recipe,"catalyst");
            if (!catalyst.isEmpty()) itemInput(inputs, catalyst, 1,true);
        }
        if (type.equals("BlueprintCraftingRecipe")) {
            var print = (ItemStack)recipe.getClass().getMethod("getTypedBlueprint", String.class)
                    .invoke(null, field(recipe,"blueprintCategory"));
            var key = AEItemKey.of(print);
            if (key == null) return null;
            var blueprintType=(java.util.function.Supplier<?>)Class.forName("blusunrize.immersiveengineering.api.IEApiDataComponents")
                    .getField("BLUEPRINT_TYPE").get(null);
            var component=(net.minecraft.core.component.DataComponentType<?>)blueprintType.get();
            var category=print.get(component);
            inputs.add(new Input(1, k -> k instanceof AEItemKey item && item.is(print.getItem())
                    && Objects.equals(category,item.toStack().get(component)),List.of(new GenericStack(key,1)),true));
        }
        return entry(holder.id(), inputs, products);
    }

    private static Entry entry(ResourceLocation id, List<Input> inputs, List<GenericStack> products) {
        if (inputs.isEmpty() || inputs.size() > 64 || products.isEmpty()
                || inputs.stream().anyMatch(i -> i.count() <= 0 || i.examples().isEmpty() || i.examples().stream().anyMatch(s -> potion(s.what())))
                || products.stream().anyMatch(s -> potion(s.what()))) return null;
        return new Entry(id, List.copyOf(inputs), List.copyOf(products));
    }

    private static boolean potion(AEKey key) {
        if (key instanceof AEItemKey item) {
            var stack = item.toStack();
            return stack.has(DataComponents.POTION_CONTENTS) || stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION)
                    || stack.is(Items.LINGERING_POTION) || stack.is(Items.TIPPED_ARROW);
        }
        return key.getId().getPath().contains("potion");
    }

    private static void addChance(List<GenericStack> products,List<?> chances) throws ReflectiveOperationException {
        for (Object chance : chances) products.addAll(outputs(call(chance,"stack")));
    }

    private static void itemInput(List<Input> inputs, Ingredient ingredient,int count,boolean returned) {
        var examples = Arrays.stream(ingredient.getItems()).filter(s -> !s.isEmpty())
                .map(s -> new GenericStack(AEItemKey.of(s),count)).toList();
        inputs.add(new Input(count,k -> k instanceof AEItemKey item && ingredient.test(item.toStack()),examples,returned));
    }

    private static List<?> list(Object value) { return value instanceof List<?> list ? list : List.of(); }

    private static Object field(Object o,String name) throws ReflectiveOperationException { return o.getClass().getField(name).get(o); }
    private static Object call(Object o,String name) throws ReflectiveOperationException { return o.getClass().getMethod(name).invoke(o); }
    private static List<GenericStack> outputs(Object value) throws ReflectiveOperationException {
        if (value == null) return List.of();
        if (value instanceof ItemStack stack) return stack.isEmpty() ? List.of() : List.of(new GenericStack(AEItemKey.of(stack),stack.getCount()));
        if (value instanceof FluidStack stack) return stack.isEmpty() ? List.of() : List.of(new GenericStack(AEFluidKey.of(stack), stack.getAmount()));
        if (value instanceof List<?> list) {
            var result = new ArrayList<GenericStack>();
            for (var element : list) result.addAll(outputs(element));
            return result;
        }
        return outputs(call(value,"get"));
    }

    static Match match(List<Entry> catalog, IPatternDetails details) {
        if (catalog.isEmpty() || !(details instanceof AEProcessingPattern pattern)) return null;
        try {
            var sent = FactoryAmounts.of(pattern.getSparseInputs());
            var declared = FactoryAmounts.of(pattern.getOutputs());
            if (sent.size() > 64 || sent.isEmpty() || declared.isEmpty() || sent.keySet().stream().anyMatch(TowerRecipes::potion)) return null;
            for (var entry : catalog) {
                var match = matchEntry(entry,sent,declared);
                if (match != null) return match;
            }
        } catch (ArithmeticException | IllegalArgumentException ex) { return null; }
        return null;
    }

    static Match matchEntry(Entry entry, Map<AEKey,Long> sent, Map<AEKey,Long> declared) {
        var keys = List.copyOf(sent.keySet());
        long demand = entry.inputs().stream().mapToLong(Input::count).sum();
        long have = 0;
        for (var key : keys) have = Math.addExact(have,sent.get(key));
        if (have != demand) return null;
        var products = FactoryAmounts.of(entry.products());
        if (products.isEmpty() || products.entrySet().stream().anyMatch(e -> declared.getOrDefault(e.getKey(),0L) < e.getValue())) return null;
        var inputs = entry.inputs();
        int n=keys.size(), m=inputs.size(), source=n+m, sink=source+1;
        long[][] graph = new long[sink+1][sink+1];
        for (int k=0;k<n;k++) graph[source][k]=sent.get(keys.get(k));
        for (int i=0;i<m;i++) {
            var input=inputs.get(i);
            graph[n+i][sink]=input.count();
            for (int k=0;k<n;k++) if (input.accepts().test(keys.get(k))) graph[k][n+i]=input.count();
        }
        if (flow(graph, source, sink) != demand) return null;
        var actual = new LinkedHashMap<>(products);
        for (int i=0;i<m;i++) for (int k=0;k<n;k++) {
            long quantity=graph[n+i][k];
            if (quantity == 0) continue;
            var key=keys.get(k);
            if (inputs.get(i).returned()) actual.merge(key,quantity,Math::addExact);
            else if (key instanceof AEItemKey item) {
                var rem=item.toStack().getCraftingRemainingItem();
                if (!rem.isEmpty()) actual.merge(AEItemKey.of(rem),Math.multiplyExact(quantity,rem.getCount()),Math::addExact);
            }
        }
        for (var product : declared.entrySet()) if (product.getValue() > actual.getOrDefault(product.getKey(),0L)) return null;
        return new Match(entry,Map.copyOf(sent),Map.copyOf(actual));
    }

    private static long flow(long[][] graph,int source,int sink) {
        long total=0;
        var parents=new int[graph.length];
        for (;;) {
            Arrays.fill(parents,-1);
            parents[source]=source;
            var queue=new ArrayDeque<Integer>();
            queue.add(source);
            while (!queue.isEmpty() && parents[sink] == -1) {
                int a=queue.removeFirst();
                for (int b=0;b<graph.length;b++) if (parents[b] == -1 && graph[a][b] > 0) {
                    parents[b]=a; queue.addLast(b);
                }
            }
            if (parents[sink] == -1) return total;
            long move=Long.MAX_VALUE;
            for (int a=sink;a!=source;a=parents[a]) move=Math.min(move,graph[parents[a]][a]);
            for (int a=sink;a!=source;a=parents[a]) { graph[parents[a]][a]-=move; graph[a][parents[a]]+=move; }
            total+=move;
        }
    }
}
