package com.github.lunatrius.schematica.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;

class BlockSettingsTest {
    private static CompoundTag parse(final String text) throws Exception {
        return TagParser.parseTag(text);
    }

    @Test
    void keepsSettings() throws Exception {
        for (final String text : new String[] { "{redstoneMode:2}", "{Speed:64.0f}", "{side_config:{north:1b,up:\"push\"}}", "{filterMode:\"whitelist\",Priority:3}", "{sides:[1,2,3]}", "{RedstoneControl:1b}" }) {
            assertEquals(parse(text), BlockSettings.onlySettings(parse(text)));
        }
    }

    @Test
    void leavesOutWhatIsWorthSomething() throws Exception {
        for (final String text : new String[] { "{Items:[{id:\"minecraft:diamond\",count:64}]}", "{energy:1000}", "{Owner:[I;1,2,3,4]}", "{inputItems:[]}", "{outputTank:{Amount:4}}", "{filter:{id:\"minecraft:diamond\",count:1}}",
                "{config:{inventory:{Size:3}}}", "{input:[{id:\"minecraft:diamond\"}]}", "{settings:{a:{b:{c:{d:{e:{f:{g:{h:{i:1}}}}}}}}}}", "{modeXp:3}", "{unknown:1}" }) {
            assertTrue(BlockSettings.onlySettings(parse(text)).isEmpty(), text);
        }
    }

    @Test
    void doesNotSendTooMuch() throws Exception {
        assertEquals(parse("{Speed:1}"), BlockSettings.toSend(parse("{id:\"a:b\",x:1,y:2,z:3,Speed:1}")));
        assertNull(BlockSettings.toSend(parse("{id:\"a:b\",x:1,y:2,z:3}")));
        final CompoundTag large = new CompoundTag();
        large.putByteArray("mode", new byte[1 << 20]);
        assertNull(BlockSettings.toSend(large));
    }
}
