import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Paints the 16x16 textures of the station. java art/StationTextures.java <directory>
 * The two futuristic screens are older than this and not painted here. The front is seen from the north, so they are mirrored.
 */
public class StationTextures {
    interface Paint {
        int at(int x, int y, int frame, Random random);
    }

    public static void main(final String[] args) throws Exception {
        // The book: leather, dark wood, gold and dark metal.
        final int[] leather = {0x6B3C1E, 0x6B3C1E, 0x754322, 0x5C331A};
        final int[] wood = {0x3D2716, 0x3D2716, 0x352214, 0x352214, 0x2A1A10};
        noise(args[0], "industrial_panel", leather);
        noise(args[0], "industrial_wood", wood);
        noise(args[0], "industrial_gold", 0xDCAD39, 0xDCAD39, 0xCB9E36);
        noise(args[0], "industrial_emblem", 0x8C7041, 0x8C7041, 0x7D6339);
        noise(args[0], "industrial_metal", 0x363638, 0x363638, 0x454445);
        corner(args[0], "industrial_corner", 0xDCAD39, 0xEFC95C, 0x8C7041);
        final int[] fire = {0xFF6A1A, 0xFFB02E, 0xE0480F, 0xFFD75A};
        write(args[0], "industrial_screen", 1, 0, (x, y, frame, random) -> random.nextInt(4) == 0 ? 0x2C2C2F : 0x232326);
        // Fire behind the cog, hotter at the bottom.
        write(args[0], "industrial_screen_on", 4, 4, (x, y, frame, random) -> y >= 13 || random.nextInt(16 - 9) < y - 9 ? fire[random.nextInt(4)] : 0x5A1F0C);

        final int[] white = {0xEEF1F6, 0xEEF1F6, 0xE8ECF3};
        noise(args[0], "futuristic_white", white);
        noise(args[0], "futuristic_panel", 0xD3D9E3, 0xD3D9E3, 0xCCD3DE);
        noise(args[0], "futuristic_gray", 0x8D96A8, 0x8D96A8, 0x868FA1);
        noise(args[0], "futuristic_cyan", 0x36D3F0, 0x36D3F0, 0x5BE0F7);
        corner(args[0], "futuristic_corner", 0xC3CAD6, 0xFFFFFF, 0x36D3F0);

        noise(args[0], "lamp_off", 0x18181B);
        noise(args[0], "lamp_green", 0x3BFF62);
        blink(args[0], "lamp_yellow", 0xFFD22E, 0x3A300D);
        blink(args[0], "lamp_red", 0xFF3228, 0x3A100D);
    }

    private static void noise(final String directory, final String name, final int... colors) throws Exception {
        write(directory, name, 1, 0, (x, y, frame, random) -> colors[random.nextInt(colors.length)]);
    }

    /** Lit and dark, half a second each. */
    private static void blink(final String directory, final String name, final int lit, final int dark) throws Exception {
        write(directory, name, 2, 10, (x, y, frame, random) -> frame == 0 ? lit : dark);
    }

    /** A plate of 3x3 pixels in every corner, with a rivet in the middle. */
    private static void corner(final String directory, final String name, final int plate, final int edge, final int rivet) throws Exception {
        write(directory, name, 1, 0, (x, y, frame, random) -> {
            final int fromSide = Math.min(x, 15 - x);
            final int fromEnd = Math.min(y, 15 - y);
            return fromSide == 1 && fromEnd == 1 ? rivet : fromSide == 0 || fromEnd == 0 ? edge : plate;
        });
    }

    private static void write(final String directory, final String name, final int frames, final int time, final Paint paint) throws Exception {
        final Random random = new Random(7);
        final BufferedImage image = new BufferedImage(16, 16 * frames, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16 * frames; y++) {
            for (int x = 0; x < 16; x++) {
                image.setRGB(x, y, paint.at(x, y % 16, y / 16, random));
            }
        }
        final File file = new File(directory, "print_station_" + name + ".png");
        ImageIO.write(image, "png", file);
        if (frames > 1) {
            Files.writeString(file.toPath().resolveSibling(file.getName() + ".mcmeta"), "{ \"animation\": { \"frametime\": " + time + " } }\n");
        }
    }
}
