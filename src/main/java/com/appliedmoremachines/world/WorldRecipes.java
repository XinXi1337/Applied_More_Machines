package com.appliedmoremachines.world;

import appeng.recipes.transform.TransformRecipe;
import appeng.recipes.transform.TransformRecipeInput;
import appeng.api.stacks.AEItemKey;
import com.appliedmoremachines.processing.MachineProcessingRecipe;
import com.appliedmoremachines.processing.MachineProcessingRecipes;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;

public final class WorldRecipes {
    private static final ResourceLocation BEE_CONVERSION = ResourceLocation.parse("productivebees:bee_conversion");
    private static final ResourceLocation LIGHTNING_TRANSFORM = ResourceLocation.parse("ae2lt:lightning_transform");
    private static final ResourceLocation LIGHTNING_STRIKE = ResourceLocation.parse("ae2lt:lightning_strike");
    private static final ResourceLocation TIME_SHIFT = ResourceLocation.parse("data_energistics:time_shift");

    public enum Kind {
        WATER(1000, 20), LAVA(8000, 40), ANVIL(32000, 80), EXPLOSION(64000, 120),
        LIGHTNING(128000, 80), BEE(256000, 160), FIRE(1000, 80), FLUX(32000, 80), TIME(0, 4800), CUSTOM(32000, 80),
        GRAVITY(32000, 80);
        public final int cost;
        public final int baseTicks;
        Kind(int cost, int baseTicks) { this.cost = cost; this.baseTicks = baseTicks; }
        public int duration(int speedSteps) {
            return Math.max(1, (baseTicks * (10 - Math.clamp(speedSteps, 0, 8)) + 9) / 10);
        }
    }
    public record Need(Ingredient ingredient, int count, boolean consume, ItemStack exact, int displayCell) {
        public Need(Ingredient ingredient, int count, boolean consume, ItemStack exact) {
            this(ingredient, count, consume, exact, -1);
        }
        boolean accepts(ItemStack stack) { return !stack.isEmpty() && (exact.isEmpty() ? ingredient.test(stack) : ItemStack.isSameItemSameComponents(exact, stack)); }
        public static Need of(Ingredient i) { return new Need(i,1,true,ItemStack.EMPTY); }
    }
    public record Entry(String id, Kind kind, List<Need> needs, List<ItemStack> results, TransformRecipe transform, int priority,
            int cost, int fixedTicks, WorldGravity.Operation gravity) {
        public Entry(String id, Kind kind, List<Need> needs, List<ItemStack> results, TransformRecipe transform, int priority,
                int cost, int fixedTicks) {
            this(id, kind, needs, results, transform, priority, cost, fixedTicks, WorldGravity.Operation.NONE);
        }
        public Entry(String id, Kind kind, List<Need> needs, List<ItemStack> results, TransformRecipe transform, int priority) {
            this(id, kind, needs, results, transform, priority, kind.cost);
        }
        public Entry(String id, Kind kind, List<Need> needs, List<ItemStack> results, TransformRecipe transform, int priority, int cost) {
            this(id, kind, needs, results, transform, priority, cost, 0);
        }
        public int duration(int speedSteps) { return fixedTicks > 0 ? fixedTicks : kind.duration(speedSteps); }
        public long weight() { return needs.stream().mapToLong(Need::count).sum(); }
        public int researchNoteWeight() {
            return WorldResearchExplosion.ID.equals(id) && lightningTechLoaded() ? WorldResearchExplosion.researchWeight() : -1;
        }
        public List<ItemStack> assemble(Level level, List<ItemStack> inputs) {
            if (transform != null) return List.of(transform.assemble(new TransformRecipeInput(inputs),level.registryAccess()));
            var output = results.stream().map(ItemStack::copy).toList();
            if (WorldResearchExplosion.ID.equals(id) && lightningTechLoaded()) WorldResearchExplosion.initialize(output.getFirst());
            return output;
        }
    }
    public record Allocation(int[] taken) {}
    // Residual flow handles overlapping tags, split stacks and catalyst reservations without consuming a slot twice.
    public static Allocation allocate(List<Need> needs, List<ItemStack> stacks) {
        int n=needs.size(), m=stacks.size(), sink=n+m+1;
        if (n==0 || stacks.stream().noneMatch(s -> !s.isEmpty())) return null;
        for(var need:needs) if(stacks.stream().filter(need::accepts).mapToLong(ItemStack::getCount).sum()<need.count) return null;
        int[][] cap=new int[sink+1][sink+1]; long wanted=0, flow=0;
        for(int i=0;i<n;i++) {Need need=needs.get(i); if(need.count<=0)return null; wanted+=need.count; cap[0][1+i]=need.count;
            for(int j=0;j<m;j++) if(need.accepts(stacks.get(j)))cap[1+i][1+n+j]=stacks.get(j).getCount();}
        for(int j=0;j<m;j++)cap[1+n+j][sink]=stacks.get(j).getCount();
        while(flow<wanted) {
            int[] prev=new int[sink+1]; Arrays.fill(prev,-1);prev[0]=0; ArrayDeque<Integer> q=new ArrayDeque<>();q.add(0);
            while(!q.isEmpty() && prev[sink]<0){int u=q.remove();for(int v=1;v<=sink;v++)if(prev[v]<0 && cap[u][v]>0){prev[v]=u;q.add(v);}}
            if(prev[sink]<0)return null;int add=Integer.MAX_VALUE;
            for(int v=sink;v!=0;v=prev[v])add=Math.min(add,cap[prev[v]][v]);
            for(int v=sink;v!=0;v=prev[v]){cap[prev[v]][v]-=add;cap[v][prev[v]]+=add;} flow+=add;
        }
        int[] taken=new int[m];for(int j=0;j<m;j++)for(int i=0;i<n;i++)if(needs.get(i).consume)taken[j]+=cap[1+n+j][1+i];return new Allocation(taken);
    }
    static List<Need> anvilNeeds(AnvilRecipe r) {var list=new ArrayList<Need>();r.ingredients().forEach(i->list.add(Need.of(i)));r.catalysts().forEach(i->list.add(new Need(i,1,false,ItemStack.EMPTY)));return list;}
    static boolean matchAnvil(AnvilRecipe r,RecipeInput in) { var items=new ArrayList<ItemStack>();for(int i=0;i<in.size();i++)items.add(in.getItem(i));return allocate(anvilNeeds(r),items)!=null; }
    private static final Map<RecipeManager,List<Entry>> CACHE=new WeakHashMap<>();
    private static final Map<RecipeManager, Collection<RecipeHolder<?>>> SOURCES = new WeakHashMap<>();
    public static synchronized void invalidate(){CACHE.clear(); SOURCES.clear();}
    public static synchronized List<Entry> all(Level level) {
        var manager = level.getRecipeManager();
        var loaded = manager.getRecipes();
        var previous = SOURCES.put(manager, loaded);
        if (previous != null && previous != loaded) CACHE.remove(manager);
        return CACHE.computeIfAbsent(manager, key -> collect(level, key));
    }
    public static List<Entry> forJei(Level level) {
        // Read current recipe data and optional mod config, independent of the processing cache.
        var entries = new ArrayList<>(collect(level, level.getRecipeManager()));
        for (int i = 1; i < entries.size(); i++) {
            if (WorldResearchExplosion.ID.equals(entries.get(i).id())) {
                entries.addFirst(entries.remove(i));
                break;
            }
        }
        return List.copyOf(entries);
    }
    public static ItemStack item(String id){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).map(ItemStack::new).orElse(ItemStack.EMPTY);}
    private static boolean lightningTechLoaded() { return ModList.get() != null && ModList.get().isLoaded("ae2lt"); }
    private static List<Entry> collect(Level level, RecipeManager manager){
        List<Entry> entries=new ArrayList<>();
        for(var holder:manager.getRecipes()){
            String id=holder.id().toString();var r=holder.value();
            if(r instanceof AnvilRecipe a)entries.add(new Entry(id,Kind.ANVIL,anvilNeeds(a),List.of(a.result()),null,0));
            else if(r instanceof TransformRecipe t){var c=t.getCircumstance();Kind kind=c.isExplosion()?Kind.EXPLOSION:c.isFluid(Fluids.WATER)?Kind.WATER:c.isFluid(Fluids.LAVA)?Kind.LAVA:null;
                if(kind!=null)entries.add(new Entry(id,kind,t.ingredients.stream().map(Need::of).toList(),List.of(t.output),t,0));}
            else {
                // Some mod recipes expose a type with no entry in the recipe type registry.
                var typeId = BuiltInRegistries.RECIPE_TYPE.getKey(r.getType());
                if (BEE_CONVERSION.equals(typeId)) {
                    WorldBees.collect(entries, id, r);
                } else if (LIGHTNING_TRANSFORM.equals(typeId) || LIGHTNING_STRIKE.equals(typeId)) {
                    WorldLightning.collect(entries, id, r, level);
                } else if (TIME_SHIFT.equals(typeId) && id.equals("data_energistics:transform/time_core")) {
                    WorldTimeCore.collect(entries, id, r);
                } else if (WorldGravity.EXPLOSION.equals(typeId) || WorldGravity.CONVERSION.equals(typeId)) {
                    WorldGravity.collect(entries, id, r, typeId);
                }
            }
        }
        String[] from={"flawless","flawed","chipped","damaged"}, to={"flawless","flawed","chipped","chipped"};
        for(int i=0;i<4;i++){var input=item("ae2:"+from[i]+"_budding_quartz");var out=item("neoecoae:"+to[i]+"_budding_energized_crystal");if(!input.isEmpty()&&!out.isEmpty())entries.add(new Entry("ae2mm:eco/"+from[i],Kind.LIGHTNING,List.of(Need.of(Ingredient.of(input))),List.of(out),null,-1));}
        var dust=item("enderio:grains_of_infinity");var seed=item("enderio:suspicious_seed");
        if(!dust.isEmpty()&&!seed.isEmpty())entries.add(new Entry("ae2mm:infinity_fire",Kind.FIRE,List.of(Need.of(Ingredient.of(Items.FLINT_AND_STEEL))),List.of(dust.copyWithCount(8),seed),null,0));
        if (ModList.get() != null && ModList.get().isLoaded("fluxnetworks")) {
            var flux = item("fluxnetworks:flux_dust");
            if (!flux.isEmpty()) entries.add(new Entry("ae2mm:flux_dust", Kind.FLUX,
                    List.of(Need.of(Ingredient.of(Items.OBSIDIAN)), new Need(Ingredient.of(Items.REDSTONE), 64, true, ItemStack.EMPTY)),
                    List.of(flux.copyWithCount(64), new ItemStack(Items.COBBLESTONE)), null, 0));
        }
        for (var color : DyeColor.values()) {
            String name = color.getName();
            var powder = item("minecraft:" + name + "_concrete_powder");
            var concrete = item("minecraft:" + name + "_concrete");
            if (!powder.isEmpty() && !concrete.isEmpty()) entries.add(new Entry("ae2mm:concrete/" + name, Kind.WATER,
                    List.of(new Need(Ingredient.of(powder), 64, true, ItemStack.EMPTY)), List.of(concrete.copyWithCount(64)),
                    null, 0, Kind.WATER.cost, 1));
        }
        if (ModList.get() != null && ModList.get().isLoaded("productivebees")) WorldBees.collectRadioactive(entries);
        if (lightningTechLoaded()) WorldResearchExplosion.collect(entries);
        if (ModList.get() != null && ModList.get().isLoaded("ae2cs")) WorldWaterSeeds.collect(entries);
        WorldGravity.addBuiltins(entries);
        var catalog = MachineProcessingRecipes.forMachine(level, MachineProcessingRecipe.WORLD);
        entries.removeIf(e -> !e.results().isEmpty() && !catalog.allowsPrimary(e.results().getFirst()));
        for (var holder : catalog.additions()) {
            // The native secret recipe ID is reserved for the native seeded outcome.
            if (WorldResearchExplosion.ID.equals(holder.id().toString())) continue;
            var custom = holder.value();
            var kind = Kind.CUSTOM;
            entries.add(new Entry(holder.id().toString(), kind, custom.inputs().stream().map(input -> {
                var stack = ((AEItemKey) input.what()).toStack(1);
                return new Need(Ingredient.of(stack), (int) input.amount(), true, stack);
            }).toList(), custom.outputs().stream().map(output -> ((AEItemKey) output.what()).toStack((int) output.amount())).toList(),
                    null, 1, custom.energy() < 0 ? kind.cost : (int) custom.energy()));
        }
        entries.removeIf(e->e.needs.isEmpty()||e.needs.stream().anyMatch(n->n.ingredient.hasNoItems())||e.results.stream().anyMatch(ItemStack::isEmpty));
        entries.sort(Comparator.comparingLong(Entry::weight).reversed().thenComparing(Comparator.comparingInt(Entry::priority).reversed()).thenComparing(Entry::id));return List.copyOf(entries);
    }
}
