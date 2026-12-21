package local.brown.composite;

import java.util.ArrayList;
import java.util.Locale;
import local.brown.composite.ResearchRules.Event;
import local.brown.composite.ResearchRules.Level;

/**
 * Auto v1. The oldest 200 completed samples end at t-2. Neither t-1 nor t
 * can supply a reference pivot, price leg, range, volatility or invalidation.
 * The final slot is t-1, the possible turn. match(t) is read-only.
 */
final class AutoLevels {
  static final int WINDOW = 200;
  static final int MIN_BARS = CompositeIndex.FIRST + WINDOW + 2;
  private static final int SEPARATION = 5, LEGS = 12;
  private static final double BAND = 3;
  private static final double[] RATIOS = {.382, .5, .618, .786};

  record Bar(double ci, float low, float high, float close) {
    boolean valid() {
      return Double.isFinite(ci) && Float.isFinite(low) && Float.isFinite(high)
          && Float.isFinite(close) && low <= close && close <= high;
    }
  }
  record Hit(Event event, Level level, int recentTurn, int olderTurn, int recentEnd,
             int olderEnd, double recentRatio, double olderRatio) {
    String detail() {
      return String.format(Locale.ROOT,
          "CI turns %d/%d bars ago · %.1f%%/%.1f%% from swings ending %d/%d bars ago",
          recentTurn, olderTurn, recentRatio * 100, olderRatio * 100, recentEnd, olderEnd);
    }
  }
  private record Pair(double center, int recent, int older) {}
  private record Leg(double start, double end, int index) {
    double retrace(double ratio) { return end - ratio * (end - start); }
  }

  private final Bar[] ring = new Bar[WINDOW + 1];
  private int next, size;

  void append(Bar b) {
    if (b == null || !b.valid()) {
      size = next = 0;
      return;
    }
    ring[next] = b;
    next = (next + 1) % ring.length;
    if (size < ring.length) size++;
  }

  private Bar at(int i) { return ring[(next + i) % ring.length]; }
  private static int age(int i) { return WINDOW + 1 - i; }

  Hit match(Bar current) {
    if (size < ring.length || current == null || !current.valid()) return null;
    double left = at(WINDOW - 1).ci, pivot = at(WINDOW).ci;
    boolean up = left > pivot && current.ci > pivot;
    if (!up && !(left < pivot && current.ci < pivot)) return null;
    Pair pair = recurring(up, pivot);
    if (pair == null) return null;
    double scale = meanTrueRange();
    if (!(scale > 0)) return null;
    var legs = swings(up);
    for (int i = legs.size() - 1; i >= Math.max(1, legs.size() - LEGS + 1); i--) {
      Leg newer = legs.get(i);
      for (int j = i - 1; j >= Math.max(0, legs.size() - LEGS); j--) {
        Leg older = legs.get(j);
        for (double a : RATIOS) for (double b : RATIOS) {
          if (a == b) continue;
          double x = newer.retrace(a), y = older.retrace(b);
          if (Math.abs(x - y) > .30 * scale) continue;
          float low = (float) (Math.min(x, y) - .10 * scale);
          float high = (float) (Math.max(x, y) + .10 * scale);
          if (!(low < high) || !Float.isFinite(low) || !Float.isFinite(high)) continue;
          if (up ? current.low < low || current.low > high || current.close <= high
                 : current.high < low || current.high > high || current.close >= low) continue;
          if (!intact(up, low, high, newer.index + 2)) continue;
          return new Hit(up ? Event.BULLISH : Event.BEARISH, new Level(pair.center, low, high),
              age(pair.recent), age(pair.older), age(newer.index), age(older.index), a, b);
        }
      }
    }
    return null;
  }

  private Pair recurring(boolean up, double pivot) {
    double min = at(0).ci, max = min;
    int[] turns = new int[WINDOW / 2];
    int n = 0;
    for (int i = 1; i < WINDOW; i++) {
      double y = at(i).ci;
      min = Math.min(min, y);
      max = Math.max(max, y);
      if (i > WINDOW - SEPARATION) continue;
      boolean turn = up ? y < at(i - 1).ci && y < at(i + 1).ci
                        : y > at(i - 1).ci && y > at(i + 1).ci;
      if (turn && Math.abs(y - pivot) <= 2 * BAND) turns[n++] = i;
    }
    for (int i = n - 1; i >= 1; i--) for (int j = i - 1; j >= 0; j--) {
      int recent = turns[i], older = turns[j];
      double a = at(recent).ci, b = at(older).ci;
      if (recent - older < SEPARATION || Math.abs(a - b) > 2 * BAND) continue;
      double center = (a + b) / 2;
      if (center >= min + .2 * (max - min) && center <= max - .2 * (max - min)
          && Math.abs(pivot - center) <= BAND) return new Pair(center, recent, older);
    }
    return null;
  }

  // Independent price pivots require two completed neighbors on each side.
  private ArrayList<Leg> swings(boolean up) {
    var legs = new ArrayList<Leg>();
    double start = Double.NaN;
    for (int i = 2; i < WINDOW - 2; i++) {
      Bar bar = at(i);
      boolean bottom = true, top = true;
      for (int j = i - 2; j <= i + 2; j++) {
        if (j == i) continue;
        bottom &= bar.low < at(j).low;
        top &= bar.high > at(j).high;
      }
      if (bottom == top) continue;
      if (bottom == up) start = up ? bar.low : bar.high;
      else {
        double end = up ? bar.high : bar.low;
        if (up ? end > start : end < start) legs.add(new Leg(start, end, i));
        start = Double.NaN;
      }
    }
    return legs;
  }

  private double meanTrueRange() {
    double total = 0;
    for (int i = WINDOW - 14; i < WINDOW; i++) {
      double prev = at(i - 1).close;
      total += Math.max(at(i).high, prev) - Math.min(at(i).low, prev);
    }
    return total / 14;
  }

  private boolean intact(boolean up, float low, float high, int from) {
    if (up ? at(WINDOW - 1).close <= high : at(WINDOW - 1).close >= low) return false;
    for (int k = from; k < WINDOW; k++) {
      if (up ? at(k).close < low : at(k).close > high) return false;
    }
    return true;
  }
}
