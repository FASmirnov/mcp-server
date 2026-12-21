import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Generates the macOS pkg installer background images for jpackage.
 *
 * jpackage picks up <package-name>-background.png and
 * <package-name>-background-darkAqua.png from --resource-dir.
 *
 * Run from the repository root: java scripts/GenerateInstallerBg.java
 */
public final class GenerateInstallerBg {

    // Logical size of the installer right-hand pane (points). @2x variant is 2x.
    static final int WIDTH = 640;
    static final int HEIGHT = 480;

    static final String[] REGULAR_FONTS = {
        "/System/Library/Fonts/Helvetica.ttc",
        "C:/Windows/Fonts/arial.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
    };

    static final String[] BOLD_FONTS = {
        "/System/Library/Fonts/HelveticaNeue.ttc",
        "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
        "C:/Windows/Fonts/arialbd.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    };

    static final Path OUT = Path.of("src", "main", "resources", "jpackage");

    private GenerateInstallerBg() {
    }

    static Font loadFont(String[] candidates, int size, boolean bold) {
        for (String path : candidates) {
            if (!Files.exists(Path.of(path))) {
                continue;
            }
            try {
                return Font.createFont(Font.TRUETYPE_FONT, Path.of(path).toFile())
                        .deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) size);
            } catch (Exception ignored) {
            }
        }
        return new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size);
    }

    static Font boldFont(int size) {
        return loadFont(BOLD_FONTS, size, true);
    }

    static Font regularFont(int size) {
        return loadFont(REGULAR_FONTS, size, false);
    }

    static BufferedImage make(int width, int height, boolean dark) {
        int[] top = dark ? new int[]{30, 90, 200} : new int[]{55, 120, 255};
        int[] bottom = dark ? new int[]{12, 40, 130} : new int[]{20, 60, 180};

        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Vertical gradient.
        BufferedImage strip = new BufferedImage(1, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            double t = (double) y / Math.max(height - 1, 1);
            int r = (int) (top[0] + (bottom[0] - top[0]) * t);
            int gr = (int) (top[1] + (bottom[1] - top[1]) * t);
            int b = (int) (top[2] + (bottom[2] - top[2]) * t);
            strip.setRGB(0, y, (r << 16) | (gr << 8) | b);
        }
        g.drawImage(strip, 0, 0, width, height, null);

        // White veil fading out by ~55% of the width: the Installer step list
        // is drawn in black and would be unreadable on the dark gradient.
        BufferedImage veil = new BufferedImage(width, 1, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < width; x++) {
            int a = Math.max(0, (int) (150 * (1 - x / (width * 0.55))));
            veil.setRGB(x, 0, ((a & 0xFF) << 24) | (255 << 16) | (255 << 8) | 255);
        }
        g.drawImage(veil, 0, 0, width, height, null);

        // Decorative rings, bottom-right.
        int cx = (int) (width * 0.78);
        int cy = (int) (height * 0.72);
        int rad = (int) (width * 0.42);
        int ringWidth = Math.max(2, width / 60);
        float inset = ringWidth / 2f;
        g.setStroke(new BasicStroke(ringWidth));
        g.setColor(new Color(255, 255, 255, 40));
        g.drawOval((int) (cx - rad + inset), (int) (cy - rad + inset),
                (int) (2 * rad - 2 * inset), (int) (2 * rad - 2 * inset));
        int rad2 = (int) (rad * 0.62);
        g.setColor(new Color(255, 255, 255, 60));
        g.drawOval((int) (cx - rad2 + inset), (int) (cy - rad2 + inset),
                (int) (2 * rad2 - 2 * inset), (int) (2 * rad2 - 2 * inset));

        // "Mcp" dead-center inside the inner circle.
        drawCentered(g, "Mcp", boldFont((int) (height * 0.11)), cx, cy);

        // "FAS" + "MCP server" stacked in the bottom-left corner, pure white.
        Font fBig = boldFont((int) (height * 0.15));
        int x0 = (int) (width * 0.02);
        int yFas = (int) (height * 0.66);
        g.setColor(Color.WHITE);
        g.setFont(fBig);
        g.drawString("FAS", x0, yFas + g.getFontMetrics(fBig).getAscent());

        Font fSmall = regularFont((int) (height * 0.055));
        g.setFont(fSmall);
        g.drawString("MCP server", x0, yFas + (int) (height * 0.155)
                + g.getFontMetrics(fSmall).getAscent());

        g.dispose();
        return img;
    }

    /** Draws {@code text} in white, tight-bounds centered at (cx, cy). */
    static void drawCentered(Graphics2D g, String text, Font f, int cx, int cy) {
        Rectangle2D vb = f.createGlyphVector(g.getFontRenderContext(), text).getVisualBounds();
        float x = (float) (cx - vb.getX() - vb.getWidth() / 2);
        float y = (float) (cy - vb.getY() - vb.getHeight() / 2);
        g.setColor(Color.WHITE);
        g.setFont(f);
        g.drawString(text, x, y);
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(OUT);
        for (int scale = 1; scale <= 2; scale++) {
            String tag = scale == 1 ? "" : "@2x";
            int w = WIDTH * scale;
            int h = HEIGHT * scale;
            ImageIO.write(make(w, h, false), "png",
                    OUT.resolve("FAS-Mcp-background" + tag + ".png").toFile());
            ImageIO.write(make(w, h, true), "png",
                    OUT.resolve("FAS-Mcp-background-darkAqua" + tag + ".png").toFile());
            System.out.println("wrote " + (tag.isEmpty() ? "1x" : tag) + " (" + w + "x" + h + ")");
        }
    }
}
