package local.brown.composite;

import java.util.Arrays;
import java.util.Random;
import static local.brown.composite.Checks.*;

final class MathChecks {
  static void run() {
    test("Wilder RSI 14 known decimal sequence", MathChecks::fixture);
    test("RSI 3 simple seed, Wilder update and missing leading change", () -> {
      var ci = new CompositeIndex();
      for (double p : new double[]{10, 12, 11}) missing(ci.append(p).rsi3());
      near(ci.append(14).rsi3(), 100.0 * 5 / 6);
      near(ci.append(12).rsi3(), 100.0 * 10 / 18);
    });
    test("Every warmup boundary and first complete sums", MathChecks::warmup);
    test("Strictly rising closes", () -> extreme(1, 100));
    test("Strictly falling closes", () -> extreme(-1, 0));
    test("Flat seed including zero prices", () -> extreme(0, 50));
    test("Nine-bar RSI difference, both signs, no clipping", MathChecks::signs);
    test("Independent weighted Wilder oracle, all windows and shifts", MathChecks::oracle);
    test("Non-finite close forces fresh contiguous history", MathChecks::gaps);
    test("Provisional changes and invalid ticks leave seed and rings untouched", MathChecks::previews);
  }

  private static void fixture() {
    double[] closes = {44.34,44.09,44.15,43.61,44.33,44.83,45.10,45.42,45.84,
        46.08,45.89,46.03,45.61,46.28,46.28,46,46.03,46.41,46.22,45.64};
    double[] expected = {70.464135021097,66.249618553555,66.480941834713,
        69.346853162909,66.294712658926,57.915020670086};
    var ci = new CompositeIndex();
    for (int i = 0; i < closes.length; i++) {
      double rsi = ci.append(closes[i]).rsi14();
      if (i < 14) missing(rsi);
      else near(rsi, expected[i - 14]);
    }
  }

  private static void warmup() {
    var ci = new CompositeIndex();
    for (int i = 0; i < 58; i++) {
      var v = ci.append(Harness.wave(i).close);
      check(Double.isFinite(v.rsi3()) == (i >= 3), "RSI3 at " + i);
      check(Double.isFinite(v.rsi14()) == (i >= 14), "RSI14 at " + i);
      check(Double.isFinite(v.raw()) == (i >= 23), "raw at " + i);
      check(Double.isFinite(v.sma13()) == (i >= 35), "SMA13 at " + i);
      check(Double.isFinite(v.sma33()) == (i >= 55), "SMA33 at " + i);
      if (i == 23) near(v.raw(), 29.856336324062);
      if (i == 35) near(v.sma13(), 63.941184645179);
      if (i == 55) near(v.sma33(), 42.258395417834);
    }
  }

  private static void extreme(int direction, double expected) {
    var ci = new CompositeIndex();
    for (int i = 0; i < 125; i++) {
      var v = ci.append(direction * i);
      if (i >= 3) near(v.rsi3(), expected);
      if (i >= 14) near(v.rsi14(), expected);
      if (i >= 23) near(v.raw(), expected);
      if (i >= 35) near(v.sma13(), expected);
      if (i >= 55) near(v.sma33(), expected);
    }
  }

  private static void signs() {
    var up = new CompositeIndex();
    var down = new CompositeIndex();
    for (int i = 0; i <= 23; i++) {
      double p = i <= 14 ? 14 - i : (i - 14) * 10;
      var a = up.append(p);
      var b = down.append(-p);
      if (i == 23) {
        check(a.raw() > 100 && b.raw() < 0, "lost negative or above-100 output");
        near(a.raw() + b.raw(), 100);
      }
    }
  }

  // Independent closed form. The first n changes have equal weight. Each later
  // change decays the prior batch by (n-1)/n. Scale cancels in gain / movement.
  private static double weighted(double[] p, int t, int n) {
    double weight = 1, gains = 0, movement = 0;
    for (int k = t; k > 0; k--) {
      double change = p[k] - p[k - 1];
      if (change > 0) gains += weight * change;
      movement += weight * Math.abs(change);
      if (k > n) weight *= (n - 1.0) / n;
    }
    return movement == 0 ? 50 : gains * 100 / movement;
  }

  private static void oracle() {
    var random = new Random(5913);
    double[] close = new double[512], raw = new double[close.length];
    close[0] = 101.125;
    var ci = new CompositeIndex();
    for (int i = 0; i < close.length; i++) {
      if (i > 0) close[i] = (float) (close[i - 1] + (random.nextInt(19) - 9) / 13.0);
      var v = ci.append(close[i]);
      if (i >= 3) near(v.rsi3(), weighted(close, i, 3));
      if (i >= 14) near(v.rsi14(), weighted(close, i, 14));
      if (i < 23) continue;
      double slow = weighted(close, i, 14) - weighted(close, i - 9, 14);
      double fast = 0;
      for (int j = i - 2; j <= i; j++) fast += weighted(close, j, 3) / 3;
      raw[i] = slow + fast;
      near(v.raw(), raw[i]);
      if (i >= 35) near(v.sma13(), Arrays.stream(raw, i-12, i+1).average().orElseThrow());
      if (i >= 55) near(v.sma33(), Arrays.stream(raw, i-32, i+1).average().orElseThrow());
    }
  }

  private static void gaps() {
    var ci = new CompositeIndex();
    for (int i = 0; i < 90; i++) ci.append(i);
    for (double gap : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
      check(ci.append(gap).equals(CompositeIndex.Sample.EMPTY), "invalid close produced a value");
      var fresh = new CompositeIndex();
      for (int i = 0; i < 100; i++) {
        double p = Harness.wave(i).close;
        check(fresh.append(p).equals(ci.append(p)), "cross-gap state at " + i);
      }
    }
  }

  private static void previews() {
    var staged = new CompositeIndex();
    var direct = new CompositeIndex();
    for (int i = 0; i < 300; i++) {
      double p = Harness.wave(i).close;
      staged.preview(p + 1000);
      staged.preview(Double.NaN);
      var expected = direct.append(p);
      check(staged.preview(p).equals(expected), "preview at " + i);
      check(staged.append(p).equals(expected), "commit at " + i);
    }
  }
}
