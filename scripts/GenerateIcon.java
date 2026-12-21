import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates the FAS-Mcp application icon (PNG/ICO/ICNS) for jpackage.
 * Run from the repository root: java scripts/GenerateIcon.java
 */
public final class GenerateIcon {

    static final int SIZE = 1024;
    static final Path OUT = Path.of("src", "main", "resources", "installer");

    private static final String[] FONT_CANDIDATES = {
        "/System/Library/Fonts/Helvetica.ttc",
        "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
        "/System/Library/Fonts/Supplemental/Arial.ttf",
        "C:/Windows/Fonts/arial.ttf",
        "C:/Windows/Fonts/calibri.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    };

    public static void main(String[] args) throws Exception {
        Files.createDirectories(OUT);
        BufferedImage img = baseIcon();
        ImageIO.write(img, "png", OUT.resolve("icon.png").toFile());
        writeIco(img);
        writeIcns(img);
        System.out.println("Icons written to " + OUT.toAbsolutePath());
    }

    static Font font(int size) {
        for (String path : FONT_CANDIDATES) {
            if (Files.exists(Path.of(path))) {
                try {
                    return Font.createFont(Font.TRUETYPE_FONT, Path.of(path).toFile())
                            .deriveFont((float) size);
                } catch (Exception ignored) {
                }
            }
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, size);
    }

    static Graphics2D graphics(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }

    /** Draws {@code text} in white, tight-bounds centered at (cx, cy). */
    static void drawCentered(Graphics2D g, String text, Font f, double cx, double cy) {
        Rectangle2D vb = f.createGlyphVector(g.getFontRenderContext(), text).getVisualBounds();
        float x = (float) (cx - vb.getX() - vb.getWidth() / 2);
        float y = (float) (cy - vb.getY() - vb.getHeight() / 2);
        g.setColor(Color.WHITE);
        g.setFont(f);
        g.drawString(text, x, y);
    }

    static BufferedImage baseIcon() {
        // Vertical gradient (top -> bottom).
        int[] top = {37, 99, 235};
        int[] bottom = {29, 78, 216};
        BufferedImage strip = new BufferedImage(1, SIZE, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < SIZE; y++) {
            double t = (double) y / (SIZE - 1);
            int r = (int) (top[0] + (bottom[0] - top[0]) * t);
            int gr = (int) (top[1] + (bottom[1] - top[1]) * t);
            int b = (int) (top[2] + (bottom[2] - top[2]) * t);
            strip.setRGB(0, y, (r << 16) | (gr << 8) | b);
        }

        BufferedImage scaled = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gs = graphics(scaled);
        gs.drawImage(strip, 0, 0, SIZE, SIZE, null);
        gs.dispose();

        // Rounded-square mask.
        float rad = SIZE * 0.22f;
        RoundRectangle2D.Float round =
                new RoundRectangle2D.Float(0, 0, SIZE, SIZE, 2 * rad, 2 * rad);
        BufferedImage mask = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D mg = graphics(mask);
        mg.setColor(Color.WHITE);
        mg.fill(round);
        mg.dispose();

        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = graphics(img);
        g.drawImage(scaled, 0, 0, null);
        g.setComposite(AlphaComposite.DstIn);
        g.drawImage(mask, 0, 0, null);
        g.setComposite(AlphaComposite.SrcOver);

        // Subtle inner highlight (stroke drawn inside the PIL bounding box).
        float inset = 5f; // half of the 10px stroke width
        float rad2 = SIZE * 0.20f;
        RoundRectangle2D.Float inner = new RoundRectangle2D.Float(
                24 + inset, 24 + inset, SIZE - 25 - 24 - 2 * inset,
                SIZE - 25 - 24 - 2 * inset, 2 * rad2, 2 * rad2);
        g.setStroke(new BasicStroke(10));
        g.setColor(new Color(255, 255, 255, 60));
        g.draw(inner);

        // "MCP" wordmark, visually centered, nudged 2% up like the PIL version.
        drawCentered(g, "MCP", font((int) (SIZE * 0.34)),
                SIZE / 2.0, SIZE / 2.0 - SIZE * 0.02);
        g.dispose();
        return img;
    }

    static BufferedImage resize(BufferedImage src, int size) {
        BufferedImage dst = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = graphics(dst);
        g.drawImage(src, 0, 0, size, size, null);
        g.dispose();
        return dst;
    }

    /** Writes a Vista+-style .ico: header + directory + PNG-encoded images. */
    static void writeIco(BufferedImage src) throws IOException {
        int[] sizes = {16, 24, 32, 48, 64, 128, 256};
        List<byte[]> pngs = new ArrayList<>();
        for (int s : sizes) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(resize(src, s), "png", bos);
            pngs.add(bos.toByteArray());
        }

        int count = sizes.length;
        int dirSize = 6 + 16 * count;
        ByteBuffer buf = ByteBuffer.allocate(dirSize + pngs.stream().mapToInt(p -> p.length).sum())
                .order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort((short) 0).putShort((short) 1).putShort((short) count);
        int offset = dirSize;
        for (int i = 0; i < count; i++) {
            int s = sizes[i];
            byte[] png = pngs.get(i);
            buf.put((byte) (s == 256 ? 0 : s));
            buf.put((byte) (s == 256 ? 0 : s));
            buf.put((byte) 0).put((byte) 0);
            buf.putShort((short) 1).putShort((short) 32);
            buf.putInt(png.length).putInt(offset);
            offset += png.length;
        }
        for (byte[] png : pngs) {
            buf.put(png);
        }
        Files.write(OUT.resolve("icon.ico"), buf.array());
    }

    static void writeIcns(BufferedImage src) throws IOException, InterruptedException {
        Path iconutil = Path.of("/usr/bin/iconutil");
        if (!Files.isExecutable(iconutil)) {
            System.out.println("iconutil not found; skipping .icns (macOS only)");
            return;
        }
        int[] sizes = {16, 32, 32, 64, 128, 256, 256, 512, 512, 1024};
        String[] names = {
            "icon_16x16.png", "icon_16x16@2x.png", "icon_32x32.png", "icon_32x32@2x.png",
            "icon_128x128.png", "icon_128x128@2x.png", "icon_256x256.png", "icon_256x256@2x.png",
            "icon_512x512.png", "icon_512x512@2x.png",
        };
        Path iconset = OUT.resolve("icon.iconset");
        deleteRecursively(iconset);
        Files.createDirectories(iconset);
        try {
            for (int i = 0; i < sizes.length; i++) {
                BufferedImage scaled = resize(src, sizes[i]);
                ImageIO.write(scaled, "png", iconset.resolve(names[i]).toFile());
            }
            Process p = new ProcessBuilder(iconutil.toString(), "-c", "icns",
                    iconset.toString(), "-o", OUT.resolve("icon.icns").toString())
                    .inheritIO().start();
            if (p.waitFor() != 0) {
                throw new IOException("iconutil failed with exit code " + p.exitValue());
            }
        } finally {
            deleteRecursively(iconset);
        }
    }

    static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            for (Path p : stream.sorted((a, b) -> b.compareTo(a)).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }
}
