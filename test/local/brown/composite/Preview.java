package local.brown.composite;

import com.motivewave.platform.sdk.common.Defaults;
import com.motivewave.platform.sdk.common.DrawContext;
import com.motivewave.platform.sdk.draw.Marker;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import static local.brown.composite.Checks.*;
import static local.brown.composite.StudySettings.*;
import static local.brown.composite.StudySettings.Value.*;

/** A synthetic illustration drawn from the SDK's plot map and actual Marker figures. */
final class Preview {
  static final int PRICE_HEIGHT = 260;
  static final int WIDTH = 1340, HEIGHT = 720 + PRICE_HEIGHT, LEFT = 86, RIGHT = 1212, FIRST = 55, LAST = 156;
  static final Color INK = new Color(0x14283E), MUTED = new Color(0x4C6379);
  private final BufferedImage canvas = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
  private final Graphics2D g = canvas.createGraphics();
  private final Harness h = new Harness(LAST + 1);

  static void run(Path folder) {
    test("SDK paths, native marker layout and offscreen drawing", () -> {
      var example = new Preview();
      try {
        example.paint();
        check(ImageIO.write(example.canvas, "png", folder.resolve("preview.png").toFile()), "no PNG writer");
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      } finally { example.g.dispose(); }
    });
  }

  private int x(int index) { return LEFT + Math.round((index - FIRST) * (RIGHT - LEFT) / (float)(LAST - FIRST)); }
  private int y(double value) { return (int) Math.round(435 - 2.1 * value); }

  private void text(String label, int x, int y, int size, Color color, boolean bold) {
    g.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
    g.setColor(color);
    g.drawString(label, x, y);
  }

  private void paint() {
    h.examples(true, true);
    h.load();
    check(h.markers().size() == 2 && h.sent.isEmpty(), "synthetic activation");
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(Color.WHITE);
    g.fillRect(0, 0, WIDTH, HEIGHT);
    text("Brown Composite Index", 42, 58, 36, INK, true);
    text("Synthetic data   /   Research v1 enabled", 913, 55, 18, MUTED, false);
    line(CI, "Composite Index", 44);
    line(SMA13, "13-bar average", 296);
    line(SMA33, "33-bar average", 537);
    prices();
    drawMarks(true);
    g.translate(0, PRICE_HEIGHT);
    text("CI points", 42, 144, 15, MUTED, false);
    text("Bar 157", 1236, 144, 15, MUTED, false);
    for (int v = -25; v <= 125; v += 25) {
      int y = y(v);
      g.setColor(new Color(0xE3E9F0));
      g.setStroke(new BasicStroke(1));
      g.drawLine(LEFT, y, RIGHT, y);
      text(Integer.toString(v), 36, y + 5, 16, MUTED, false);
    }
    for (int i = FIRST; i <= 155; i += 10) {
      text(Integer.toString(i + 1), x(i)-10, 533, 16, MUTED, false);
    }
    text("Bar", 37, 533, 16, MUTED, false);
    for (var marker : h.markers()) {
      int i = index(marker);
      int px = x(i);
      g.setColor(new Color(marker.getFillColor().getRGB() & 0xFFFFFF | 0x10000000, true));
      g.fillRect(px - 11, 152, 22, 352);
      text(Integer.toString(i+1), px - 16, 144, 17, marker.getFillColor().darker(), true);
    }

    for (var key : new Value[]{SMA33, SMA13, CI}) {
      var style = h.settings.getPath((String) h.study.getRuntimeDescriptor().getPaths().get(key));
      Path2D curve = new Path2D.Double();
      for (int i = FIRST; i <= LAST; i++) {
        int y = y(h.bars.get(i).values.get(key));
        if (i == FIRST) curve.moveTo(x(i), y);
        else curve.lineTo(x(i), y);
      }
      g.setStroke(style.getStroke());
      g.setColor(style.getColor());
      g.draw(curve);
      double value = h.last().values.get(key);
      int py = y(value);
      g.fillOval(RIGHT - 4, py - 4, 8, 8);
      g.setColor(style.getColor().darker());
      g.fillRoundRect(1226, py - 15, 82, 30, 8, 8);
      text(format(value), 1237, py + 6, 17, Color.WHITE, true);
    }

    drawMarks(false);
    for (var key : Value.values()) {
      var style = h.settings.getPath(key + ".path");
      check(pixels(style.getColor(), LEFT, 150 + PRICE_HEIGHT, RIGHT, 510 + PRICE_HEIGHT) > 75, "missing path " + key);
    }

    g.setColor(new Color(0xF2F6FA));
    g.fillRoundRect(30, 565, WIDTH - 60, 133, 18, 18);
    text("Bar 103    /    Bearish confirmation", 58, 602, 21, new Color(0xAB304F), true);
    text("CI turned down from 76.26 to 62.92.", 58, 637, 19, INK, false);
    text("High 104.41 in 104.20–104.60. Close 103.41 below.", 58, 670, 18, MUTED, false);
    text("Bar 131    /    Bullish confirmation", 700, 602, 21, new Color(0x0B735D), true);
    text("CI turned up from 57.87 to 75.75.", 700, 637, 19, INK, false);
    text("Low 102.91 in 102.70–103.10. Close 103.91 above.", 700, 670, 18, MUTED, false);
    near(h.bars.get(102).ci(), 62.918115228020);
    near(h.bars.get(130).ci(), 75.750155218283);
  }

  private int priceY(double price) { return (int) Math.round(253 - 14 * (price - 100)); }

  private void prices() {
    text("Price  /  high, low and close", 42, 142, 15, MUTED, false);
    text("Bar 157", 1236, 142, 15, MUTED, false);
    for (int price = 94; price <= 106; price += 3) {
      int py = priceY(price);
      g.setColor(new Color(0xE3E9F0));
      g.setStroke(new BasicStroke(1));
      g.drawLine(LEFT, py, RIGHT, py);
      text(Integer.toString(price), 36, py + 5, 16, MUTED, false);
    }
    for (var marker : h.priceMarks()) {
      int px = x(index(marker));
      g.setColor(new Color(marker.getFillColor().getRGB() & 0xFFFFFF | 0x10000000, true));
      g.fillRect(px - 11, 152, 22, 214);
    }
    for (int i = FIRST; i <= LAST; i++) {
      var bar = h.bars.get(i);
      int px = x(i), py = priceY(bar.close);
      g.setColor(MUTED);
      g.setStroke(new BasicStroke(1.8f));
      g.drawLine(px, priceY(bar.high), px, priceY(bar.low));
      g.drawLine(px, py, px + 4, py);
    }
    int py = priceY(h.last().close);
    g.fillRoundRect(1226, py - 15, 82, 30, 8, 8);
    text(format(h.last().close), 1237, py + 6, 17, Color.WHITE, true);
  }

  private void drawMarks(boolean price) {
    var defaults = Harness.proxy(Defaults.class, (name, args) -> switch (name) {
      case "getTextColor", "getLineColor" -> INK;
      default -> throw new AssertionError(name);
    });
    var draw = Harness.proxy(DrawContext.class, (name, args) -> switch (name) {
      case "getDefaults" -> defaults;
      case "getDataContext" -> h.ctx;
      case "getBounds" -> new Rectangle(LEFT, 135, RIGHT - LEFT, price ? 240 : 375);
      case "isSelected" -> false;
      default -> throw new AssertionError(name);
    });
    for (var marker : price ? h.priceMarks() : h.markers()) {
      int i = index(marker), px = x(i), py = price ? priceY(marker.getValue()) : y(marker.getValue());
      marker.layout(draw);
      marker.setGraphLocation(new Point2D.Double(px, py));
      marker.draw(g, draw);
      check(marker.getBounds() != null && !marker.getBounds().isEmpty(), "unlaid marker");
      int origin = price ? 0 : PRICE_HEIGHT;
      int cy = py + origin;
      check(pixels(marker.getFillColor(), px-14, cy-17, px+14, cy+17) > 10, "missing marker ink");
      var label = marker.getText();
      var bounds = label.getBounds().getBounds();
      bounds.translate(px, cy);
      check(pixels(label.getBackground(), bounds.x, bounds.y, bounds.x + bounds.width,
          bounds.y + bounds.height) > 80, "invisible text background");
      check(pixels(label.getTextColor(), bounds.x + 2, bounds.y + 2, bounds.x + bounds.width - 2,
          bounds.y + bounds.height - 2) > 5, "invisible mark text");
    }
  }

  private int index(Marker marker) {
    return (int) ((marker.getTime() - h.bars.getFirst().time) / 60_000);
  }

  private int pixels(Color target, int x1, int y1, int x2, int y2) {
    int count = 0;
    for (int i=x1; i<x2; i++) for (int j=y1; j<y2; j++)
      if (canvas.getRGB(i,j) == target.getRGB()) count++;
    return count;
  }

  private void line(Value key, String name, int x) {
    var style = h.settings.getPath(key + ".path");
    g.setColor(style.getColor());
    g.setStroke(style.getStroke());
    g.drawLine(x, 98, x + 48, 98);
    text(name, x + 60, 104, 18, INK, false);
  }
}
