---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 339
  title: AE Hammer
  icon: ae2mm:ae_hammer
item_ids:
  - ae2mm:ae_hammer
---

# AE Hammer

<BlockImage id="ae2mm:ae_hammer" scale="6" />

<RecipeFor id="ae2mm:ae_hammer" />

Requires Ex Deorum and one active ME channel. Buffers 256,000 AE. Supports ME cables, FE input and item automation on all six faces.

Install the tool by hand. Normal hammers do normal recipes, compressed hammers do compressed recipes, and the vanilla mace handles both. The six hammer tiers run up to 64, 128, 192, 256, 320 and 576 operations per round. The mace runs 576 and counts as Efficiency V. Tools do not lose durability. Fortune has no effect.

A base round takes 8 seconds and costs 1,000 FE at the AE2 conversion rate. Speed Cards subtract 0.5 seconds each and Meteorite Overclocking Cards subtract 1 second each. Neither changes parallelism. Efficiency subtracts 0.8 seconds per level. A round takes at least 20 server ticks (one second at 20 TPS), even with external acceleration. Operations added above the tool's normal parallelism increase the energy cost proportionally.

Pull attempts one ME refill when you select a material and after each finished round. If all nine input slots stay empty, it retries every 40 server ticks (two seconds at 20 TPS). It does not pull at other times. Select the same material again to switch it off. With AE enabled, drops go to ME first and rejected items go to the output slots. When neither can accept the remaining drops, the machine keeps them, pauses new work and retries every 20 server ticks (one second at 20 TPS). Auto-export pushes stored outputs through selected faces. Click the AE progress symbol to open JEI.

A compressed hammer recipe that yields nine pieces outputs one compressed item instead when the matching nine-to-one crafting recipe is loaded. Otherwise it keeps its original output.
