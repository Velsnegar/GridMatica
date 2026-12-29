// Writes the models of the liquid plug and the rotation hitch. node art/ConnectorModels.js, from the root of the project
const fs = require('fs');
const station = name => 'schematica:block/print_station_' + name;
const looks = {
    '': { wood: 'industrial_wood', panel: 'industrial_panel', emblem: 'industrial_emblem', metal: 'industrial_metal', gold: 'industrial_gold', symbol: 'industrial_gold', dark: 'lamp_off' },
    _futuristic: { wood: 'futuristic_white', panel: 'futuristic_panel', emblem: 'futuristic_gray', metal: 'futuristic_white', gold: 'futuristic_gray', symbol: 'futuristic_cyan', dark: 'futuristic_screen' },
};
const write = (name, value) => fs.writeFileSync(`src/main/resources/assets/schematica/models/block/${name}.json`, JSON.stringify(value, null, 2) + '\n');
for (const look in looks) {
    const textures = Object.fromEntries(Object.entries(looks[look]).map(([key, value]) => [key, station(value)]));
    const model = (file, type, more) => ({
        parent: 'minecraft:block/block', loader: 'neoforge:obj', model: `schematica:models/block/connector_${file}.obj`, flip_v: true, render_type: 'minecraft:' + type,
        textures: { particle: textures.panel, ...textures, ...more },
    });
    write('liquid_plug' + look, model('plug', 'solid'));
    write('liquid_plug_window' + look, model('window', 'cutout', { glass: 'schematica:block/liquid_plug_glass' + look }));
    write('rotation_hitch' + look, model('hitch', 'solid'));
    write('rotation_hitch_shaft' + look, {
        loader: 'neoforge:composite', textures: { particle: textures.panel },
        children: { shaft: { parent: 'create:block/shaft_half' }, gear: model('gear', 'solid') },
    });
}
