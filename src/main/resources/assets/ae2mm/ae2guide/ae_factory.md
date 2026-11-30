---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  title: AE Universal Factory
  icon: ae2mm:ae_factory_controller
  position: 315
categories:
- machines
item_ids:
- ae2mm:ae_factory_controller
- ae2mm:ae_factory_pattern
- ae2mm:ae_factory_casing
---

# AE Universal Factory

<BlockImage id="ae2mm:ae_factory_controller" scale="6" />

The controller runs recipes, pattern assemblies hold patterns, and casings complete the structure. Requires Mekanism. The base blueprint uses Mekanism's Chemical Oxidizer and Chemical Crystallizer and includes a Nutritional Liquifier. The projection, placement and JEI materials use the same blueprint. Chemical processing also requires Applied Mekanistics.

## Use

1. Follow the JEI structure preview, or use the controller's **Project / Place** buttons. The **29×49×31** base structure requires 6,182 blocks, including two controllers and one required pattern assembly. The controller wall has 21 optional pattern positions in rows of 5, 5, 7, and 4 from top to bottom. Automatic building leaves them empty. Hold a pattern assembly to highlight empty positions. The five machine upgrades are not part of the base structure.
2. Connect controllers and pattern assemblies to an active ME network with channels. Put **AE processing patterns** in the assemblies and order through AE. Each assembly holds 36 patterns.
3. Click the controller's **AE silhouette** with an empty cursor to view all processing recipes in JEI: inputs on the left, products on the right.

Automatic building preserves the blueprint's block states. Formation normally checks only the block type, so levers and trapdoors can be operated. Stairs must match their direction, half and corner shape, and slabs must match their upper or lower half.

Patterns must match the **complete quantities for one operation**: encoding 2→2 for a native 1→1 recipe is rejected, while other valid patterns keep working. Chemical amounts are the unupgraded machine's full-operation consumption; speed does not reduce materials. Chance byproducts become **100% guaranteed**.

## Supported machine recipes

Loaded recipes, including data-pack changes, are supported for these machines in the structure:

- Ultimate Smelting Factory
- Ultimate Infusing Factory (metallurgic infusing)
- Ultimate Enriching Factory
- Ultimate Crushing Factory
- Ultimate Sawing Factory
- Ultimate Purifying Factory
- Ultimate Injecting Factory
- Ultimate Compressing Factory
- Chemical Oxidizer
- Chemical Infuser
- Electrolytic Separator
- Chemical Dissolution Chamber
- Chemical Washer
- Nutritional Liquifier
- Chemical Crystallizer
- Pressurized Reaction Chamber
- Rotary Condensentrator (both directions)
- Thermal Evaporation Controller

## Structure upgrades

Facing the factory, the left controller retains its original panel and the right controller manages the five structure upgrades. In Survival, the right controller's ME network supplies materials and accepts crafting orders. You can also install an upgrade entirely from your inventory without an ME connection. In Creative, you can directly install selected structure upgrades without using any materials or connecting ME. Conflicting blocks are never overwritten. The card slots on both controllers still contribute their shared bonuses.

Click an upgrade icon to select it or clear the selection. Green marks a complete upgrade, red indicates missing materials or a placement conflict, and blue means ready to install. Completing an upgrade by hand works too. A pattern that requires an incomplete upgrade is invalid.

- **Upgrade** installs missing blocks in their blueprint states without overwriting blocks. It takes materials from right-controller ME storage first, then your inventory and offhand. It matches by item ID regardless of item components or NBT. Mekanism generates the activator and centrifuge auxiliary blocks for free.
- **Save** bookmarks the materials for all selected upgrades in JEI.
- **Order** submits AE crafting jobs for craftable shortages remaining after checking ME storage and your inventory. Duplicate orders are disabled while the batch runs. Right-click the Order button to cancel. Crafted materials go to ME storage without installing automatically.

The Antiprotonic Nucleosynthesizer, Solar Neutron Activator and Isotopic Centrifuge unlock their loaded native recipes when their upgrade is complete. Activating recipes do not require sunlight or clear weather. Fission and SPS use the factory blueprint check without needing a separately running Mekanism multiblock.

| Upgrade | Input per pattern | Output per pattern |
| --- | --- | --- |
| Water-cooled fission | 1 mB fissile fuel + 20,000 mB water | 1 mB nuclear waste + 20,000 mB steam |
| Sodium-cooled fission | 1 mB fissile fuel + 200,000 mB sodium | 1 mB nuclear waste + 200,000 mB superheated sodium |
| SPS | Polonium, 1,000 mB by default as set by Mekanism | 1 mB antimatter |

These recipes use normal factory timing and parallel rules, but follow Mekanism electricity costs. Fission uses heat from fuel and consumes no additional electricity. SPS charges native energy per mB of polonium processed, converted using the Mekanism and AE2 ratios. With default settings, 1 mB of antimatter costs 1 billion J, or 400 million FE / 200 million AE. Parallel copies do not discount this cost. Payment can accumulate across refills and processing waits for the full payment.

Extra recipe: **1 B sodium → 1 B superheated sodium**. Encode 1000 mB of each chemical.

## Speed, upgrades and energy

Base: **160 ticks, 8 parallel operations**. The two controllers have four upgrade slots in total; each upgrade type occupies only one slot. Per card: AE speed **+64 parallel / −10 ticks** (max 4); Meteorite Overclock **+256 / −20 ticks** (max 4); Mekanism speed **+128 / −2 ticks** (max 16).

Without stack upgrades, each round runs one recipe type. Each stack upgrade allows one more type, up to 8 upgrades. Spare capacity boosts copies per recipe: 8 upgrades with one type give **8 times the copies**; eight or nine simultaneous types each use base parallelism. This boost does not shorten the round.

Recipes whose inputs and outputs are entirely fluids or chemicals process **1,000 times as many copies per round**, in addition to the stack bonus. At 8 parallel operations, a 1 mB water to 1 mB steam recipe can process 8,000 copies per round. Encode the original recipe amounts; recipes containing items do not receive this bonus.

A round containing ordinary recipes charges **8,000 AE** once. Fission and SPS recipes do not incur this fee on their own. The factory draws stored FE from ME storage first, then network AE. The AE CPU prepares and dispatches materials, and the controller determines processing speed and parallelism.
Power, channel or structure loss preserves materials and pauses work; the interrupted round restarts its timer on recovery. Cancelling returns unconsumed inputs. Without Applied Mekanistics, only chemical recipes pause.

## Upgrade the whole factory

After all orders finish, hold enough Mekanism Extras **tier installers** and right-click either controller. The controller replaces eligible machines that are below the target tier and migrates their inventories and settings. Failed upgrades consume no installers. Direct installer use on machines in a formed structure is blocked.

| Target tier | Installers | Parallel bonus | Recipe duration |
| --- | --- | --- | --- |
| Absolute | 16 | +256 | Card-adjusted duration |
| Supreme | 16 | +512 | Card-adjusted duration |
| Cosmic | 32 | +2048 | Half the card-adjusted duration, rounded up |
| Infinite | 64 | (Card-adjusted parallelism +2048) ×2 | 1 tick |

Only the highest tier that the installed machines qualify for and that was paid for at the controller contributes a bonus. The controller consumes installers even in Creative mode. Existing higher-tier machines are kept, but factories from older saves without a payment record need to pay at the controller to activate the bonus. Without cards, parallelism is **264 / 520 / 2056 / 4112** respectively. Absolute and Supreme can skip lower tiers. Cosmic requires a paid Supreme upgrade and Infinite requires a paid Cosmic upgrade. Running, queued and pending storage-return orders all block upgrades.

## Multiplication Card

With Data Energistics installed, one dedicated single-card slot is added beside the existing upgrade slots. See [Multiplication Card](multiplication_card.md) for rounding, parallel copies, container returns and ME overflow.
