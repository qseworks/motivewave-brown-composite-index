package local.brown.composite;

import com.motivewave.platform.sdk.common.Defaults;
import com.motivewave.platform.sdk.common.DrawContext;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.List;
import static local.brown.composite.Checks.*;

final class DensityChecks {
  static void run() {
    test("Native markers at crowded and wide zoom preserve events and avoid duplicate text", () -> {
      var h = new Harness(700);
      h.load();
      var defaults = Harness.proxy(Defaults.class, (name,args) -> switch (name) {
        case "getTextColor","getLineColor" -> Color.BLACK;
        default -> throw new AssertionError(name);
      });
      for (var list : List.of(h.markers(),h.priceMarks())) {
        var m = list.get(4); // i=478, a BUY just three bars after another BUY
        for (int width : new int[]{20,3,20}) {
          var draw = Harness.proxy(DrawContext.class, (name,args) -> switch (name) {
            case "getDefaults" -> defaults;
            case "getDataContext" -> h.ctx;
            case "getBounds" -> new Rectangle(0,0,220,140);
            case "isSelected" -> false;
            case "translateTimeD" -> 110.0 + width*(((long)args[0])-m.getTime())/60000.0;
            default -> throw new AssertionError(name);
          });
          var image = new BufferedImage(220,140,BufferedImage.TYPE_INT_ARGB);
          var g = image.createGraphics();
          try {
            m.layout(draw);
            m.setGraphLocation(new Point2D.Double(110,55));
            m.draw(g,draw);
          } finally { g.dispose(); }
          int ink = 0, background = 0;
          for (int x=0;x<220;x++) for (int y=0;y<140;y++) {
            int rgb = image.getRGB(x,y);
            if (rgb == m.getFillColor().getRGB()) ink++;
            if (y > 70 && rgb == m.getText().getBackground().getRGB()) background++;
          }
          check(ink > 10, "lost triangle at width " + width);
          check(width==3 ? background==0 : background>80, "label ink " + background + " at " + width);
          check(m.getPopupMessage(110,55,draw).contains("BUY"), "popup");
        }
      }
    });
  }
}
