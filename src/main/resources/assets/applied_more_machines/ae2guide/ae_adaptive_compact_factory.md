---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 319
  title: AE Adaptive Compact Factory
  icon: applied_more_machines:ae_adaptive_compact_factory
item_ids:
  - applied_more_machines:ae_adaptive_compact_factory
---

# AE Adaptive Compact Factory

<BlockImage id="applied_more_machines:ae_adaptive_compact_factory" scale="6" />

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

Materials, products, fluids, a matrix, pending products or an active batch lock machine removal. Automation cannot access the machine or matrix slots. Breaking drops real items, cards, matrices, pending items and reserved input items in native stack sizes. Fluids are destroyed.

The front uses Simplified Chinese only for zh_cn and English for every other locale. Long text scrolls. Status priority is offline, blockage, energy shortage, running, residue, installed machine/standby. The lower pattern breathes only with an active network channel.
