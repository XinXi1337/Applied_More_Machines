---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 330
  title: AE Time Crystal Grower
  icon: ae2mm:ae_time_crystal_grower
item_ids:
  - ae2mm:ae_time_crystal_grower
---

# AE Time Crystal Grower

<BlockImage id="ae2mm:ae_time_crystal_grower" scale="6" />

With Just Dire Things installed, place a Time Crystal Budding Block in the top input. The grower simulates the Overworld, Nether, and End stages in that order at its current location. The left and middle cells show progress only. The right slot yields the same budding block ready to place at stage 3, not loose Time Crystals. A partly charged budding block can continue from its saved stage.

## Power and Speed

The grower requires one active ME channel, holds 256,000 AE, and accepts ME and FE connections on every side. Each stage takes 160 ticks at base speed, spends 64,000 AE on completion, and plays the native charge sound. Loss of power or channel, or no room for the finished block, pauses the work.

Four slots accept one Acceleration Card or Meteorite Overclock Card each. Time reductions of 10% and 20% per card add together and are set when a stage starts. Four Meteorite Overclock Cards reduce each stage to 32 ticks. Upgrades do not change energy costs.

## Automation

The input accepts material from every face and cannot be extracted. Only the final slot can supply finished blocks. The left toolbar opens this guide, toggles automatic pushing, and configures output faces. Pipes can extract from selected faces, even when automatic pushing is off. Progress and output settings persist across reloads.

<RecipeFor id="ae2mm:ae_time_crystal_grower" />
