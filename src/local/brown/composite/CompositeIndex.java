package local.brown.composite;

/**
 * Brown's fixed-period oscillator. Each instance consumes just one ordered close
 * series. preview() can be called repeatedly without advancing any of the rings.
 */
final class CompositeIndex {
  static final int SLOW = 14, LAG = 9, FAST = 3, SHORT = 13, LONG = 33;
  static final int FIRST = SLOW + LAG;       // zero-based index
  static final int FULL_BARS = FIRST + LONG;

  record Sample(double rsi14, double rsi3, double raw, double sma13, double sma33) {
    static final Sample EMPTY = new Sample(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
  }

  // While seeding, these are sums. At exactly n changes they become means.
  private record Wilder(double up, double down) {
    static final Wilder EMPTY = new Wilder(0, 0);

    Wilder step(double change, int changes, int n) {
      double multiplier = changes <= n ? 1 : n - 1;
      double divisor = changes < n ? 1 : n;
      return new Wilder((multiplier * up + Math.max(change, 0)) / divisor,
                        (multiplier * down + Math.max(-change, 0)) / divisor);
    }

    double value() {
      if (down == 0) return up == 0 ? 50 : 100;
      return 100 * (up / (up + down));
    }
  }

  private int count; // consecutive closes already consumed
  private double previous, fastOneAgo, fastTwoAgo;
  private Wilder slow = Wilder.EMPTY, fast = Wilder.EMPTY;
  private final double[] slowHistory = new double[LAG];
  private final double[] rawHistory = new double[LONG];

  Sample append(double close) { return sample(close, true); }
  Sample preview(double close) { return sample(close, false); }

  private Sample sample(double close, boolean commit) {
    if (!Double.isFinite(close)) {
      if (commit) {
        count = 0;
        slow = fast = Wilder.EMPTY;
        // The count gates every ring read until its slot has been rewritten.
      }
      return Sample.EMPTY;
    }
    if (count == 0) {
      if (commit) {
        previous = close;
        count = 1;
      }
      return Sample.EMPTY;
    }

    int t = count;
    double change = close - previous;
    Wilder s = slow.step(change, t, SLOW);
    Wilder f = fast.step(change, t, FAST);
    double r14 = t < SLOW ? Double.NaN : s.value();
    double r3 = t < FAST ? Double.NaN : f.value();
    double raw = t < FIRST ? Double.NaN :
        (r14 - slowHistory[t % LAG]) + (fastTwoAgo + fastOneAgo + r3) / 3.0;
    Sample result = new Sample(r14, r3, raw, mean(raw, SHORT), mean(raw, LONG));

    if (commit) {
      previous = close;
      slow = s;
      fast = f;
      fastTwoAgo = fastOneAgo;
      fastOneAgo = r3;
      slowHistory[t % LAG] = r14;
      rawHistory[t % LONG] = raw;
      count++;
    }
    return result;
  }

  // Include today's raw value once. Re-summing these small windows avoids
  // accumulation of roundoff from indefinitely adding and subtracting values.
  private double mean(double current, int n) {
    if (count < FIRST + n - 1) return Double.NaN;
    double sum = current;
    for (int k = 1; k < n; k++) sum += rawHistory[(count - k) % LONG];
    return sum / n;
  }
}
