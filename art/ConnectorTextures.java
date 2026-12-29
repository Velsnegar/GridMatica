import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Paints the glass of the liquid plug; the rest has the textures of the station. java art/ConnectorTextures.java <directory> */
public class ConnectorTextures {
    public static void main(final String[] args) throws Exception {
        write(args[0], "liquid_plug_glass", 0xFFFFFFFF);
        write(args[0], "liquid_plug_glass_futuristic", 0xFFBFF4FF);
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
