import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Paints the 16x16 textures of the cables. java art/CableTextures.java <directory> */
public class CableTextures {
    public static void main(final String[] args) throws Exception {
        // The book: dark metal and gold.
        noise(args[0], "tube", 0x363638, 0x363638, 0x2E2E31);
        noise(args[0], "line", 0x50504F, 0x50504F, 0x454445);
        noise(args[0], "core", 0x454445, 0x454445, 0x3C3C3E);
        noise(args[0], "ring", 0xDCAD39, 0xDCAD39, 0xCB9E36);
        noise(args[0], "plate", 0x4A2814, 0x542F18, 0x4A2814);

        noise(args[0], "tube_futuristic", 0xD3D9E3, 0xD3D9E3, 0xC9D0DB);
        noise(args[0], "line_futuristic", 0x36D3F0, 0x36D3F0, 0x5BE0F7);
        noise(args[0], "core_futuristic", 0xEEF1F6, 0xEEF1F6, 0xE4E9F0);
        noise(args[0], "ring_futuristic", 0x8D96A8, 0x8D96A8, 0x868FA1);
        noise(args[0], "plate_futuristic", 0xEEF1F6, 0xEEF1F6, 0xE4E9F0);
    }

    private static void noise(final String directory, final String name, final int... colors) throws Exception {
        final Random random = new Random(7);
        final BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                image.setRGB(x, y, colors[random.nextInt(colors.length)]);
            }
        }
        ImageIO.write(image, "png", new File(directory, "print_cable_" + name + ".png"));
    }
}
