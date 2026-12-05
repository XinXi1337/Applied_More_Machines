---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 338
  title: AE Sieve
  icon: ae2mm:ae_sieve
item_ids:
  - ae2mm:ae_sieve
---

# AE Sieve

<BlockImage id="ae2mm:ae_sieve" scale="6" />

Requires Ex Deorum. Supports ME cables, FE input and item automation on all faces. Requires one active channel and buffers 256,000 AE.

<RecipeFor id="ae2mm:ae_sieve" />

## Sifting

Install a string, flint, iron, gold, diamond or netherite mesh by hand in the lower-left slot. Place materials in the left grid. The machine uses loaded sieve and compressed sieve recipes, except drops marked hand-only. It uses Ex Deorum's loot counts, chances and Fortune rolls. A roll with no drops still completes a batch. Click the AE symbol to view the JEI recipes and drop chances.

A base round takes 8 seconds, has 64 base parallel operations and costs 1,000 FE at the AE2 conversion rate. A Speed Card subtracts 0.5 seconds and adds 32 operations. A Meteorite Overclocking Card subtracts 1 second and adds 64 operations. String, flint, iron, gold, diamond and netherite meshes add 16, 32, 48, 64, 128 and 256 operations respectively. Each Efficiency level subtracts 0.8 seconds. A round takes at least 20 server ticks (one second at 20 TPS), even with external acceleration. Operations added by external acceleration above normal parallelism still increase the energy cost proportionally.

## Automation

Use Pull to select a material. Select it again to disable pulling. The machine attempts one ME refill when you select a material and after each finished round. If all nine input slots stay empty, it retries every 40 server ticks (two seconds at 20 TPS). It does not pull at other times. When switching materials, it returns the old inputs to ME, leaving items that ME refuses in their slots. Automation cannot access the mesh or upgrade slots.

With AE enabled, new drops go to ME first. Rejected items go to the output grid. When neither can accept the remaining drops, the machine keeps them, pauses new work and retries every 20 server ticks (one second at 20 TPS). Auto-export pushes from the output grid through the selected faces.

Pack crafts ore chunks and pebbles in sets of four using loaded crafting recipes, and turns nine gold nuggets into an ingot. Leftovers carry into the next batch, or are released when Pack is switched off.
