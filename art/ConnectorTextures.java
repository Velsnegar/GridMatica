import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Paints the glass of the liquid plug, and its dark metals and leather; the rest has the textures of the station. java art/ConnectorTextures.java <directory> */
public class ConnectorTextures {
    public static void main(final String[] args) throws Exception {
        write(args[0], "liquid_plug_glass", 0xFFFFFFFF);
        write(args[0], "liquid_plug_glass_futuristic", 0xFFBFF4FF);
        noise(args[0], "connector_iron", 0x454445, 0x454445, 0x50504F, 0x3E3E40);
        noise(args[0], "connector_brass", 0x66512E, 0x66512E, 0x5A4728);
        noise(args[0], "connector_leather", 0x4A2814, 0x4A2814, 0x3F2211);
    }

    private static void noise(final String directory, final String name, final int... colors) throws Exception {
        final BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        final Random random = new Random(name.hashCode());
        for (int i = 0; i < 256; i++) {
            image.setRGB(i % 16, i / 16, 0xFF000000 | colors[random.nextInt(colors.length)]);
        }
        ImageIO.write(image, "png", new File(directory, name + ".png"));
    }

    /** A pane is up to 8 pixels large, and starts in the lower left corner. */
    private static void write(final String directory, final String name, final int color) throws Exception {
        final BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 3; i++) {
            image.setRGB(1 + i, 12 - i, color);
        }
        image.setRGB(3, 12, color);
        image.setRGB(4, 11, color);
        ImageIO.write(image, "png", new File(directory, name + ".png"));
    }
}
