import java.nio.file.*;
import java.util.*;

/**
 * Makes the OBJ of Sculta ready for the neoforge:obj loader, without touching the shapes: pixels to blocks, Z up to Y up,
 * one file per moving piece, materials (Sculta writes none, and the loader skips faces without one) and one texture pixel per model pixel.
 * java art/ObjFinish.java <raw.obj> <output directory> <name> <shift x> <shift y> <shift z>
 */
public class ObjFinish {
    record Part(String name, List<int[]> faces) {}

    public static void main(final String[] args) throws Exception {
        final List<double[]> points = new ArrayList<>();
        final List<Part> parts = new ArrayList<>();
        for (final String line : Files.readAllLines(Path.of(args[0]))) {
            final String[] word = line.trim().split("\\s+");
            switch (word[0]) {
                case "o" -> parts.add(new Part(word[1], new ArrayList<>()));
                case "v" -> points.add(new double[] {Double.parseDouble(word[1]) + Double.parseDouble(args[3]),
                        Double.parseDouble(word[3]) + Double.parseDouble(args[4]), -Double.parseDouble(word[2]) + Double.parseDouble(args[5])});
                case "f" -> parts.getLast().faces.add(Arrays.stream(word).skip(1).mapToInt(x -> Integer.parseInt(x.split("/")[0]) - 1).toArray());
                default -> {}
            }
        }
        final Map<String, List<Part>> files = new TreeMap<>();
        for (final Part part : parts) {
            files.computeIfAbsent(part.name.substring(0, part.name.indexOf('_')), x -> new ArrayList<>()).add(part);
        }
        for (final var file : files.entrySet()) {
            write(Path.of(args[1]), args[2] + "_" + file.getKey(), file.getValue(), points);
        }
    }

    private static void write(final Path directory, final String name, final List<Part> parts, final List<double[]> points) throws Exception {
        final StringBuilder obj = new StringBuilder("# Sculta geometry, finished by art/ObjFinish.java\nmtllib " + name + ".mtl\n");
        final StringBuilder mtl = new StringBuilder();
        final Set<String> materials = new TreeSet<>();
        int count = 0;
        int faces = 0;
        for (final Part part : parts) {
            final String material = part.name.substring(part.name.indexOf('_') + 1);
            if (materials.add(material)) {
                mtl.append("newmtl ").append(material).append("\nKd 1 1 1\nmap_Kd #").append(material).append("\n\n");
            }
            final double[] low = {1e9, 1e9, 1e9};
            final double[] high = {-1e9, -1e9, -1e9};
            part.faces.stream().flatMapToInt(Arrays::stream).forEach(i -> {
                for (int a = 0; a < 3; a++) {
                    low[a] = Math.min(low[a], points.get(i)[a]);
                    high[a] = Math.max(high[a], points.get(i)[a]);
                }
            });
            obj.append("o ").append(part.name).append("\nusemtl ").append(material).append('\n');
            for (final int[] whole : part.faces) {
                for (final int[] face : split(whole, points)) {
                    final double[] n = normal(face, points);
                    final int axis = Math.abs(n[1]) > 0.707 ? 1 : Math.abs(n[0]) > Math.abs(n[2]) ? 0 : 2;
                    final int across = axis == 0 ? 2 : 0;
                    final int up = axis == 1 ? 2 : 1;
                    if (high[across] - low[across] > 16 || high[up] - low[up] > 16) {
                        throw new IllegalStateException(part.name + " is larger than its texture");
                    }
                    final StringBuilder f = new StringBuilder("f");
                    for (final int i : face) {
                        final double[] p = points.get(i);
                        obj.append(String.format(Locale.ROOT, "v %.6f %.6f %.6f%n", p[0] / 16, p[1] / 16, p[2] / 16).replace("\r", ""));
                        obj.append(String.format(Locale.ROOT, "vt %.6f %.6f%n", (p[across] - low[across]) / 16, (p[up] - low[up]) / 16).replace("\r", ""));
                        count++;
                        f.append(' ').append(count).append('/').append(count).append('/').append(faces + 1);
                    }
                    obj.append(String.format(Locale.ROOT, "vn %.6f %.6f %.6f%n", n[0], n[1], n[2]).replace("\r", "")).append(f).append('\n');
                    faces++;
                }
            }
        }
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(name + ".obj"), obj);
        Files.writeString(directory.resolve(name + ".mtl"), mtl);
        System.out.println(name + ": " + faces + " faces, " + materials);
    }

    /** The loader only looks at the first four corners of a face. */
    private static List<int[]> split(final int[] face, final List<double[]> points) {
        if (face.length <= 4) {
            return List.of(face);
        }
        final double[] whole = normal(face, points);
        final List<int[]> result = new ArrayList<>();
        for (int i = 1; i + 1 < face.length; i += 2) {
            final int[] piece = i + 2 < face.length ? new int[] {face[0], face[i], face[i + 1], face[i + 2]} : new int[] {face[0], face[i], face[i + 1]};
            final double[] n = normal(piece, points);
            if (n[0] * whole[0] + n[1] * whole[1] + n[2] * whole[2] < 0.99) {
                throw new IllegalStateException("hollow face, cut it in Sculta");
            }
            result.add(piece);
        }
        return result;
    }

    private static double[] normal(final int[] face, final List<double[]> points) {
        final double[] n = new double[3];
        for (int i = 0; i < face.length; i++) {
            final double[] a = points.get(face[i]);
            final double[] b = points.get(face[(i + 1) % face.length]);
            n[0] += (a[1] - b[1]) * (a[2] + b[2]);
            n[1] += (a[2] - b[2]) * (a[0] + b[0]);
            n[2] += (a[0] - b[0]) * (a[1] + b[1]);
        }
        final double length = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        return new double[] {n[0] / length, n[1] / length, n[2] / length};
    }
}
