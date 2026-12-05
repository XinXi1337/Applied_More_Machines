---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 319
  title: AE Adaptive Compact Factory
  icon: ae2mm:ae_adaptive_compact_factory
item_ids:
  - ae2mm:ae_adaptive_compact_factory
---

# AE Adaptive Compact Factory

<BlockImage id="ae2mm:ae_adaptive_compact_factory" scale="6" />

Uses one channel. Manually install 1–8 identical Crystal Assemblers, Circuit Cutters, Circuit Etchers, Overload Processing Factories, or Reaction Chambers in the upper-right slot. The GUI follows the installed machine. Clicking the AE progress area opens that original machine's JEI recipes.

## Capacity and processing

Native input, output, fluid and energy capacities scale with installed machine count. Ordinary item slots respect the item's native stack limit before scaling. Overload slots start at 16,384 items and 1,024,000 mB; its energy capacity follows AE2LT configuration. Assemblers and Reaction Chambers start at 16,000 mB per tank. Base energy capacity is 8,000 AE for Cutters/Assemblers, 80,000 AE for Etchers, and 500,000 AE for Reaction Chambers.

Machine count supplies base parallelism. Smaller batches are allowed when materials or output space are limited. Each copy pays the full native recipe energy cost. Power comes first from network AppliedFlux FE, then network AE; all faces also accept external FE. Overload recipes retain native lightning costs and matrix substitution rules.

Base duration is four seconds. Four independent slots each accept one Speed Card or Meteorite Overclocking Card, reducing duration by 0.5 or 1 second, down to one tick. Shift-click or sneak-use cards to install them. Faster processing never discounts total energy. Costs exceeding the buffer can be paid over multiple ticks; interrupted work persists without consuming materials twice.

The Overload GUI has a manual Lightning Collapse Matrix slot, capped at 32. Parallelism is machine count plus the native matrix parallel increment over the native default of one. Upgrades are captured when a batch starts.

With Data Energistics installed, a fifth slot accepts one Multiplication Card. Each native output is multiplied by 1.5 and rounded up before multiplying by actual copies. Excess production persists in the common ME delivery queue and pauses subsequent batches until delivered.

## Inventory and fluids

Inputs accept insertion from every face and reject pipe extraction. Outputs reject insertion and can be extracted only through configured directions. The left toolbar enables adjacent automatic export and configures relative output faces. Materials are never pulled automatically, and ordinary outputs are not automatically returned to ME.

Right-click the input tank with a filled bucket on the cursor to pour it in. Shift-right-click either tank with an empty cursor to send its contents to ME. Any amount the network cannot accept is immediately destroyed.

The native machine can be removed manually while contents remain. Before removal, the server checks that the network can receive all materials, products, pending products and fluids. If the network is full, removal is refused. The Lightning Collapse Matrix goes to the player's inventory first and only its remainder uses the network. Speed Cards and Multiplication Cards stay installed. Automation cannot access the machine or matrix slots. Breaking still drops real items, cards, matrices, pending items and reserved input items in native stack sizes. Fluids are destroyed.

The front uses Simplified Chinese only for zh_cn and English for every other locale. Long text scrolls. Status priority is offline, blockage, energy shortage, running, residue, installed machine/standby. The lower pattern breathes only with an active network channel.

## Fusion mode

Install up to eight [AE Crafting Cores](ae_crafting_core.md) in the upper-right slot. The standalone core's interface, recipes, duration, and upgrades are reused, and the energy buffer remains 256,000,000 AE.

Each installed core allows one parallel operation. Smaller batches are allowed when materials run short, and each copy pays the full recipe energy cost. The center and side slots multiply native stack limits by the number of cores, but non-stackable items still occupy separate slots. The injector slot still holds at most 16 injectors.

When removing the installed cores, injectors go to the player's inventory first. Any excess injectors and the other materials go to ME. If ME cannot accept them, the machine cannot be removed and any unaccepted items stay in the factory.

## Counterfeiting and real cores

The upper-right slot also accepts the following cores, switching to the Reaction Chamber layout. Install up to eight cores of the same tier. Different tiers cannot be mixed.

| Core | Capacity per core | Parallel operations per core | Available recipes | World-save limit per recipe |
| --- | --- | --- | --- | --- |
| [AE Flawed Fake Core](ae_flawed_fake.md) | 256,000 AE | 1 | 22 | 1,024 copies |
| [AE Perfect Fake Core](ae_perfect_fake.md) | 512,000 AE | 2 | 45 | 8,192 copies |
| [AE Real Core](ae_real.md) | 1,000,000 AE | 8 | 51 | Unlimited |

Core processing requires an active channel and power. Each recipe copy costs 4,000 AE and has a four-second base duration. The four speed upgrade slots follow the rules above, without reducing energy per copy. Parallel copies process together, and batches shrink when inputs or output space are limited.

All nine input slots use shapeless matching, with quantities summed across slots. In core mode, each item slot holds 512 times the installed core count, instead of the ordinary machine capacity rule. Click the central AE progress area to open recipes for the installed tier in JEI.

For fake-core processing, placing a recipe output in the product slot selects that recipe. Extra unrelated items in the nine material slots are ignored when the selected recipe can take one complete copy. Completed products are inserted into the AE network directly, while the selector remains a normal item stack.

Both fluid tanks hold 16,000 mB times the installed core count. The flawed-tier water-to-lava recipe uses 1,000 mB water and one Orange Dye per 1,000 mB lava, and is also available to higher tiers. Fluids use the existing input and output tank controls. Dismantling the factory discards fluids, including fluid reserved by incomplete work.

Allowances are tracked independently for each recipe and the tier actually used. They are shared by all players, factories and dimensions in the world save. Adding cores increases capacity and parallelism without increasing the allowance. One recipe execution counts as one copy even if it produces eight items.

The batch reserves its allowance when it starts and shrinks to the remaining allowance if needed. Power or channel loss and chunk unloading pause work. Saved work resumes without counting the batch twice. Dismantling the factory cancels incomplete work and returns its reserved input items and allowance. Completed copies are never refunded.

Flawed and perfect cores display the purple status “> counterfeiting”. Real cores display “> making real”. Both retain the animated dots. An exhausted allowance displays the red status “> enough counterfeiting”.

All three cores borrow appearances from vanilla mineral products, all 16 dyes and items in your inventory, excluding cores themselves. The appearance changes once per second normally and once per tick in the factory's upper-right slot. Identity, count and function are unaffected.
