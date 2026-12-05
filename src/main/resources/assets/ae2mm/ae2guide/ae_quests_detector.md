---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 341
  title: AE Quest Detector
  icon: ae2mm:ae_quests_detector
item_ids:
  - ae2mm:ae_quests_detector
---

# AE Quest Detector

<BlockImage id="ae2mm:ae_quests_detector" scale="6" />

Connect any face to ME. The detector requires one active channel and draws no power of its own. Only the oldest connected detector on a network operates. Later placements do not detect or claim rewards. Their ME nodes still follow AE2 channel rules.

The detector checks possession-based item tasks for the placing player's current FTB team. Teammates share native FTB progress, so the network is not checked separately for each member. Relevant stock changes or crafting events wake the detector at most once every 40 server ticks per network. It remembers materials it actually sees even while prerequisites are locked, so a later step can consume them without losing credit. ECO and Lightning Tech Time Wheel CPU jobs also count intermediate products listed in the accepted plan once the job succeeds. Cancelled jobs do not grant credit for planned products. Moving items repeatedly does not build progress. Consumable, crafting-only, task screen, repeatable and item filter tasks are not detected. Inserting into a chest behind a storage bus might not wake the detector.

Automatic reward claiming is enabled by default. The placing player can toggle it by right-clicking with an empty hand. Personal rewards are processed for each teammate and shared team rewards are processed once. The detector tries ME cells that support full capacity checks first, then the recipient's online main inventory. It rolls random rewards once per attempt. If the whole batch does not fit, it remains unclaimed and is never automatically retried. Pick it up manually in FTB Quests. Choice, command, custom and repeatable quest rewards remain manual. Unverified third-party storage, external inventories and voiding cells do not count as reward capacity.

<RecipeFor id="ae2mm:ae_quests_detector" />
