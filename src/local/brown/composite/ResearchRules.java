package local.brown.composite;

import java.util.regex.Pattern;

/** Original, opt-in, same-confirmation-bar research rules, version 1. */
record ResearchRules(Level support, Level resistance, double tolerance, String problem) {
  enum Event { BULLISH, BEARISH }
  record Inputs(boolean enabled, String oscillator, String bottom, String top) {}
  record Level(double oscillator, float bottom, float top) {}
  static final ResearchRules OFF = new ResearchRules(null, null, 0, "");
  private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)");

  static ResearchRules parse(Inputs bull, Inputs bear, double tolerance) {
    if (!bull.enabled() && !bear.enabled()) return OFF;
    try {
      if (!Double.isFinite(tolerance) || tolerance < 0 || tolerance > 300)
        throw new IllegalArgumentException("Tolerance must be 0 to 300 CI points");
      return new ResearchRules(level(bull, "Support"), level(bear, "Resistance"), tolerance, "");
    } catch (IllegalArgumentException e) {
      // Do not silently arm one side of an invalid two-sided configuration.
      return new ResearchRules(null, null, 0, e.getMessage());
    }
  }

  private static Level level(Inputs inputs, String name) {
    if (!inputs.enabled()) return null;
    double target = number(inputs.oscillator(), name + " CI");
    if (target < -100 || target > 200)
      throw new IllegalArgumentException(name + " CI must be between -100 and 200");
    float bottom = price(inputs.bottom(), name + " low");
    float top = price(inputs.top(), name + " high");
    if (!(bottom < top)) throw new IllegalArgumentException(name + " needs low < high");
    return new Level(target, bottom, top);
  }

  private static double number(String text, String field) {
    String value = text == null ? "" : text.strip();
    if (NUMBER.matcher(value).matches()) {
      double result = Double.parseDouble(value);
      if (Double.isFinite(result)) return result;
    }
    throw new IllegalArgumentException("Enter " + field + " as a decimal");
  }

  // SDK OHLC uses float. Compare zone boundaries at the same precision so a
  // close equal to e.g. 101.1 cannot pass a strict reclaim through rounding.
  private static float price(String text, String field) {
    double value = number(text, field);
    float result = (float) value;
    if (!Float.isFinite(result) || (result == 0 && value != 0))
      throw new IllegalArgumentException(field + " outside price precision");
    return result;
  }

  boolean active() { return support != null || resistance != null; }

  String status() {
    if (!problem.isEmpty()) return "Research off · " + problem;
    if (!active()) return "";
    return "Research v1 · " + (support == null ? "Bearish" :
        resistance == null ? "Bullish" : "Bullish + bearish");
  }

  // The caller must supply three consecutive, completed oscillator samples.
  // Only the price range and close of the last (confirmation) bar qualify.
  Event match(double left, double pivot, double now, float low, float high, float close) {
    if (!active() || !Double.isFinite(left) || !Double.isFinite(pivot) || !Double.isFinite(now)
        || !Float.isFinite(low) || !Float.isFinite(high) || !Float.isFinite(close)
        || low > close || high < close) return null;
    if (support != null && left > pivot && now > pivot
        && Math.abs(pivot - support.oscillator()) <= tolerance
        && low >= support.bottom() && low <= support.top() && close > support.top()) return Event.BULLISH;
    if (resistance != null && left < pivot && now < pivot
        && Math.abs(pivot - resistance.oscillator()) <= tolerance
        && high <= resistance.top() && high >= resistance.bottom() && close < resistance.bottom()) return Event.BEARISH;
    return null;
  }
}
