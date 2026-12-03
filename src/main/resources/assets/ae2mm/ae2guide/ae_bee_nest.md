---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 333
  title: AE Bee Nest
  icon: ae2mm:ae_bee_nest
item_ids:
  - ae2mm:ae_bee_nest
---

# AE Bee Nest

<BlockImage id="ae2mm:ae_bee_nest" scale="6" />

Turns Productive Bees nest-spawning recipes into spawn eggs. Put one nest, its original bait, and the matching flower into the three slots from top to bottom. The machine uses a Honey Treat if the original recipe has no specific bait. The egg appears on the right. Biome restrictions do not apply inside the machine.

Each nest assigns flowers to its species in order of bee ID: rose bush, poppy, dandelion, blue orchid, oxeye daisy, cornflower, lily of the valley, and sunflower. Each flower selects one species, including for original recipes that offer more than one. A nest with only one species uses a rose bush. Click the AE progress mark to see the active combinations in JEI.

An ordinary Bee Nest, a Honey Treat, and a Rose Bush make a vanilla Bee Spawn Egg. For crossbreeding, put the two different parent eggs in the top two slots in either order, and put two of the same flower in the third slot. Each pair assigns flowers to offspring using the same order as nest spawning. Crossbreeding consumes both eggs and does not import self-breeding recipes.

For egg-to-egg pollen conversion, put the source egg first, the pollen bee egg second, and a Feeder third. For example, Obsidian and Blazing eggs make an Infinity egg if that native recipe is loaded. The machine consumes both eggs and the Feeder.

The machine needs one active ME channel and can store 256,000 AE. It accepts FE, connects to ME, and takes ingredients on any face. Use the left toolbar to enable automatic output and select output faces. Each recipe takes 160 ticks (8 seconds at 20 TPS) and costs 64,000 AE. The four upgrade slots accept Speed Cards (10% less time per card) and Overclock Cards (25% less time per card). The reductions add up, with a minimum of one tick. External acceleration can process more copies in a new batch, limited by ingredients, energy and output space.

Data packs and KubeJS can add, replace, disable or reprice `ae2mm:machine_processing` recipes using `machine: "bee_nest"`. Custom recipe inputs use the top, middle, and bottom slot order. The ordinary bee recipe is `ae2mm:bee_nest/vanilla_bee`. Imported nest recipe IDs use `ae2mm:bee_nest/<source namespace>/<source path>/nest/<nest namespace>/<nest path>/bee/<bee namespace>/<bee path>`. Imported crossbreeding and pollen conversion IDs start with `ae2mm:bee_nest/breeding/` and `ae2mm:bee_nest/pollination/` respectively.

<RecipeFor id="ae2mm:ae_bee_nest" />
