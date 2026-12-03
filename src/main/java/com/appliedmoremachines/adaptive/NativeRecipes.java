package com.appliedmoremachines.adaptive;

import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/** Optional mods stay behind a reflection boundary; predicates remain the native objects. */
public final class NativeRecipes {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Set<String> REPORTED = new HashSet<>();
    private static final String LT = "com.moakiee.ae2lt.machine.overloadfactory.";
    public record Need(Predicate<ItemStack> test, int amount) {}
    public record Entry(ResourceLocation id, Object nativeRecipe, List<Need> items,
            Predicate<FluidStack> fluidTest, int fluidAmount, List<ItemStack> outputs,
            FluidStack fluidOutput, double energy, int lightning, Object tier) {
        public int[] match(List<ItemStack> slots, FluidStack fluid, int copies) {
            if (copies < 1 || (long) fluidAmount * copies > fluid.getAmount() || fluidAmount > 0 && !fluidTest.test(fluid)) return null;
            if (nativeRecipe.getClass().getName().equals(SimulationRoomNative.RECIPE_CLASS))
                return SimulationRoomNative.match(nativeRecipe, slots, copies);
            if (nativeRecipe.getClass().getSimpleName().equals("OverloadProcessingRecipe")) {
                var stacks = new ArrayList<Object>();
                for (int i=0;i<slots.size();i++) if (!slots.get(i).isEmpty())
                    stacks.add(construct(LT+"recipe.OverloadProcessingRecipeInput$SlotStack", i, slots.get(i).copy()));
                Object input = construct(LT+"recipe.OverloadProcessingRecipeInput", stacks, fluid.copy());
                Optional<?> match = (Optional<?>) call(nativeRecipe, "planMatch", input, copies);
                return match.isEmpty() ? null : (int[]) call(match.get(), "inputConsumptions");
            }
            return allocate(items, slots, copies);
        }
    }
    // RecipeManager is mutable on reload: compare its immutable recipe collection identity too.
    private record Catalog(Object recipes, Map<AdaptiveKind, List<Entry>> entries) {}
    private static final Map<RecipeManager, Catalog> CACHE = new WeakHashMap<>();
    public static synchronized void invalidate() { CACHE.clear(); }
    public static synchronized List<Entry> all(Level level, AdaptiveKind kind) {
        if (kind == AdaptiveKind.NONE) return List.of();
        if (level == null && kind.isFake()) return FakeRecipes.nativeEntries(null, kind.fakeTier());
        var current = level.getRecipeManager(); var collection = current.getRecipes();
        var catalog = CACHE.get(current);
        if (catalog == null || catalog.recipes() != collection) {
            catalog = new Catalog(collection, new EnumMap<>(AdaptiveKind.class));
            CACHE.put(current, catalog);
        }
        return catalog.entries().computeIfAbsent(kind, k -> {
            if (k.isFake()) return FakeRecipes.nativeEntries(level, k.fakeTier());
            var rules = MachineProcessingRecipes.forMachine(level, "adaptive/" + k.name().toLowerCase(Locale.ROOT));
            if (k == AdaptiveKind.SIMULATION) return SimulationRoomNative.recipes(current).stream()
                    .filter(r -> rules.allows(r.id())).map(r -> priced(r, rules)).toList();
            List<Entry> result = new ArrayList<>();
            for (var holder : rules.additions()) {
                var rule = holder.value();
                var fluid = configuredFluid(rule.inputs());
                result.add(new Entry(holder.id(), rule, rule.inputs().stream().filter(s -> s.what() instanceof AEItemKey)
                        .map(s -> new Need(MachineProcessingRecipe.ingredient(s), (int)s.amount())).toList(),
                        f -> FluidStack.isSameFluidSameComponents(f, fluid), fluid.getAmount(),
                        rule.outputs().stream().filter(s -> s.what() instanceof AEItemKey).map(MachineProcessingRecipe::item).toList(),
                        configuredFluid(rule.outputs()), rule.energy() < 0 ? 4000 : rule.energy(), 0, null));
            }
            Collection<?> recipes = k == AdaptiveKind.OVERLOAD
                    ? (Collection<?>) staticCall(LT+"recipe.OverloadProcessingRecipeCatalog", "recipes", current) : collection;
            for (Object value : recipes) {
                var holder = (RecipeHolder<?>) value; Object recipe = holder.value();
                if (!rules.allows(holder.id())) continue;
                String expected = switch(k) { case CUTTER -> "CircuitCutterRecipe"; case ETCHER -> "CircuitEtcherRecipe";
                    case ASSEMBLER -> "CrystalAssemblerRecipe"; case REACTION -> "ReactionChamberRecipe"; default -> "OverloadProcessingRecipe"; };
                if (!recipe.getClass().getSimpleName().equals(expected)) continue;
                try { if (k != AdaptiveKind.OVERLOAD || !holder.value().isIncomplete()) result.add(priced(read(holder.id(), recipe, k), rules)); }
                catch (RuntimeException error) { report(holder.id().toString(), error); }
            }
            return List.copyOf(result);
        });
    }
    private static Entry priced(Entry r, MachineProcessingRecipes.Catalog rules) {
        double fee = rules.energy(r.id(), r.energy());
        return fee == r.energy() ? r : new Entry(r.id(), r.nativeRecipe(), r.items(), r.fluidTest(), r.fluidAmount(),
                r.outputs(), r.fluidOutput(), fee, r.lightning(), r.tier());
    }
    private static FluidStack configuredFluid(List<appeng.api.stacks.GenericStack> stacks) {
        return stacks.stream().filter(s -> s.what() instanceof AEFluidKey).findFirst()
                .map(s -> ((AEFluidKey)s.what()).toStack((int)s.amount())).orElse(FluidStack.EMPTY);
    }
    @SuppressWarnings("unchecked")
    private static Entry read(ResourceLocation id, Object r, AdaptiveKind kind) {
        List<Need> needs = new ArrayList<>(); Predicate<FluidStack> fluidTest = f -> true;
        int fluidAmount=0, lightning=0; Object tier=null; FluidStack fluidOutput=FluidStack.EMPTY;
        List<ItemStack> outputs; double energy;
        if (kind == AdaptiveKind.OVERLOAD) {
            for (Object n : (List<?>)call(r,"itemInputs")) needs.add(new Need((Ingredient)call(n,"ingredient"), ((Number)call(n,"count")).intValue()));
            fluidAmount=((Number)call(r,"inputFluidAmount")).intValue();
            fluidTest=f -> (boolean)call(r,"hasRequiredFluid",f,1);
            outputs=((List<ItemStack>)call(r,"itemResults")).stream().map(ItemStack::copy).toList();
            fluidOutput=((FluidStack)call(r,"fluidResult")).copy();
            energy=PowerUnit.FE.convertTo(PowerUnit.AE,((Number)call(r,"totalEnergy")).doubleValue());
            lightning=((Number)call(r,"lightningCost")).intValue(); tier=call(r,"lightningTier");
        } else if (kind == AdaptiveKind.ETCHER) {
            for (Object n : (List<?>)call(r,"required")) { var sized=(SizedIngredient)n; needs.add(new Need(sized.ingredient(),sized.count())); }
            outputs=List.of(((ItemStack)call(r,"result")).copy()); energy=((Number)call(r,"energyCost")).doubleValue();
        } else {
            List<?> ingredients = kind == AdaptiveKind.CUTTER ? List.of(call(r,"getInput")) : (List<?>)call(r,"getInputs");
            for (Object n : ingredients) if (!(boolean)call(n,"isEmpty")) needs.add(new Need((Predicate<ItemStack>)call(n,"getIngredient"),((Number)call(n,"getAmount")).intValue()));
            if (kind != AdaptiveKind.CUTTER) {
                Object f=call(r,"getFluid");
                if (f != null && !(boolean)call(f,"isEmpty")) { fluidAmount=((Number)call(f,"getAmount")).intValue(); fluidTest=(Predicate<FluidStack>)call(f,"getIngredient"); }
            }
            if (kind == AdaptiveKind.REACTION) {
                outputs=List.of(((ItemStack)call(r,"getResultItem")).copy()); fluidOutput=((FluidStack)call(r,"getResultFluid")).copy();
                energy=PowerMultiplier.CONFIG.multiply(((Number)call(r,"getEnergy")).doubleValue());
            } else {
                outputs=List.of(((ItemStack)field(r,"output")).copy());
                // Both native executors use 200 progress units, at 10 AE per unit.
                energy=PowerMultiplier.CONFIG.multiply(2000);
            }
        }
        if (needs.stream().anyMatch(n -> n.test() instanceof Ingredient ingredient && ingredient.getItems().length == 0)) throw new IllegalArgumentException("Empty required ingredient " + id);
        if (!Double.isFinite(energy) || energy < 0 || needs.stream().anyMatch(n -> n.amount()<1)) throw new IllegalArgumentException("Invalid native recipe "+id);
        return new Entry(id,r,List.copyOf(needs),fluidTest,fluidAmount,outputs,fluidOutput,energy,lightning,tier);
    }
    /** Capacitated bipartite flow: overlapping tags cannot consume the same unit twice. */
    public static int[] allocate(List<Need> needs, List<ItemStack> stacks, int copies) {
        int n=needs.size(), m=stacks.size(), sink=1+n+m, size=sink+1;
        long[][] flow=new long[size][size]; long required=0; long available=stacks.stream().mapToLong(ItemStack::getCount).sum();
        for(int i=0;i<n;i++) { long amount=(long)needs.get(i).amount()*copies; if(amount<0 || amount>available-required)return null; required+=amount; flow[0][i+1]=amount;
            for(int j=0;j<m;j++) if(needs.get(i).test().test(stacks.get(j))) flow[i+1][1+n+j]=amount; }
        for(int j=0;j<m;j++) flow[1+n+j][sink]=stacks.get(j).getCount();
        long supplied=0;
        while(supplied<required) {
            int[] parent=new int[size]; Arrays.fill(parent,-1); parent[0]=0; var queue=new ArrayDeque<Integer>(); queue.add(0);
            while(!queue.isEmpty() && parent[sink]<0) { int from=queue.remove(); for(int to=1;to<size;to++) if(parent[to]<0 && flow[from][to]>0) { parent[to]=from; queue.add(to); } }
            if(parent[sink]<0) return null;
            long amount=required-supplied; for(int p=sink;p!=0;p=parent[p]) amount=Math.min(amount,flow[parent[p]][p]);
            for(int p=sink;p!=0;p=parent[p]) { flow[parent[p]][p]-=amount; flow[p][parent[p]]+=amount; } supplied+=amount;
        }
        int[] used=new int[m]; for(int j=0;j<m;j++) used[j]=Math.toIntExact(flow[sink][1+n+j]); return used;
    }
    public static Object field(Object target,String name) { try { return target.getClass().getField(name).get(target); } catch(ReflectiveOperationException e) { throw new IllegalStateException(e); } }
    private static final ClassValue<Map<String, List<java.lang.reflect.Method>>> METHODS = new ClassValue<>() {
        @Override protected Map<String, List<java.lang.reflect.Method>> computeValue(Class<?> type) {
            var result = new HashMap<String, List<java.lang.reflect.Method>>();
            for (var method : type.getMethods()) result.computeIfAbsent(method.getName(), name -> new ArrayList<>()).add(method);
            return result;
        }
    };
    public static Object staticCall(String type,String name,Object... args) { try { return invoke(Class.forName(type),null,name,args); } catch(ClassNotFoundException e) { throw new IllegalStateException(e); } }
    public static Object call(Object target,String name,Object... args) { return invoke(target.getClass(),target,name,args); }
    private static boolean accepts(Class<?>[] types,Object[] args) {
        if(types.length!=args.length)return false;
        for(int i=0;i<types.length;i++) if(args[i]!=null && !wrap(types[i]).isInstance(args[i]))return false; return true;
    }
    private static Class<?> wrap(Class<?> t) { return t==int.class?Integer.class:t==long.class?Long.class:t==boolean.class?Boolean.class:t==double.class?Double.class:t; }
    public static Object construct(String type,Object... args) {
        try { for(var c:Class.forName(type).getConstructors()) if(accepts(c.getParameterTypes(),args))return c.newInstance(args);
            throw new NoSuchMethodException(type); } catch(ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private static Object invoke(Class<?> type,Object target,String name,Object[] args) {
        try { for(var m:METHODS.get(type).getOrDefault(name,List.of())) if(accepts(m.getParameterTypes(),args))return m.invoke(target,args);
            throw new NoSuchMethodException(type.getName()+"."+name); } catch(ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    public static void report(String key,Throwable error) { if(REPORTED.add(key))LOG.error("Adaptive factory native integration unavailable: {}",key,error); }
}
