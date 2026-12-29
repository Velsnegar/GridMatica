# GridMatica

The edition of [NeoMatica](https://github.com/Velsnegar/NeoMatica) with a Printing Station: blocks and items that build schematics in survival
mode. **It has to be on the server and on every client.** To play on servers that do not have it, use NeoMatica itself, which
adds no blocks or items. Install only one of the two.

An unofficial port of [Schematica](https://github.com/Lunatrius/Schematica) by Lunatrius to NeoForge for Minecraft 1.21.1.

Reads `.nbt` (structure blocks, Create), `.schematic` (Minecraft 1.12 and older), `.litematic` (Litematica) and
`.schem` (WorldEdit, Sponge) files, and saves `.nbt`.

Everything is in one window with a tab for each task. Drag the window by the bar with the schematic name, pull at its edges or
corners to resize it, and double-click the bar to restore it. In creative mode in single player, the Print tab builds everything
at once. The Swap tab exchanges one kind of block for another, including blocks of mods you do not have.

Several holograms can be in the world at once, also of the same file. The Holograms tab lists them; the other tabs and the tool
work on the one chosen there. Each has its own position, layers, visibility and lock, and all of them come back when you join
the world or server again. The hologram also shows the machines of Create, liquids, and saved entities.

## The guide

The GridMatica Guide explains everything step by step, with pictures, in English and Portuguese. Craft it from a book and blue
dye, and right-click to read. It shows the recipes and keys as they are in your game.

## Printing Station

In survival mode and on servers, a Printing Station builds the hologram by itself, like a 3D printer, even when you are away.

- Join it with print cables to the chests with the materials. The Chests tab shows them.
- It burns fuel for each block: first the liquid of its plugs, then the fuel of furnaces on its cables, and its own at last. A hot
  blaze burner of Create works as well.
  As long as the player who started the print is in creative mode, it needs no fuel, but always the materials.
- With Create installed, a Rotation Hitch replaces the fuel. Put its back against the station or a cable, and a shaft at its
  front. It needs medium speed (30 RPM by default), and more force with each upgrade: from 4 to 24 stress units for each RPM.
  When it stops or the network is overstressed, the station burns fuel again.
- Blocks with water in them cost a bucket of water, unless there is water in that place already. The empty bucket comes back.
- When something is in the way or missing, it waits: green means printing, yellow that it needs something, red that a cable or
  chest is missing or that two stations share cables. It can also leave out everything that is missing.
- It only breaks blocks if you choose one of the modes that replace them. They are
  erased, with what is in them, and drop nothing.
- It copies the settings of machines from other mods, such as filters, modes and speeds, but never what is in them.
  Of Create and its addons it copies all that the Schematicannon does, and each filter costs one. Of other mods it copies what
  looks like a setting and is not worth anything. For a mod that you trust with everything it saves, items included, add its
  blocks to the block tag `schematica:copies_all_settings`.
- Belts of Create are built in one go from pulley to pulley, for one belt and a shaft for each pulley. Shafts that are
  already there are used.
- The list beside its menu shows what is still missing.
- Five upgrades, each made from the one before, raise the speed from 2 to 64 blocks per second, and the fuel for each block
  up to three times.
- A button changes the station, its cables and what is plugged into it between the industrial and the futuristic look.
- Small sparks and a quiet click show where it puts a block. Each player can switch them off with `printSparks` and `printSound`.
- The gear in the bar of every window changes how strong and how large the notes on the screen are.

The Printing Wrench selects areas and moves the schematic. Sneak and right-click with it, or with a wrench of another mod, to
take off a station, a cable, a hitch or a plug.

### Liquid Plug

Gives the station liquids out of the tanks of other mods, as fuel and as building material. Click the station with it: its back
sticks to the station, and its mouth takes from a tank right in front of it or from a pipe. A tank is fastest. What comes through
a pipe waits in a buffer of 16 buckets (`liquidBuffer`), which fills up while the station places other blocks. A station can have
several plugs, each with one liquid.

- Water, lava and other liquids of the hologram come from the plug: 1000 mB for each source block, and nothing for flowing
  liquid. If no plug has the liquid, the station uses buckets out of the chests as before.
- Liquids burn after rotation and before everything else. They never change the speed. The data map
  `gridmatica:central_fuels` (`data/gridmatica/data_maps/fluid/central_fuels.json`) says for how many ticks 1000 mB burn. Lava gives
  as much as a lava bucket in a furnace.
- Molten metals (`c:molten_*`) and everything of 1000 degrees or more burn as well: 20000 ticks x temperature / 1300, but
  no more than `liquidFuelLimit`.
- Gases do not burn. The fluid tag `gridmatica:fuel_blacklist` lists what is refused.
- Look at the plug or click it to see what is in it, what it is good for, and if it is not, why.
- Right-click with a wrench opens or closes its window, which shows the liquid.
- Buckets fill and empty the buffer. What is in it stays in the plug when you take it off.
- The server can switch off `liquidFuel` and `liquidMaterial`.

## Emerald Wand

Exchanges blocks in the world for another block. Made from an emerald and two sticks, placed diagonally.

- Sneak and left-click a block to choose it, or sneak and right-click to choose from a list with a search field.
- While you fly with the wand in your hand, the sneak key does not bring you down.
- Right-click a block to exchange it, and the connected blocks of the same kind, in an area of up to 9 x 9. A green outline
  shows which. In survival mode the area is at most 5 x 5 (`wandArea`). Page Up and Page Down change it, and Z takes the last
  exchange back. The keys can be changed.
- In survival mode each block costs one item, or two for a double slab, and the old block drops what it would drop for a
  pickaxe: stone gives cobblestone, and glass is lost. With Silk Touch on the wand, the block itself drops.
- Ores are always lost, also with Silk Touch. Data packs can add more with the block tag `schematica:wand_destroys`.
- To take an exchange back, you need what it dropped in your inventory. In creative mode it costs nothing and nothing drops.
- It never exchanges blocks that can hold items or liquids, that nobody can collect, such as bedrock and budding amethyst, or
  doors, beds and tall plants. Data packs can protect more with the block tag `schematica:wand_cannot_replace`.
- The harder the block, the more it wears the wand and the longer the wand rests: 1 for stone, 11 and three seconds for
  obsidian. It lasts for 1561. The server can change all that with `wandDurability`, `wandWear` and `wandDelay`.

See `NOTICE.md` for credits and licenses.

## Building

Requires JDK 21. Run `gradlew build`; the jar is written to `build/libs`.

On Windows, if Gradle fails with `Unable to establish loopback connection`, point Java's
Unix socket directory at another existing folder before running it:

    $env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=$env:USERPROFILE\.gradle\uds"

## Status

- [x] Stage 0: project, configuration, key bindings
- [x] Stage 1: load schematics (`.nbt`, and `.schematic` from 1.12 and older)
- [x] Stage 2: render the preview
- [x] Stage 3: save schematics
- [x] Stage 4: printing station
- [ ] Stage 5: materials (done), flip/rotate (done), replace (done), server downloads
