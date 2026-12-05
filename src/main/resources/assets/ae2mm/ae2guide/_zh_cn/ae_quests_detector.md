---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  position: 341
  title: AE任务检测机
  icon: ae2mm:ae_quests_detector
item_ids:
  - ae2mm:ae_quests_detector
---

# AE任务检测机

<BlockImage id="ae2mm:ae_quests_detector" scale="6" />

**极致的性能优化，待机时它和能联网的泥土没区别**

# 运行逻辑
它会在玩家进入游戏时，便把ftb的任务读一遍，给需要被检测的材料记入名单

平时处于休眠状态，只有名单里的材料进入网络才会唤醒，帮你完成ftb的任务并且自动领取奖励，不喜欢可以空手右键取消自动领奖

**正在合成进入cpu里的物品，也能够被检测到！**

即使是采用虚拟合成的cpu，跳过了中间过程，直接扣除基础原料获得最终产物，也能根据订单来判断是否完成任务

**此外，即使是没有完成前置，只要你曾拥有过，那么AE任务检测机就会记住它**

假设完成**牛奶任务**需要一个**2i**，而**2i**的前置是**末地烛**

现在你从萧萧那里绑了一只2i回来,但是因为2i的前置末地烛导致牛奶任务并没有被完成，不过AE任务检测机记住了你曾拥有一只2i

所以即使把2i拿去合成了沙子，你再获得末地烛，也会解锁2i任务的同时，立刻判定完成牛奶任务
