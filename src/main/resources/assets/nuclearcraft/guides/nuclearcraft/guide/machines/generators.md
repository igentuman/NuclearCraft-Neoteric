---
navigation:
  title: Generators
  parent: machines.md
  icon: solar_panel_basic
item_ids:
  - nuclearcraft:solar_panel_basic
  - nuclearcraft:solar_panel_advanced
  - nuclearcraft:solar_panel_du
  - nuclearcraft:solar_panel_elite
  - nuclearcraft:americium_rtg
  - nuclearcraft:californium_rtg
  - nuclearcraft:plutonium_rtg
  - nuclearcraft:uranium_rtg
  - nuclearcraft:steam_turbine
---

# Generator Machines

These machines generate energy in relatively small quantities, but they are also simple to operate. Ideal for outposts where the grid is more of a rumor than a guarantee.

## Solar Panels

<Row>
  <BlockImage id="solar_panel_basic" />
  <BlockImage id="solar_panel_advanced" />
  <BlockImage id="solar_panel_du" />
  <BlockImage id="solar_panel_elite" />
</Row>

**Solar Panels** generate energy at a specific rate during the day.

## RTGs

<Row>
  <BlockImage id="americium_rtg" />
  <BlockImage id="californium_rtg" />
  <BlockImage id="plutonium_rtg" />
  <BlockImage id="uranium_rtg" />
</Row>

An **RTG** generates energy from the decay of its radioactive payload. Output is steady, modest, and continues whether you are paying attention or not.

## Steam Turbine

<Column alignItems="center" fullWidth={true}>
  <BlockImage id="steam_turbine" />
</Column>

The **Steam Turbine** generates energy from steam produced by reactors.

## Electrical connections

The server can enable Forge Energy (FE), Modern Industrialization EU, or both. EU cables must match the machine's tier. Most generators start at LV. The Californium RTG starts at MV, and the Steam Turbine uses the processor base tier. Generator tooltips show their output in the server's chosen units.
