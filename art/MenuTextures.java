import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Paints the paper and the leather of the menus. Both can be repeated. java art/MenuTextures.java <directory> */
public class MenuTextures {
    private static final int SIZE = 128;

    public static void main(final String[] args) throws Exception {
        ImageIO.write(paint(0xEDE3C8, 3, 3, 0.012, 11), "png", new File(args[0], "paper.png"));
        ImageIO.write(paint(0x5A331A, 6, 7, 0.03, 12), "png", new File(args[0], "leather.png"));
        ImageIO.write(stain(48, 13), "png", new File(args[0], "stain.png"));
    }

    /** One color with large soft spots, fine grain and a few dark dots. */
    private static BufferedImage paint(final int color, final double spots, final double grain, final double dots, final long seed) {
        final Random random = new Random(seed);
        final double[][] large = new double[8][8];
        for (final double[] row : large) {
            for (int i = 0; i < row.length; i++) {
                row[i] = random.nextGaussian() * spots;
            }
        }
        final BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                final double u = x / 16.0;
                final double v = y / 16.0;
                final int i = (int) u;
                final int j = (int) v;
                final double top = mix(large[j][i], large[j][(i + 1) % 8], u - i);
                final double bottom = mix(large[(j + 1) % 8][i], large[(j + 1) % 8][(i + 1) % 8], u - i);
                final double light = mix(top, bottom, v - j) + (random.nextDouble() - 0.5) * 2 * grain - (random.nextDouble() < dots ? 14 : 0);
                image.setRGB(x, y, shade(color, light));
            }
        }
        return image;
    }

    private static double mix(final double a, final double b, final double t) {
        return a + (b - a) * t * t * (3 - 2 * t);
    }

    private static int shade(final int color, final double light) {
        int result = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            result = result << 8 | (int) Math.clamp((color >> shift & 0xFF) + light, 0, 255);
        }
        return result;
    }

    /** The ring that a cup leaves. */
    private static BufferedImage stain(final int size, final long seed) {
        final Random random = new Random(seed);
        final double a = random.nextDouble() * 6;
        final double b = random.nextDouble() * 6;
        final BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                final double dx = x + 0.5 - size / 2.0;
                final double dy = y + 0.5 - size / 2.0;
                final double angle = Math.atan2(dy, dx);
                final double edge = size * 0.42 + 1.6 * Math.sin(3 * angle + a) + 1.1 * Math.sin(5 * angle + b);
                final double inside = edge - Math.hypot(dx, dy);
                final int alpha = inside < 0 ? 0 : inside < 1.5 ? 0x34 : inside < 3 ? 0x20 : 0x10;
                image.setRGB(x, y, alpha << 24 | 0x8A6A3A);
            }
        }
        return image;
    }
}
