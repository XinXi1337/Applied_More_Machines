---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 326
  title: AE Container Protection
  icon: ae2mm:ae_container_protection
item_ids:
  - ae2mm:ae_container_protection
---

# AE Container Protection

<BlockImage id="ae2mm:ae_container_protection" scale="6" />

Serves the player who placed it across all dimensions without a distance limit while its chunk remains loaded, its ME channel is active, and it has power. It does not load chunks or intervene in other players, explosions, or automated breaks without a player.

## Crafting and power

Craft with Storage Buses in all four corners, a Level Emitter at top center, Fluix Upgrade Smithing Templates at center left/right, a Chest in the center, and an ME Controller at bottom center. Produces one machine.

All six sides accept ME cables and input FE. Requires one channel and holds 8,000 FE, initially empty, using the current AE2 conversion for shared AE/FE accounting. Charges from network AppliedFlux FE first, then network AE, or external FE. Consumes 64 AE per second (3.2 AE per tick) while operating. No channel or depleted power stops service.

## Controls

Defaults: threshold 1,024, Protect enabled, AE disabled. Enter a nonnegative integer, optionally followed by k/m/g/t/e (10³/10⁶/10⁹/10¹²/10¹⁸, case insensitive). No decimal points; values exceeding a signed 64-bit integer cannot be applied. Text is centered. Click Apply to save the threshold.

Protect cancels a break when the direct inventory count is strictly greater than the threshold. Double chests are counted together. Nested shulker boxes, backpacks, and storage cells are not unpacked. Direct containers take priority over item capabilities; when only sided capabilities exist distinct handlers are summed, with shared instances counted once. Unknown wrapper aliases may conservatively overcount.

Disable Protect and enable AE to collect the native contents and block-item drops of every container broken by the owner, regardless of threshold. Protect takes precedence. With multiple machines, any matching protection blocks the break; collection deterministically selects a machine able to receive the full batch.

## Capacity and compatibility

The entire batch is checked before destruction, including shared capacity and type slots. If it cannot fit, the block and all contents remain in place. The conservative batch check currently uses independently copyable AE2 basic storage cells mounted on the network, including ME drives. Cells with a Void Card are excluded so destroyed overflow is never mistaken for stored material. Unverifiable external storage buses or third-party storage do not contribute capacity and can cause a conservative rejection.

Native container stacks are intercepted before being split into item entities; other synchronous drops are intercepted before world insertion. Unexpected extra drops from third-party callbacks are persisted in the machine until fully delivered, with further collection paused and no item entities spawned. Ordinary insufficient-capacity cases are canceled before breaking. Exceptional retained items travel with the dropped machine block. Asynchronous drops or nonstandard spawn paths require separate integration.

Only the placing player can change settings. Replacing the machine assigns its new owner. There are no upgrade slots; the only left toolbar control opens this guide.

![belike](ae2mm:images/belike.png)
