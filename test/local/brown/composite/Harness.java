package local.brown.composite;

import com.motivewave.platform.sdk.common.*;
import com.motivewave.platform.sdk.draw.Marker;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BiFunction;
import local.brown.composite.ResearchRules.Event;
import static local.brown.composite.StudySettings.*;
import static local.brown.composite.StudySettings.Value.CI;

/** Synthetic bars, real Study callbacks. Fail immediately on any unexpected API. */
final class Harness {
  static final class Bar {
    final long time;
    float close, low, high;
    boolean closed = true, complete;
    final EnumMap<Value, Double> values = new EnumMap<>(Value.class);
    final EnumMap<Evidence, Double> evidence = new EnumMap<>(Evidence.class);
    final EnumSet<Value> breaks = EnumSet.noneOf(Value.class);
    final EnumSet<Event> triggered = EnumSet.noneOf(Event.class);

    Bar(int i, float close) {
      this.time = 1_700_000_000_000L + 60_000L * i;
      price(close);
    }
    void price(float value) { close = value; low = close - 1; high = close + 1; }
    double ci() { return values.getOrDefault(CI, Double.NaN); }
  }

  record Notification(int index, Event event, String message, Number close) {}
  final List<Bar> bars = new ArrayList<>();
  final List<Notification> sent = new ArrayList<>();
  final BrownCompositeIndex study = new BrownCompositeIndex();
  final Settings settings;
  DataSeries series = proxy(DataSeries.class, this::seriesCall);
  final DataContext ctx = proxy(DataContext.class, this::contextCall);
  boolean replay, loading, notifications = true, latest = true;
  int closeReads;

  Harness(int length) {
    study.initialize(null);
    settings = study.getSettings();
    settings.setBarUpdates(study.getHeader().barUpdatesByDefault());
    for (int i = 0; i < length; i++) bars.add(wave(i));
  }

  static Bar wave(int i) {
    double angle = 2 * Math.PI * i;
    return new Bar(i, (float) (100 + 3.7 * Math.sin(angle / 30)
        + 1.65 * Math.sin(angle / 10 + .4) + .63 * Math.sin(angle / 5 + 1)
        + 1.27 * Math.sin(angle / 67)));
  }

  void examples(boolean bullish, boolean bearish) {
    settings.setValue(AUTO, false);
    settings.setValue(BULL + USE, bullish);
    settings.setValue(BEAR + USE, bearish);
    settings.setValue(BULL + TARGET, "60");
    settings.setValue(BULL + LOW, "102.7");
    settings.setValue(BULL + HIGH, "103.1");
    settings.setValue(BEAR + TARGET, "76");
    settings.setValue(BEAR + LOW, "104.2");
    settings.setValue(BEAR + HIGH, "104.6");
    settings.setValue(TOLERANCE, 3.0);
  }

  Bar last() { return bars.getLast(); }
  void replaceWrapper() { series = proxy(DataSeries.class, this::seriesCall); }
  void load() { study.onNewDataSeries(ctx); }
  void update() { study.onDataSeriesUpdated(ctx); }
  void tick() { study.onBarUpdate(ctx); }
  void close() { last().closed = true; study.onBarClose(ctx); }
  List<Marker> markers() { return marks(com.motivewave.platform.sdk.study.Plot.DEFAULT); }
  List<Marker> priceMarks() { return marks(com.motivewave.platform.sdk.study.Plot.PRICE); }
  private List<Marker> marks(String plot) {
    List<Marker> result = new ArrayList<>();
    for (Object item : study.getFigures(plot)) result.add((Marker) item);
    return result;
  }

  static <T> T proxy(Class<T> type, BiFunction<String, Object[], Object> handler) {
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
        (obj, method, args) -> switch (method.getName()) {
          case "equals" -> obj == args[0];
          case "hashCode" -> System.identityHashCode(obj);
          case "toString" -> "Synthetic " + type.getSimpleName();
          default -> handler.apply(method.getName(), args);
        }));
  }

  private Object seriesCall(String name, Object[] a) {
    Bar b = a != null && a[0] instanceof Integer i ? bars.get(i) : null;
    return switch (name) {
      case "size" -> bars.size();
      case "hasData" -> !bars.isEmpty();
      case "isLatestData" -> latest;
      case "isBarComplete" -> b.closed;
      case "isComplete" -> b.complete;
      case "setComplete" -> { b.complete = (Boolean) a[1]; yield null; }
      case "getClose" -> { closeReads++; yield b.close; }
      case "getHigh" -> b.high;
      case "getLow" -> b.low;
      case "getStartTime" -> b.time;
      case "setDouble" -> {
        if (a[1] instanceof Evidence key) {
          if (a[2] == null) b.evidence.remove(key);
          else b.evidence.put(key, (Double) a[2]);
          yield null;
        }
        if (a[2] == null) b.values.remove((Value) a[1]);
        else b.values.put((Value) a[1], (Double) a[2]);
        yield null;
      }
      case "getDouble" -> b.values.getOrDefault(a[1], a.length == 3 ? (Double) a[2] : null);
      case "setPathBreak" -> {
        if ((boolean) a[2]) b.breaks.add((Value) a[1]);
        else b.breaks.remove((Value) a[1]);
        yield null;
      }
      case "isSignalTriggered" -> b.triggered.contains(a[1]);
      default -> throw new AssertionError("Unexpected DataSeries." + name);
    };
  }

  private Object contextCall(String name, Object[] a) {
    return switch (name) {
      case "getDataSeries" -> series;
      case "isLoadingData" -> loading;
      case "isReplayMode" -> replay;
      case "isSignalEnabled" -> notifications;
      case "signal" -> {
        var n = new Notification((int) a[0], (Event) a[1], (String) a[2], (Number) a[3]);
        sent.add(n);
        bars.get(n.index()).triggered.add(n.event());
        yield null;
      }
      default -> throw new AssertionError("Unexpected DataContext." + name);
    };
  }
}
