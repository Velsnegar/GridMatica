import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Paints the 16x16 textures of the wrench in the colors of the book. java art/WrenchTextures.java <directory> */
public class WrenchTextures {
    public static void main(final String[] args) throws Exception {
        final int[] metal = {0x454445, 0x50504F, 0x50504F, 0x50504F};
        final int[] leather = {0x4A2814, 0x754322, 0x754322, 0x5E3519};
        final Random random = new Random(7);
        final BufferedImage[] all = new BufferedImage[3];
        for (int i = 0; i < 3; i++) {
            all[i] = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                all[0].setRGB(x, y, 0xFF000000 | metal[random.nextInt(metal.length)]);
                // Vertical ribs, for the edge of the nut and the collars.
                all[1].setRGB(x, y, 0xFF000000 | (y == 15 ? 0x8C7041 : x % 2 == 0 ? 0xDCAD39 : 0xB8913C));
                // A strap wound around the grip: light above, seam below.
                final int turn = (y + (x % 8) / 4) % 3;
                all[2].setRGB(x, y, 0xFF000000 | (turn == 0 ? 0x754322 : turn == 1 ? leather[random.nextInt(2) * 3] : 0x29160A));
            }
        }
        final String[] names = {"metal", "gold", "leather"};
        for (int i = 0; i < 3; i++) {
            ImageIO.write(all[i], "png", new File(args[0], "wrench_" + names[i] + ".png"));
        }
    }
}
