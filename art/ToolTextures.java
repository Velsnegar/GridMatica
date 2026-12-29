import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Paints the 16x16 textures of the wrench, the staff and the speed upgrades in the colors of the book. java art/ToolTextures.java <directory> */
public class ToolTextures {
    interface Paint {
        int at(int x, int y, Random random);
    }

    public static void main(final String[] args) throws Exception {
        final int[] metal = {0x454445, 0x50504F, 0x50504F, 0x50504F};
        final int[] wood = {0x3D2716, 0x352214, 0x3D2716, 0x20140C, 0x3D2716, 0x352214};
        write(args[0], "tool_metal", (x, y, random) -> metal[random.nextInt(metal.length)]);
        // Vertical ribs, for the edge of the nut and the collars.
        write(args[0], "tool_gold", (x, y, random) -> y == 15 ? 0x8C7041 : x % 2 == 0 ? 0xDCAD39 : 0xB8913C);
        // A strap wound around the grip: light above, seam below.
        write(args[0], "tool_leather", (x, y, random) -> switch ((y + x % 8 / 4) % 3) {
            case 0 -> 0x754322;
            case 1 -> random.nextBoolean() ? 0x4A2814 : 0x5E3519;
            default -> 0x29160A;
        });
        // Long grain, with a knot here and there.
        write(args[0], "tool_wood", (x, y, random) -> random.nextInt(9) == 0 ? 0x20140C : wood[(x + (y / 5)) % wood.length]);
        // For the speed upgrades: gears, unlit studs and the core of the last one.
        write(args[0], "upgrade_gear", (x, y, random) -> random.nextInt(3) == 0 ? 0x7C7C7A : 0x8A8A88);
        write(args[0], "upgrade_dark", (x, y, random) -> 0x18181B);
        write(args[0], "upgrade_glow", (x, y, random) -> random.nextInt(3) == 0 ? 0xFFD75A : 0xFFB02E);
        // Facets of the emerald.
        write(args[0], "tool_emerald", (x, y, random) -> (x + y) % 4 == 0 ? 0x7BF5A6 : (x + y) % 4 == 1 ? 0x41F384 : (x + y) % 4 == 2 ? 0x17DD62 : 0x00AA2C);
    }

    private static void write(final String directory, final String name, final Paint paint) throws Exception {
        final Random random = new Random(7);
        final BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                image.setRGB(x, y, paint.at(x, y, random));
            }
        }
        ImageIO.write(image, "png", new File(directory, name + ".png"));
    }
}
