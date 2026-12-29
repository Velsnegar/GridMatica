# Models

The shapes are made with [Sculta](https://github.com/wrong-nebula/sculta); the scripts are in `sculta/`.

1. Run the script in Sculta and export the whole scene as OBJ. One unit is one pixel, Z is up. Parts are called `<file>_<material>`, with `_<which>` behind if there are several.
2. `java art/ObjFinish.java <raw.obj> src/main/resources/assets/schematica/models/item wrench 7 0.25 8`
   For the staff: `staff 8 -4 8`. Sculta writes neither materials nor pixel-aligned UV. This adds both, turns Y up, scales to blocks and splits the moving pieces into files. The shapes stay the same.
   For the station: export both scripts, then `java art/ObjFinish.java <raw.obj> src/main/resources/assets/schematica/models/block print_station 8 0 8` for each. Faces hidden inside of boxes are left out.
   For the cables: `print_cable 8 0 8`, move `print_cable_item.*` to `models/item`, then `node art/CableStates.js` for the JSON files.
   For the structure of the printer: `print_frame 0 0 0`, then `node art/FrameModels.js`. The pieces are put together in `FrameRenderer`.
   For the speed upgrades: `speed_upgrade 8 0 8` into `models/item`, then `node art/UpgradeModels.js`.
   For the liquid plug and the rotation hitch: `connector 8 0 8` into `models/block`, then `node art/ConnectorModels.js`; the glass comes from `art/ConnectorTextures.java`.
   The paper and the leather of the menus come from `art/MenuTextures.java` into `textures/gui/menu`.
3. Textures: `java art/ToolTextures.java src/main/resources/assets/schematica/textures/item` and `java art/StationTextures.java src/main/resources/assets/schematica/textures/block`, the same with `art/CableTextures.java` and `art/FrameTextures.java`

The JSON models load the OBJ files with `neoforge:obj`.
