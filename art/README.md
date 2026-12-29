# Models

The shapes are made with [Sculta](https://github.com/wrong-nebula/sculta); the scripts are in `sculta/`.

1. Run the script in Sculta and export the whole scene as OBJ. One unit is one pixel, Z is up. Parts are called `<file>_<material>`, with `_<which>` behind if there are several.
2. `java art/ObjFinish.java <raw.obj> src/main/resources/assets/schematica/models/item wrench 7 0.25 8`
   For the staff: `staff 8 -4 8`. Sculta writes neither materials nor pixel-aligned UV. This adds both, turns Y up, scales to blocks and splits the moving pieces into files. The shapes stay the same.
   For the station: export both scripts, then `java art/ObjFinish.java <raw.obj> src/main/resources/assets/schematica/models/block print_station 8 0 8` for each. Faces hidden inside of boxes are left out.
3. Textures: `java art/ToolTextures.java src/main/resources/assets/schematica/textures/item` and `java art/StationTextures.java src/main/resources/assets/schematica/textures/block`

The JSON models load the OBJ files with `neoforge:obj`.
