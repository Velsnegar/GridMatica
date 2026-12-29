import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Paints the 16x16 textures of the printer's structure, which is dark metal in every look. java art/FrameTextures.java <directory> */
public class FrameTextures {
    interface Paint {
        int at(int x, int y, Random random);
    }

    public static void main(final String[] args) throws Exception {
        noise(args[0], "metal", 0x363638, 0x363638, 0x303033);
        noise(args[0], "edge", 0x5C5C5B, 0x5C5C5B, 0x50504F);
        noise(args[0], "bolt", 0x232326, 0x232326, 0x2A2A2D);
        noise(args[0], "line", 0x232326);
        noise(args[0], "gear", 0x6E6E6C, 0x6E6E6C, 0x5C5C5B);
        // Between the edges of a beam, 5 pixels wide: rivets.
        write(args[0], "web", (x, y, random) -> x == 2 && y % 4 == 1 ? 0x6E6E6C : x == 2 && y % 4 == 2 ? 0x18181B : random.nextInt(3) == 0 ? 0x2A2A2D : 0x2E2E31);
    }

    private static void noise(final String directory, final String name, final int... colors) throws Exception {
        write(directory, name, (x, y, random) -> colors[random.nextInt(colors.length)]);
    }

    private static void write(final String directory, final String name, final Paint paint) throws Exception {
        final Random random = new Random(7);
        final BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                image.setRGB(x, y, paint.at(x, y, random));
            }
        }
        ImageIO.write(image, "png", new File(directory, "print_frame_" + name + ".png"));
    }
}
