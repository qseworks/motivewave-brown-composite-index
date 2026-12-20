package local.brown.composite;

import local.brown.composite.ResearchRules.Inputs;
import static local.brown.composite.Checks.*;
import static local.brown.composite.ResearchRules.Event.*;
import static local.brown.composite.ResearchRules.parse;

final class RuleChecks {
  private static final Inputs OFF = new Inputs(false, "", "", "");
  private static final Inputs SUPPORT = new Inputs(true, "40", "100", "101");
  private static final Inputs RESISTANCE = new Inputs(true, "60", "110", "111");
  private static final ResearchRules BOTH = parse(SUPPORT, RESISTANCE, 1);

  static void run() {
    test("No implied alert when values are present but switches are off", () -> {
      var off = parse(new Inputs(false, "40", "100", "101"), OFF, 1);
      check(!off.active() && off.status().isEmpty(), "off status");
      check(off.match(42, 40, 43, 100, 104, 102) == null, "disabled");
    });
    test("Strict trough and peak, inclusive CI tolerance and zone edges", () -> {
      check(BOTH.match(41,39,41,100,103,102) == BULLISH, "lower edge");
      check(BOTH.match(43,41,42,101,103,102) == BULLISH, "upper edge");
      check(BOTH.match(58,59,58,108,110,109) == BEARISH, "lower edge");
      check(BOTH.match(59,61,60,108,111,109) == BEARISH, "upper edge");
      check(BOTH.match(43,41.00001,42,101,103,102) == null, "beyond tolerance");
      check(BOTH.match(59,61.00001,60,108,111,109) == null, "beyond tolerance");
    });
    test("No turn, plateau, missing predecessor or missing price", () -> {
      for (double[] c : new double[][]{{39,40,42},{40,40,42},{41,40,40},{42,40,39},
                                      {Double.NaN,40,43},{42,Double.NaN,43},{42,40,Double.NaN}})
        check(BOTH.match(c[0],c[1],c[2],100,104,102) == null, "false trough");
      check(BOTH.match(56,60,60,108,110,109) == null, "flat peak");
      check(BOTH.match(42,40,43,Float.NaN,104,102) == null, "invalid low");
      check(BOTH.match(58,60,59,108,Float.POSITIVE_INFINITY,109) == null, "invalid high");
      check(BOTH.match(42,40,43,100,101,102) == null, "impossible range");
    });
    test("No oscillator-only, wrong-side, overshoot or boundary-close match", () -> {
      check(BOTH.match(42,40,43,102,104,103) == null, "no support touch");
      check(BOTH.match(58,60,59,108,109,108) == null, "no resistance touch");
      check(BOTH.match(42,40,43,99,104,102) == null, "pierced support");
      check(BOTH.match(58,60,59,107,112,109) == null, "pierced resistance");
      check(BOTH.match(42,40,43,100,104,101) == null, "closed on upper boundary");
      check(BOTH.match(58,60,59,108,111,110) == null, "closed on lower boundary");
      check(BOTH.match(42,40,43,108,111,109) == null, "turn and zone disagree");
      check(parse(SUPPORT, OFF, 1).match(58,60,59,108,111,109) == null, "off bearish");
      check(parse(OFF, RESISTANCE, 1).match(42,40,43,100,104,102) == null, "off bullish");
    });
    test("A previous touch cannot confirm a later turn or vice versa", () -> {
      check(BOTH.match(44,42,40,100,104,102) == null, "touch without turn");
      check(BOTH.match(42,40,43,103,106,104) == null, "late turn");
      check(BOTH.match(40,43,45,100,104,102) == null, "late touch");
    });
    test("Blank, non-finite, reversed, collapsed and invalid entries fail closed", () -> {
      for (var bad : new Inputs[]{new Inputs(true,"","100","101"),
          new Inputs(true,"40",null,"101"), new Inputs(true,"40","100","  "),
          new Inputs(true,"40","100","99"), new Inputs(true,"40","100","100"),
          new Inputs(true,"40","100","100.0000001"), new Inputs(true,"NaN","100","101"),
          new Inputs(true,"40","Infinity","102"), new Inputs(true,"40","1,2","101"),
          new Inputs(true,"0x1p0","100","101"), new Inputs(true,"201","100","101"),
          new Inputs(true,"-101","100","101"),new Inputs(true,"40","0","9".repeat(80))}) {
        var result = parse(bad, RESISTANCE, 1);
        check(!result.active() && result.status().startsWith("Research off"), "no error for " + bad);
        check(result.match(58,60,59,108,111,109) == null, "invalid pair partly enabled");
      }
      for (double t : new double[]{-0.1, 300.1, Double.NaN, Double.POSITIVE_INFINITY})
        check(!parse(SUPPORT, RESISTANCE, t).active(), "invalid tolerance");
    });
    test("Explicit zero and negative levels, decimal boundary precision", () -> {
      var exact = parse(new Inputs(true," 0 ","-1","0"), OFF, 0);
      check(exact.match(2,0,3,-1,2,1) == BULLISH, "zero is a value");
      check(exact.match(2,0.00001,3,-1,2,1) == null, "exact tolerance");
      var decimal = parse(new Inputs(true,"-10.3","100.2","101.1"), OFF, .5);
      check(decimal.match(-9,-10,-9,100.2f,102,101.1f) == null, "equal low boundary");
      check(decimal.match(-9,-10,-9,100.2f,102,Math.nextUp(101.1f)) == BULLISH, "next float");
    });
  }
}
