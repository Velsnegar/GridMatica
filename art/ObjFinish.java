import java.nio.file.*;
import java.util.*;

/**
 * Makes the OBJ of Sculta ready for the neoforge:obj loader, without touching the shapes: pixels to blocks, Z up to Y up,
 * one file per moving piece, no faces that are inside of another box, materials (Sculta writes none, and the loader skips faces without one) and one texture pixel per model pixel.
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
            write(Path.of(args[1]), args[2] + (file.getKey().equals(args[2]) ? "" : "_" + file.getKey()), file.getValue(), points);
        }
    }

    private static void write(final Path directory, final String name, final List<Part> parts, final List<double[]> points) throws Exception {
        final StringBuilder obj = new StringBuilder("# Sculta geometry, finished by art/ObjFinish.java\nmtllib " + name + ".mtl\n");
        final StringBuilder mtl = new StringBuilder();
        final Set<String> materials = new TreeSet<>();
        final List<double[][]> boxes = boxes(parts, points);
        int count = 0;
        int faces = 0;
        for (final Part part : parts) {
            final String material = part.name.split("_")[1];
            if (materials.add(material)) {
                mtl.append("newmtl ").append(material).append("\nKd 1 1 1\n").append(material.equals("glow") ? "Ka 1 1 1\n" : "").append("map_Kd #").append(material).append("\n\n");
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
            for (final int[] face : join(part.faces.stream().flatMap(whole -> split(whole, points).stream()).toList(), points)) {
                final double[] n = normal(face, points);
                if (!isHidden(face, n, boxes, points)) {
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

    /** The parts, or pieces of a part, that are plain boxes. */
    private static List<double[][]> boxes(final List<Part> parts, final List<double[]> points) {
        final List<double[][]> result = new ArrayList<>();
        for (final Part part : parts) {
            final List<Set<Integer>> pieces = new ArrayList<>();
            for (final int[] face : part.faces) {
                final Set<Integer> piece = new TreeSet<>(Arrays.stream(face).boxed().toList());
                pieces.removeIf(other -> !Collections.disjoint(piece, other) && piece.addAll(other) | true);
                pieces.add(piece);
            }
            for (final Set<Integer> piece : pieces) {
                final double[] low = {1e9, 1e9, 1e9};
                final double[] high = {-1e9, -1e9, -1e9};
                for (final int i : piece) {
                    for (int a = 0; a < 3; a++) {
                        low[a] = Math.min(low[a], points.get(i)[a]);
                        high[a] = Math.max(high[a], points.get(i)[a]);
                    }
                }
                if (piece.size() == 8 && piece.stream().map(points::get).allMatch(p -> {
                    for (int a = 0; a < 3; a++) {
                        if (Math.min(p[a] - low[a], high[a] - p[a]) > 1e-6) {
                            return false;
                        }
                    }
                    return true;
                })) {
                    result.add(new double[][] {low, high});
                }
            }
        }
        return result;
    }

    /** Whether there is a box right in front of the whole face. */
    private static boolean isHidden(final int[] face, final double[] n, final List<double[][]> boxes, final List<double[]> points) {
        return boxes.stream().anyMatch(box -> Arrays.stream(face).mapToObj(points::get).allMatch(p -> {
            for (int a = 0; a < 3; a++) {
                final double front = p[a] + n[a] * 1e-3;
                if (front < box[0][a] - 1e-6 || front > box[1][a] + 1e-6) {
                    return false;
                }
            }
            return true;
        }));
    }

    /** The loader only looks at the first four corners of a face, so larger ones are cut into triangles, one ear after the other. */
    private static List<int[]> split(final int[] face, final List<double[]> points) {
        if (face.length <= 4) {
            return List.of(face);
        }
        final double[] whole = normal(face, points);
        final List<Integer> left = new ArrayList<>(Arrays.stream(face).boxed().toList());
        final List<int[]> result = new ArrayList<>();
        while (left.size() > 3) {
            boolean found = false;
            for (int i = 0; i < left.size() && !found; i++) {
                final int[] ear = {left.get(i), left.get((i + 1) % left.size()), left.get((i + 2) % left.size())};
                if (turn(ear[0], ear[1], ear[2], whole, points) > 1e-9 && left.stream().noneMatch(p -> p != ear[0] && p != ear[1] && p != ear[2]
                        && turn(ear[0], ear[1], p, whole, points) >= 0 && turn(ear[1], ear[2], p, whole, points) >= 0 && turn(ear[2], ear[0], p, whole, points) >= 0)) {
                    result.add(ear);
                    left.remove((i + 1) % left.size());
                    found = true;
                }
            }
            if (!found) {
                throw new IllegalStateException("cannot cut a face");
            }
        }
        result.add(left.stream().mapToInt(Integer::intValue).toArray());
        return result;
    }

    /** Two triangles side by side in the same plane become one face with four corners, which is half the work for the game. */
    private static List<int[]> join(final List<int[]> faces, final List<double[]> points) {
        final List<int[]> left = new ArrayList<>(faces);
        final List<int[]> result = new ArrayList<>();
        while (!left.isEmpty()) {
            int[] face = left.removeFirst();
            for (int k = 0; k < left.size() && face.length == 3; k++) {
                final int[] both = left.get(k).length == 3 ? joined(face, left.get(k), points) : null;
                if (both != null) {
                    face = both;
                    left.remove(k);
                }
            }
            result.add(face);
        }
        return result;
    }

    private static int[] joined(final int[] one, final int[] other, final List<double[]> points) {
        final double[] n = normal(one, points);
        final double[] m = normal(other, points);
        if (n[0] * m[0] + n[1] * m[1] + n[2] * m[2] < 0.99999) {
            return null;
        }
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (one[i] == other[(j + 1) % 3] && one[(i + 1) % 3] == other[j]) {
                    final int[] all = {one[i], other[(j + 2) % 3], one[(i + 1) % 3], one[(i + 2) % 3]};
                    for (int c = 0; c < 4; c++) {
                        if (turn(all[c], all[(c + 1) % 4], all[(c + 2) % 4], n, points) < 1e-6) {
                            return null;
                        }
                    }
                    return all;
                }
            }
        }
        return null;
    }

    /** Positive if the three points turn the same way as the face. */
    private static double turn(final int a, final int b, final int c, final double[] n, final List<double[]> points) {
        final double[] p = points.get(a);
        final double[] q = points.get(b);
        final double[] r = points.get(c);
        final double[] u = {q[0] - p[0], q[1] - p[1], q[2] - p[2]};
        final double[] v = {r[0] - p[0], r[1] - p[1], r[2] - p[2]};
        return (u[1] * v[2] - u[2] * v[1]) * n[0] + (u[2] * v[0] - u[0] * v[2]) * n[1] + (u[0] * v[1] - u[1] * v[0]) * n[2];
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
