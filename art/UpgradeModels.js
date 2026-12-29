// Writes the item models of the speed upgrades. node art/UpgradeModels.js, from the root of the project
const fs = require('fs');
const block = name => 'schematica:block/print_station_' + name;
const textures = {
    particle: block('industrial_panel'), gear: 'schematica:item/upgrade_gear', dark: 'schematica:item/upgrade_dark',
    leather: block('industrial_panel'), metal: block('industrial_metal'), gold: block('industrial_gold'), glow: 'schematica:item/upgrade_glow',
};
const display = {
    gui: { rotation: [8, -18, 0], scale: [0.98, 0.98, 0.98] },
    ground: { translation: [0, 2, 0], scale: [0.5, 0.5, 0.5] },
    fixed: { rotation: [0, 180, 0], scale: [1, 1, 1] },
    head: { rotation: [0, 180, 0], translation: [0, 13, 7] },
    thirdperson_righthand: { rotation: [-75, 0, 0], translation: [0, 3.5, 0.5], scale: [0.5, 0.5, 0.5] },
    thirdperson_lefthand: { rotation: [-75, 0, 0], translation: [0, 3.5, 0.5], scale: [0.5, 0.5, 0.5] },
    firstperson_righthand: { rotation: [0, -15, 0], translation: [1.13, 3.2, 1.13], scale: [0.4, 0.4, 0.4] },
    firstperson_lefthand: { rotation: [0, 15, 0], translation: [1.13, 3.2, 1.13], scale: [0.4, 0.4, 0.4] },
};
[...'abcde'].forEach((level, i) => fs.writeFileSync(`src/main/resources/assets/schematica/models/item/speed_upgrade_${i + 1}.json`, JSON.stringify({
    loader: 'neoforge:obj', model: `schematica:models/item/speed_upgrade_${level}.obj`, flip_v: true, render_type: 'minecraft:cutout', automatic_culling: false,
    gui_light: 'front', textures, display,
}, null, 2) + '\n'));
