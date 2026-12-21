package local.brown.composite;

import com.motivewave.platform.sdk.common.Enums;
import com.motivewave.platform.sdk.common.SettingsBase;
import com.motivewave.platform.sdk.common.desc.*;
import com.motivewave.platform.sdk.study.RuntimeDescriptor;
import java.awt.Color;
import java.util.List;
import java.util.Locale;
import static local.brown.composite.ResearchRules.Event.*;

/** Settings and native plot definitions. Only the three oscillator values scale the pane. */
final class StudySettings {
  enum Value { CI, SMA13, SMA33 }

  static final String BULL = "bull", BEAR = "bear", TOLERANCE = "tolerance";
  static final String USE = ".use", TARGET = ".target", LOW = ".low", HIGH = ".high", MARK = ".mark";
  static final String PANEL_MARKS = "marks.panel", PRICE_MARKS = "marks.price";
  static final double DEFAULT_TOLERANCE = 1.0;

  static void define(SettingsDescriptor sd, RuntimeDescriptor rd) {
    var display = sd.addTab("Display");
    var paths = display.addGroup("Composite Index");
    var axis = display.addGroup("Latest values on axis");
    line(rd, paths, axis, Value.CI, "Composite Index", 0x287ED4, 2.4f, null);
    line(rd, paths, axis, Value.SMA13, "CI · SMA 13", 0xD97B18, 1.8f, new float[] {9, 4});
    line(rd, paths, axis, Value.SMA33, "CI · SMA 33", 0x9963D6, 1.8f, new float[] {3, 3});
    sd.addQuickSettings("CI.path", "SMA13.path", "SMA33.path");
    rd.setRangeKeys(Value.CI, Value.SMA13, Value.SMA33);
    rd.setMinTick(0.01);
    rd.setTopInsetPixels(18);
    rd.setBottomInsetPixels(18);

    var marks = display.addGroup("BUY / SELL marks");
    marks.addRow(new BooleanDescriptor(PRICE_MARKS, "Show on price chart", true));
    marks.addRow(new BooleanDescriptor(PANEL_MARKS, "Show in Composite Index panel", true));
    marks.addRow(new LabelDescriptor("Enable a direction and enter levels in Research v1 first."));
    rd.setPricePlotRequired(true);
    rd.getPricePlot().setShowLabel(false);

    var research = sd.addTab("Research v1");
    var main = research.addGroup("Optional · same confirmation bar");
    main.addRow(new LabelDescriptor("Enter all three levels for each enabled side. Use decimal points."));
    main.addRow(new LabelDescriptor("Invalid entries disable both sides. Check the panel title."));
    main.addRow(new DoubleDescriptor(TOLERANCE, "CI tolerance (± points)", DEFAULT_TOLERANCE, 0, 300, 0.1));
    sd.addDependency(EnabledDependency.or(List.of(BULL + USE, BEAR + USE), TOLERANCE));
    side(sd, research, BULL, "BUY · Bullish support", "Low inside zone, close above it", 0x159675);
    side(sd, research, BEAR, "SELL · Bearish resistance", "High inside zone, close below it", 0xD84862);
    research.addGroup("Notifications").addRow(new LabelDescriptor(
        "Set alerts on the Signals tab. History and replay show markers only."));
    rd.declareSignal(BULLISH, "Bullish CI turn + support reclaim · research v1");
    rd.declareSignal(BEARISH, "Bearish CI turn + resistance rejection · research v1");
  }

  private static void line(RuntimeDescriptor rd, SettingGroup paths, SettingGroup axis,
                           Value key, String label, int rgb, float width, float[] dash) {
    Color color = new Color(rgb);
    String pathId = key + ".path", axisId = key + ".axis";
    var style = new PathDescriptor(pathId, label, color, width, dash, true, false, true);
    style.setContinuous(false);
    paths.addRow(style);
    axis.addRow(new IndicatorDescriptor(axisId, label, color.darker(), Color.WHITE, false, true, true));
    rd.declarePath(key, pathId);
    rd.declareIndicator(key, axisId);
    rd.exportValue(new ValueDescriptor(key, StudySettings::format, label));
  }

  static String format(Object value) {
    return value instanceof Number n && Double.isFinite(n.doubleValue())
        ? String.format(Locale.ROOT, "%.2f", n.doubleValue()) : "—";
  }

  private static void side(SettingsDescriptor sd, SettingTab tab, String id, String title,
                           String condition, int rgb) {
    var group = tab.addGroup(title);
    var enable = new BooleanDescriptor(id + USE, "Enable · " + condition, false);
    enable.setAllowUserDefaults(false);
    group.addRow(enable);
    group.addRow(field(id + TARGET, "Recurring CI level"));
    group.addRow(field(id + LOW, "Price zone low"), field(id + HIGH, "High"));
    var color = new Color(rgb);
    group.addRow(new MarkerDescriptor(id + MARK, "Confirmation marker", Enums.MarkerType.TRIANGLE,
        Enums.Size.SMALL, color, color.darker(), true, true));
    sd.addDependency(new EnabledDependency(id + USE, id + TARGET, id + LOW, id + HIGH, id + MARK));
  }

  private static StringDescriptor field(String key, String label) {
    var d = new StringDescriptor(key, label, "", 140);
    d.setGridWidth(1);
    d.setAllowUserDefaults(false);
    return d;
  }

  static ResearchRules rules(SettingsBase settings) {
    if (!settings.is(BULL + USE, false) && !settings.is(BEAR + USE, false))
      return ResearchRules.OFF;
    return ResearchRules.parse(inputs(settings, BULL), inputs(settings, BEAR),
        settings.getDouble(TOLERANCE, DEFAULT_TOLERANCE));
  }

  private static ResearchRules.Inputs inputs(SettingsBase s, String id) {
    return new ResearchRules.Inputs(s.is(id + USE, false), s.getString(id + TARGET, ""),
        s.getString(id + LOW, ""), s.getString(id + HIGH, ""));
  }
}
