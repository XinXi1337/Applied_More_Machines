---
navigation:
  parent: ae2:items-blocks-machines/items-blocks-machines-index.md
  title: AE Particle Collider
  position: 342
  icon: ae2mm:ae_particle_collider
item_ids:
  - ae2mm:ae_particle_collider
---

# AE Particle Collider

<GameScene zoom="2" padding="5" background="#00000000">
  <Block id="ae2mm:ae_particle_collider" p:part="13" />
  <Block id="ae2mm:ae_particle_collider" x="-1" y="-1" z="-1" p:part="0" />
  <Block id="ae2mm:ae_particle_collider" x="1" y="-1" z="-1" p:part="2" />
  <Block id="ae2mm:ae_particle_collider" x="-1" y="-1" z="1" p:part="6" />
  <Block id="ae2mm:ae_particle_collider" x="1" y="-1" z="1" p:part="8" />
  <Block id="ae2mm:ae_particle_collider" x="-1" y="1" z="-1" p:part="18" />
  <Block id="ae2mm:ae_particle_collider" x="1" y="1" z="-1" p:part="20" />
  <Block id="ae2mm:ae_particle_collider" x="-1" y="1" z="1" p:part="24" />
  <Block id="ae2mm:ae_particle_collider" x="1" y="1" z="1" p:part="26" />
</GameScene>

The collider requires one active ME channel. The twelve outward faces of its base accept ME cables, FE input and item pipes. Insert one ingredient type in each input slot. Both slots use the loaded Oritech particle collision recipes.

A batch can process up to 64 pairs. The minimum collision energy determines the number of laps and its square is the AE cost for each pair. The collider pays before starting, taking power from the ME network before its private 8,000,000 AE buffer. An interrupted batch starts again from the beginning when the network reconnects.

Acceleration Cards add 100 laps per second and Overload Cards add 400 during the white-light phase. Finished products go into ME storage first. The output slot can hold up to 64 identical items, even if their normal stack limit is one.
