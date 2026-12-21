package local.brown.composite;

import java.nio.file.Path;

public final class Checks {
  private static int passed, assertions;

  public static void main(String[] args) throws Exception {
    MathChecks.run();
    RuleChecks.run();
    SdkChecks.run(Path.of(args[0]));
    AutoChecks.run();
    DensityChecks.run();
    Preview.run(Path.of(args[1]));
    System.out.printf("%nPASS · %d checks, %d assertions%n", passed, assertions);
  }

  static void test(String name, Runnable action) {
    try {
      action.run();
      System.out.println("ok " + (++passed) + " · " + name);
    } catch (Throwable t) {
      throw new AssertionError("Failed · " + name, t);
    }
  }

  static void check(boolean ok, String message) {
    assertions++;
    if (!ok) throw new AssertionError(message);
  }
  static void near(double actual, double expected) {
    check(Math.abs(actual - expected) <= 2e-10, "expected " + expected + ", got " + actual);
  }
  static void missing(double value) { check(Double.isNaN(value), "unexpected " + value); }
}
