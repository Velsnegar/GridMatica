// Writes the models and block states of the cables. node art/CableStates.js, from the root of the project
const fs = require('fs');
const assets = 'src/main/resources/assets/schematica/';
const write = (name, value) => fs.writeFileSync(assets + name + '.json', value + '\n');
const texture = name => 'schematica:block/print_cable_' + name;
const materials = skin => Object.fromEntries([['particle', 'core'], ['core', 'core'], ['tube', 'tube'], ['line', 'line'], ['ring', 'ring'], ['plate', 'plate']]
    .map(([key, name]) => [key, texture(name + skin)]));
const model = (file, skin, more) => JSON.stringify({ parent: 'minecraft:block/block', loader: 'neoforge:obj', model: `schematica:models/${file}.obj`, flip_v: true,
    render_type: 'minecraft:solid', textures: materials(skin), ...more }, null, 2);
const skins = { industrial: '', futuristic: '_futuristic' };
for (const skin of Object.values(skins)) {
    for (const piece of ['core', 'side', 'flange', 'rcore', 'rside', 'rstep', 'rdock', 'rclimb', 'rup']) {
        write(`models/block/print_cable_${piece}${skin}`, model('block/print_cable_' + piece, skin));
    }
    for (const piece of ['rside', 'rstep', 'rdock', 'rclimb']) {
        write(`models/block/print_cable_${piece}_rolled${skin}`, model('block/print_cable_' + piece + '_rolled', skin));
    }
}
// Turning a block model cannot roll it, so these lie on the east wall already.
for (const piece of ['rside', 'rstep', 'rdock', 'rclimb']) {
    const file = assets + 'models/block/print_cable_' + piece;
    fs.writeFileSync(file + '_rolled.obj', fs.readFileSync(file + '.obj', 'utf8')
        .replace(/^v (\S+) (\S+) /gm, (line, x, y) => `v ${(1 - y).toFixed(6)} ${x} `)
        .replace(/^vn (\S+) (\S+) /gm, (line, x, y) => `vn ${(-y).toFixed(6)} ${x} `));
}
write('models/item/print_cable', model('item/print_cable_item', '', { display: { gui: { rotation: [30, 225, 0], scale: [0.9, 0.9, 0.9] } } }));

// CableModel turns the pieces and puts them together.
write('models/block/print_cable', JSON.stringify({ parent: 'minecraft:block/block', loader: 'schematica:cable', textures: { particle: texture('core') } }, null, 2));
for (const block of ['print_cable', 'print_cable_relief']) {
    write('blockstates/' + block, JSON.stringify({ variants: { '': { model: 'schematica:block/print_cable' } } }, null, 2));
}
