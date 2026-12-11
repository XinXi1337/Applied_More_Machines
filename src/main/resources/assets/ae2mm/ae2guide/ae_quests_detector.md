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

The detector checks possession-based item tasks for the placing player's current FTB team. Teammates share native FTB progress, so the network is not checked separately for each member. Relevant stock changes or crafting events wake the detector at most once every 40 server ticks per network. It remembers materials it actually sees even while prerequisites are locked, so a later step can consume them without losing credit. ECO and Lightning Tech Time Wheel CPU jobs also count intermediate products listed in the accepted plan once the job succeeds. Cancelled jobs do not grant credit for planned products. Moving items repeatedly does not build progress. Crafting-only, task screen, repeatable and item filter tasks are not detected by this possession history. Inserting into a chest behind a storage bus might not wake the detector.

The placing player can right-click to open the settings. Auto Claim is on by default. Auto Submit and Store in ME are off by default. Auto Submit uses actual ME items and, if necessary, the placing player's online main inventory to complete eligible consumable item tasks. Manually submitting an eligible task in FTB Quests also uses ME materials remaining after the player's inventory, regardless of the Auto Submit setting.

Repeatable quests, including shop quests, are completely ignored by the detector: no detection, automatic submission, ME-assisted manual submission or automatic reward claiming. Native FTB Quests interactions remain unchanged.

Personal rewards are processed for each teammate and shared team rewards are processed once. By default, item rewards go only to the recipient's online main inventory. With Store in ME enabled, all storage exposed by the ME network is eligible, including addon cells and storage buses. Any remainder goes to the recipient's inventory. It rolls random rewards once per attempt. If the whole batch does not fit, it attempts to undo the network insertion and leaves the rewards unclaimed for manual claiming. Third-party storage that cannot return accepted items may prevent a complete rollback. Choice, command, custom and repeatable quest rewards remain manual.

<RecipeFor id="ae2mm:ae_quests_detector" />
