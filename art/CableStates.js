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
// Block states cannot roll a model, so these lie on the east wall already.
for (const piece of ['rside', 'rstep', 'rdock', 'rclimb']) {
    const file = assets + 'models/block/print_cable_' + piece;
    fs.writeFileSync(file + '_rolled.obj', fs.readFileSync(file + '.obj', 'utf8')
        .replace(/^v (\S+) (\S+) /gm, (line, x, y) => `v ${(1 - y).toFixed(6)} ${x} `)
        .replace(/^vn (\S+) (\S+) /gm, (line, x, y) => `vn ${(-y).toFixed(6)} ${x} `));
}
write('models/item/print_cable', model('item/print_cable_item', '', { display: { gui: { rotation: [30, 225, 0], scale: [0.9, 0.9, 0.9] } } }));

const vectors = { down: [0, -1, 0], up: [0, 1, 0], north: [0, 0, -1], south: [0, 0, 1], west: [-1, 0, 0], east: [1, 0, 0] };
const names = Object.keys(vectors);
const name = v => names.find(n => vectors[n].every((x, i) => x === v[i] || x + v[i] === 0 && x === 0));
const turnX = ([x, y, z]) => [x, z, -y]; // north to down
const turnY = ([x, y, z]) => [-z, y, x]; // north to east
const turned = (direction, x, y) => {
    let v = vectors[direction];
    for (let i = 0; i < x; i += 90) v = turnX(v);
    for (let i = 0; i < y; i += 90) v = turnY(v);
    return name(v);
};
const find = (test, rolls) => {
    for (const roll of rolls) for (const x of [0, 90, 180, 270]) for (const y of [0, 90, 180, 270]) if (test(roll, x, y)) return { roll, x, y };
    throw new Error('no such turn');
};
const lines = [];
const add = (when, piece, skin, x, y) => lines.push(JSON.stringify({ when, apply: { model: texture(piece + skins[when.skin]), x, y } }));
const save = file => { write('blockstates/' + file, '{ "multipart": [\n  ' + lines.join(',\n  ') + '\n] }'); lines.length = 0; };

for (const skin in skins) {
    add({ skin }, 'core', skin, 0, 0);
    for (const direction of names) {
        const { x, y } = find((roll, x, y) => turned('north', x, y) === direction, ['']);
        add({ skin, [direction]: 'true|end' }, 'side', skin, x, y);
        add({ skin, [direction]: 'end' }, 'flange', skin, x, y);
    }
}
save('print_cable');

for (const skin in skins) {
    for (const mount of names) {
        const flat = find((roll, x, y) => turned('down', x, y) === mount, ['']);
        add({ skin, facing: mount }, 'rcore', skin, flat.x, flat.y);
        add({ skin, facing: mount, away: 'true' }, 'rup', skin, flat.x, flat.y);
        const axis = names.indexOf(mount) >> 1;
        names.filter((n, i) => i >> 1 !== axis).forEach((side, i) => {
            const { roll, x, y } = find((roll, x, y) => turned(roll ? 'east' : 'down', x, y) === mount && turned('north', x, y) === side, ['', '_rolled']);
            const key = ['first', 'second', 'third', 'fourth'][i];
            add({ skin, facing: mount, [key]: 'flat' }, 'rside' + roll, skin, x, y);
            add({ skin, facing: mount, [key]: 'step' }, 'rstep' + roll, skin, x, y);
            add({ skin, facing: mount, [key]: 'dock' }, 'rdock' + roll, skin, x, y);
            add({ skin, facing: mount, [key]: 'climb' }, 'rclimb' + roll, skin, x, y);
        });
    }
}
save('print_cable_relief');
