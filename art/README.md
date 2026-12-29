# Models

The shapes are made with [Sculta](https://github.com/wrong-nebula/sculta); the scripts are in `sculta/`.

1. Run the script in Sculta and export the whole scene as OBJ. One unit is one pixel, Z is up. Parts are called `<file>_<material>`.
2. `java art/ObjFinish.java <raw.obj> src/main/resources/assets/schematica/models/item wrench 7 0.25 8`
   Sculta writes neither materials nor pixel-aligned UV. This adds both, turns Y up, scales to blocks and splits the moving pieces into files. The shapes stay the same.
3. Textures: `java art/WrenchTextures.java src/main/resources/assets/schematica/textures/item`

The JSON models load the OBJ files with `neoforge:obj`.
