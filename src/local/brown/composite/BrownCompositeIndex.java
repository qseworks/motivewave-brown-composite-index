package local.brown.composite;

import com.motivewave.platform.sdk.common.*;
import com.motivewave.platform.sdk.draw.Marker;
import com.motivewave.platform.sdk.study.Plot;
import com.motivewave.platform.sdk.study.Study;
import com.motivewave.platform.sdk.study.StudyHeader;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.Locale;
import local.brown.composite.ResearchRules.Event;
import static local.brown.composite.StudySettings.*;
import static local.brown.composite.StudySettings.Value.*;

@StudyHeader(
    namespace = "local.brown.composite", id = "BROWN_COMPOSITE_INDEX",
    name = "Brown Composite Index", label = "Brown Composite Index", menu = "Private Studies",
    desc = "Composite Index with 13- and 33-bar simple averages. Automatic or manual levels with price-confirmed research marks.",
    overlay = false, signals = true, strategy = false, supportsBarUpdates = true, barUpdatesByDefault = true)
public final class BrownCompositeIndex extends Study {
  // Never mutate the engine after installing it here. Every revision of the last
  // bar starts at exactly the same boundary, including preview -> close.
  private record Tail(DataSeries series, int index, long start, CompositeIndex before,
                      AutoLevels history, EnumMap<Event, Long> prior, Config config, Result result) {}
  private record Watch(long start, Config rules) {}
  private record Result(Event event, Marker panel, Marker price, String message) {}
  private static final Result NONE = new Result(null, null, null, "");
  private static final Font MARK_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 12);

  private Tail tail;
  private Watch watch;
  private long lastSent = Long.MIN_VALUE;

  @Override public void initialize(Defaults defaults) {
    StudySettings.define(createSD(), createRD());
    setMinBars(AutoLevels.MIN_BARS);
  }

  @Override public String getLabel(String plot) {
    if (Plot.PRICE.equals(plot)) return "";
    if (!Plot.DEFAULT.equals(plot)) return super.getLabel(plot);
    String status = rules(getSettings()).status();
    return status.isEmpty() ? "Brown Composite Index" : "Brown Composite Index · " + status;
  }

  @Override public synchronized void clearState() {
    super.clearState();
    tail = null;
    watch = null;
    // Keep the notification watermark across recalculation and history resets.
  }

  @Override public synchronized void onNewDataSeries(DataContext ctx) {
    tail = null;
    watch = null;
    super.onNewDataSeries(ctx);
  }

  @Override public synchronized void onSettingsUpdated(DataContext ctx) {
    watch = null;
    calculateValues(ctx);
  }

  /** Re-seed on every bulk pass. The SDK can prepend bars while retaining the old
   * completion flags, so skipping "complete" indices can silently change RSI. */
  @Override protected synchronized void calculateValues(DataContext ctx) {
    process(ctx, true, false);
  }

  @Override public synchronized void onBarUpdate(DataContext ctx) {
    process(ctx, false, false);
  }

  @Override public synchronized void onBarClose(DataContext ctx) {
    process(ctx, false, true);
  }

  private void process(DataContext ctx, boolean bulk, boolean closing) {
    setDataContext(ctx);
    DataSeries series = ctx == null ? null : ctx.getDataSeries();
    int last = series == null ? -1 : series.size() - 1;
    if (last < 0) {
      tail = null;
      watch = null;
      clearFigures();
      return;
    }
    var config = rules(getSettings());
    long start = series.getStartTime(last);
    boolean rebuild = bulk || tail == null || tail.series() != series
        || tail.index() != last || tail.start() != start || !config.equals(tail.config());
    // A wrapper can change without changing the open bar. Recompute the prefix
    // in that case, then apply the same time, settings and live-close checks.
    var before = rebuild ? new CompositeIndex() : tail.before();
    AutoLevels history = rebuild ? (config.automatic() ? new AutoLevels() : null) : tail.history();
    var prior = rebuild ? new EnumMap<Event, Long>(Event.class) : tail.prior();
    Result result;
    if (rebuild) {
      var panel = new ArrayList<Marker>();
      var price = new ArrayList<Marker>();
      result = NONE;
      for (int i = 0; i <= last; i++) {
        var sample = i == last ? latest(series, last, before) : before.append(series.getClose(i));
        result = publish(series, i, sample, config, history, prior);
        if (i != last && result.event() != null) prior.put(result.event(), series.getStartTime(i));
        if (i != last && history != null)
          history.append(series.isBarComplete(i) ? bar(series, i, sample.raw()) : null);
        if (result.panel() != null) panel.add(result.panel());
        if (result.price() != null) price.add(result.price());
      }
      setFigures(Plot.DEFAULT, panel);
      setFigures(Plot.PRICE, price);
      int inset = config.active() && getSettings().is(PANEL_MARKS, true) ? 40 : 18;
      getRuntimeDescriptor().setTopInsetPixels(inset);
      getRuntimeDescriptor().setBottomInsetPixels(inset);
    } else {
      result = publish(series, last, latest(series, last, before), config, history, prior);
      replaceMark(Plot.DEFAULT, tail.result().panel(), result.panel());
      replaceMark(Plot.PRICE, tail.result().price(), result.price());
    }
    tail = new Tail(series, last, start, before, history, prior, config, result);
    observe(ctx, series, last, config);
    if (closing && series.isBarComplete(last)) {
      boolean observed = watch != null;
      watch = null;
      Event event = result.event();
      if (observed && event != null && start > lastSent
          && !series.isSignalTriggered(last, event) && ctx.isSignalEnabled(event)) {
        lastSent = start;
        ctx.signal(last, event, result.message(), series.getClose(last));
      }
    }
    notifyRangeUpdated();
  }

  private CompositeIndex.Sample latest(DataSeries s, int i, CompositeIndex before) {
    if (!s.isBarComplete(i) && !getSettings().isBarUpdates()) return CompositeIndex.Sample.EMPTY;
    return before.preview(s.getClose(i));
  }

  // History and replay may draw historical markers. Only an
  // unfinished bar seen in live data under the same rules can arm a close event.
  private void observe(DataContext ctx, DataSeries s, int i, Config config) {
    if (!config.canNotify() || ctx.isLoadingData() || ctx.isReplayMode() || !s.isLatestData()) {
      watch = null;
      return;
    }
    var current = new Watch(s.getStartTime(i), config);
    if (!s.isBarComplete(i)) watch = current;
    else if (!current.equals(watch)) watch = null;
  }

  private static AutoLevels.Bar bar(DataSeries s, int i, double raw) {
    return new AutoLevels.Bar(raw, s.getLow(i), s.getHigh(i), s.getClose(i));
  }

  private Result publish(DataSeries s, int i, CompositeIndex.Sample v, Config config,
                         AutoLevels history, EnumMap<Event, Long> prior) {
    put(s, i, CI, v.raw());
    put(s, i, SMA13, v.sma13());
    put(s, i, SMA33, v.sma33());
    boolean closed = s.isBarComplete(i);
    for (var key : Evidence.values()) s.setDouble(i, key, null);
    s.setComplete(i, closed);

    if (!config.active() || !closed || i < CompositeIndex.FIRST + 2 || !Double.isFinite(v.raw())
        || !s.isBarComplete(i - 1) || !s.isBarComplete(i - 2)) return NONE;
    double pivot = s.getDouble(i - 1, CI, Double.NaN);
    Event event;
    ResearchRules.Level zone;
    String detail = "";
    if (config.automatic()) {
      var hit = history.match(bar(s, i, v.raw()));
      if (hit == null) return NONE;
      event = hit.event();
      zone = hit.level();
      detail = " · " + hit.detail();
    } else {
      var manual = config.manual();
      event = manual.match(s.getDouble(i - 2, CI, Double.NaN), pivot, v.raw(),
          s.getLow(i), s.getHigh(i), s.getClose(i));
      if (event == null) return NONE;
      zone = event == Event.BULLISH ? manual.support() : manual.resistance();
    }
    boolean up = event == Event.BULLISH;
    s.setDouble(i, Evidence.MATCH, up ? 1.0 : -1.0);
    s.setDouble(i, Evidence.CI_LEVEL, zone.oscillator());
    s.setDouble(i, Evidence.ZONE_LOW, (double) zone.bottom());
    s.setDouble(i, Evidence.ZONE_HIGH, (double) zone.top());
    String message = String.format(Locale.ROOT,
        "CI %s · %s · level %.2f · CI %.2f → %.2f · zone %s–%s · close %s%s",
        config.automatic() ? "Auto v1" : "research v1",
        up ? "BUY · Bullish support reclaim" : "SELL · Bearish resistance rejection",
        zone.oscillator(), pivot, v.raw(), zone.bottom(), zone.top(), s.getClose(i), detail);
    var style = getSettings().getMarker((up ? BULL : BEAR) + MARK);
    // Both views describe the same event. Their visibility never gates notifications.
    if (style == null || !style.isEnabled()) return new Result(event, null, null, message);
    long time = s.getStartTime(i);
    Marker panel = getSettings().is(PANEL_MARKS, true)
        ? mark(time, v.raw(), up, style, message, prior.get(event)) : null;
    Marker price = getSettings().is(PRICE_MARKS, true)
        ? mark(time, up ? s.getLow(i) : s.getHigh(i), up, style, message, prior.get(event)) : null;
    return new Result(event, panel, price, message);
  }

  private void replaceMark(String plot, Marker old, Marker replacement) {
    if (old != null) removeFigure(plot, old);
    if (replacement != null) addFigure(plot, replacement);
  }

  // The full label of a nearby same-side match would cover its predecessor.
  // Keep the native marker and popup for every event. Zooming restores text.
  // No later bar participates in either the event or its layout.
  private static final class SpacedMarker extends Marker {
    private final Long previous;

    SpacedMarker(Coordinate point, Enums.Position position, MarkerInfo style, String popup, Long previous) {
      super(point, position, style, popup);
      this.previous = previous;
    }

    @Override public void draw(Graphics2D g, DrawContext ctx) {
      var label = getText();
      if (previous != null) {
        double x = ctx.translateTimeD(previous);
        double separation = Math.abs(ctx.translateTimeD(getTime()) - x);
        label.setVisible(x < ctx.getBounds().getMinX() || separation >= Math.max(46, label.getWidth() + 4));
      }
      super.draw(g, ctx);
    }
  }

  private static Marker mark(long time, double value, boolean up, MarkerInfo style, String message, Long previous) {
    var position = up ? Enums.Position.BOTTOM : Enums.Position.TOP;
    var marker = new SpacedMarker(new Coordinate(time, value), position, style, message, previous);
    marker.setTextPosition(position);
    marker.setTextValue(up ? "BUY" : "SELL");
    var text = marker.getText();
    text.setFont(MARK_FONT);
    text.setInsets(2, 5, 2, 5);
    Color fill = style.getFillColor();
    Color base = fill != null ? fill : new Color(up ? 0x159675 : 0xD84862);
    Color background = new Color(base.getRGB()).darker();
    if (background.getGreen() > 130 || background.getRed() + background.getBlue() > 310) {
      background = background.darker().darker();
    }
    text.setOutline(Enums.TextOutline.ROUNDED);
    text.setShowOutline(true);
    text.setBackground(background);
    text.setTextColor(Color.WHITE);
    text.setShowBorder(false);
    return marker;
  }

  private static void put(DataSeries s, int i, Value key, double value) {
    boolean present = Double.isFinite(value);
    s.setDouble(i, key, present ? value : null);
    s.setPathBreak(i, key, !present);
  }
}
