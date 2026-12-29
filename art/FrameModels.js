// Writes the models of the structure's pieces. node art/FrameModels.js, from the root of the project
const fs = require('fs');
const models = 'src/main/resources/assets/schematica/models/block/';
const texture = name => `schematica:block/print_frame_${name}`;
for (const piece of ['beam', 'brace', 'rail', 'rack', 'arm', 'rope', 'joint', 'cuff', 'foot', 'trolley', 'gear', 'head', 'nozzle', 'weight']) {
    const used = [...fs.readFileSync(`${models}print_frame_${piece}.mtl`, 'utf8').matchAll(/newmtl (\w+)/g)].map(match => match[1]);
    fs.writeFileSync(`${models}print_frame_${piece}.json`, JSON.stringify({ loader: 'neoforge:obj', model: `schematica:models/block/print_frame_${piece}.obj`,
        flip_v: true, automatic_culling: false, textures: Object.fromEntries([['particle', texture('metal')], ...used.map(name => [name, texture(name)])]) }, null, 2) + '\n');
}
