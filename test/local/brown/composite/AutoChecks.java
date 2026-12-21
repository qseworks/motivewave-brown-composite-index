package local.brown.composite;

import java.util.List;
import local.brown.composite.AutoLevels.Bar;
import static local.brown.composite.Checks.*;
import static local.brown.composite.ResearchRules.Event.*;
import static local.brown.composite.StudySettings.*;
import static local.brown.composite.StudySettings.Evidence.*;

final class AutoChecks {
  static void run() {
    test("Two recurring turns and independent retracements confirm both directions", AutoChecks::fixture);
    test("Reject single or clustered CI pivots and extreme references", AutoChecks::oscillator);
    test("Reject one leg, invalidated zone, tied price pivot or no confluence", AutoChecks::price);
    test("Confirmation bar must turn, touch and finish beyond the zone", AutoChecks::reaction);
    test("Insufficient history, expired references, gaps and malformed prices", AutoChecks::history);
    test("First possible match on close 225 and reseed after a gap", AutoChecks::first);
    test("Default automatic marks and exact values agree with an independent fixture", AutoChecks::defaults);
    test("700 incremental prefixes, forming updates, append-only stability and reload", AutoChecks::prefix);
    test("Automatic opt-in, suppression, reclose and replay", AutoChecks::alerts);
    test("Manual override, invalid entries, explicit off and display controls", AutoChecks::modes);
    test("Automatic markers respond to price corrections and incomplete history", AutoChecks::correction);
  }

  // In the reference window the two independent swings are 90 -> 110
  // and 93.82 -> 110. Their .500 and .618 retracements coincide near 100.
  private static Bar[] bars() {
    var b = new Bar[201];
    java.util.Arrays.fill(b, new Bar(50,99,101,100));
    b[30] = new Bar(-20,99,101,100);
    b[31] = new Bar(120,99,101,100);
    b[60] = new Bar(39,99,101,100);
    b[120] = new Bar(41,99,101,100);
    b[80] = new Bar(50,90,101,100);
    b[85] = new Bar(50,99,110,100);
    b[130] = new Bar(50,93.82f,101,100);
    b[135] = new Bar(50,99,110,100);
    b[199] = new Bar(50,99,102,101.5f);
    b[200] = new Bar(40,99,101,100);
    return b;
  }
  private static final Bar UP = new Bar(45,100,102,101);
  private static Bar mirror(Bar b) {
    return new Bar(100-b.ci(), 200-b.high(), 200-b.low(), 200-b.close());
  }
  private static AutoLevels load(Bar[] bars) {
    var a = new AutoLevels();
    for (var b : bars) a.append(b);
    return a;
  }
  private static void fixture() {
    for (boolean bull : List.of(true,false)) {
      var b = bars();
      if (!bull) java.util.Arrays.setAll(b, i -> mirror(b[i]));
      var a = load(b);
      Bar now = bull ? UP : mirror(UP);
      var hit = a.match(now);
      check(hit != null && hit.event() == (bull ? BULLISH : BEARISH), "side");
      near(hit.level().oscillator(), bull ? 40 : 60);
      check(hit.olderTurn()==141 && hit.recentTurn()==81, "prior CI dates");
      check(hit.olderEnd()==116 && hit.recentEnd()==66, "swing confirmation dates");
      near(hit.olderRatio(), .5);
      near(hit.recentRatio(), .618);
      check(Math.abs(hit.level().bottom()-99.793) < .002 && Math.abs(hit.level().top()-100.207) < .002, "zone");
      check(hit.equals(a.match(now)), "state changed during match");
    }
  }
  private static void oscillator() {
    for (int mode = 0; mode < 6; mode++) {
      var b = bars();
      switch (mode) {
        case 0 -> b[60] = b[0];
        case 1 -> { b[118] = b[60]; b[60] = b[0]; }
        case 2 -> { b[198] = b[120]; b[120] = b[0]; }
        case 3 -> { b[30] = b[0]; b[31] = b[0]; }
        case 4 -> b[200] = new Bar(35,99,101,100);
        case 5 -> b[60] = new Bar(34,99,101,100);
      }
      check(load(b).match(UP) == null, "oscillator mismatch " + mode);
    }
    var b = bars();
    b[200] = new Bar(37,99,101,100);
    check(load(b).match(UP) != null, "inclusive 3 point difference");
  }
  private static void price() {
    for (int mode = 0; mode < 6; mode++) {
      var b = bars();
      switch (mode) {
        case 0 -> b[130] = b[0];
        case 1 -> b[150] = new Bar(50,99,101,99.5f);
        case 2 -> b[131] = b[130];
        case 3 -> b[130] = new Bar(50,90,101,100);
        case 4 -> b[199] = b[0];
        case 5 -> { b[198] = b[135]; b[135] = b[0]; }
      }
      check(load(b).match(UP) == null, "price mismatch " + mode);
    }
  }
  private static void reaction() {
    var a = load(bars());
    var l = a.match(UP).level();
    for (Bar b : List.of(new Bar(40,100,102,101), new Bar(39,100,102,101),
        new Bar(45,99,102,101), new Bar(45,101,102,101), new Bar(45,100,102,l.top()),
        new Bar(45,100,102,100), new Bar(45,100,102,103)))
      check(a.match(b) == null, "wrong reaction " + b);
    for (float x : new float[]{l.bottom(), l.top()})
      check(a.match(new Bar(45,x,102,101)) != null, "edge touch");
    a.append(new Bar(45,99,102,101));
    check(a.match(UP) == null, "a late touch was carried forward");
  }
  private static void history() {
    var a = new AutoLevels();
    var b = bars();
    for (int i=1;i<b.length;i++) a.append(b[i]);
    check(a.match(UP) == null, "short by one");
    for (Bar gap : new Bar[]{null, new Bar(Double.NaN,99,101,100), new Bar(50,99,101,110),
        new Bar(50,Float.NaN,101,100), new Bar(50,99,Float.POSITIVE_INFINITY,100)}) {
      b[54] = gap;
      check(load(b).match(UP) == null, "gap");
    }
    a = load(bars());
    b = bars();
    for (int i=0;i<201;i++) a.append(i==60 ? b[0] : b[i]);
    check(a.match(UP) == null, "expired CI pivot leaked");
    for (Bar bar : b) a.append(bar);
    check(a.match(UP) != null, "window recovery");
  }

  // These zero-based results use an independent batch implementation over
  // float-rounded trigonometric samples. Negative indices denote SELL.
  private static final List<Integer> EXPECTED = List.of(268,298,-462,475,478,535,538,568);
  private static List<Integer> events(Harness h) {
    var list = new java.util.ArrayList<Integer>();
    for (int i=0;i<h.bars.size();i++) {
      var e = h.bars.get(i).evidence;
      if (!e.isEmpty()) list.add(e.get(MATCH) > 0 ? i : -i);
    }
    return list;
  }
  private static void first() {
    var h = new Harness(0);
    for (int i=44;i<=267;i++) h.bars.add(Harness.wave(i));
    h.load();
    check(h.bars.size()==224 && events(h).isEmpty(), "short history");
    h.bars.add(Harness.wave(268));
    h.last().closed = false;
    h.tick();
    check(h.last().evidence.isEmpty() && h.priceMarks().isEmpty(), "early match");
    h.close();
    check(h.bars.size()==225 && events(h).equals(List.of(224)), "first match");
    near(h.last().evidence.get(CI_LEVEL), 38.047929051305395);
    h.bars.set(0,new Harness.Bar(43,Float.NaN));
    h.update();
    check(events(h).isEmpty() && h.markers().isEmpty(), "invalid close counted");
    h.bars.add(1,Harness.wave(44));
    h.update();
    check(events(h).equals(List.of(225)), "reseed after invalid close");
  }

  private static void defaults() {
    var h = new Harness(700);
    h.load();
    check(h.study.getLabel().contains("Auto v1") && !rules(h.settings).canNotify(), "defaults");
    check(events(h).equals(EXPECTED), "batch " + events(h));
    check(h.markers().size()==8 && h.priceMarks().size()==8 && h.sent.isEmpty(), "default figures");
    var e = h.bars.get(268).evidence;
    near(e.get(CI_LEVEL),38.04789385399077);
    near(e.get(ZONE_LOW),95.4056167602539);
    near(e.get(ZONE_HIGH),95.92887115478516);
    near(h.bars.get(462).evidence.get(CI_LEVEL),93.05065351758944);
    for (int k=0;k<EXPECTED.size();k++) {
      int index = EXPECTED.get(k);
      var b = h.bars.get(Math.abs(index));
      check(h.markers().get(k).getTime()==b.time && h.priceMarks().get(k).getTime()==b.time, "bar");
      check(h.priceMarks().get(k).getText().getText().equals(index>0 ? "BUY":"SELL"), "side label");
      near(h.priceMarks().get(k).getValue(), index>0 ? b.low : b.high);
      near(h.markers().get(k).getValue(), b.ci());
    }
  }
  private static void prefix() {
    var full = new Harness(700);
    full.load();
    var h = new Harness(0);
    h.load();
    for (int i=0;i<700;i++) {
      var b = Harness.wave(i);
      h.bars.add(b);
      b.closed = false;
      h.study.onBarOpen(h.ctx);
      h.tick();
      check(b.evidence.isEmpty(), "preview evidence " + i);
      check(h.markers().stream().noneMatch(m -> m.getTime()==b.time), "preview mark " + i);
      h.close();
      check(b.evidence.equals(full.bars.get(i).evidence), "prefix " + i);
      for (int j=0;j<i;j++)
        check(h.bars.get(j).evidence.equals(full.bars.get(j).evidence), "repaint at " + j + " after " + i);
    }
    check(events(h).equals(EXPECTED) && h.sent.isEmpty(), "default live");
    for (int k=570;k<700;k++) h.bars.get(k).price(k*2);
    h.update();
    for (int j=0;j<570;j++)
      check(h.bars.get(j).evidence.equals(full.bars.get(j).evidence), "changed future " + j);
    h.study.clearState();
    h.load();
    check(h.priceMarks().size()==events(h).size() && h.sent.isEmpty(), "reload");
  }
  private static void alerts() {
    for (int mode=0;mode<5;mode++) {
      var h = new Harness(269);
      h.last().closed = false;
      h.settings.setValue(AUTO_NOTIFY, mode!=0);
      h.replay = mode==2;
      h.loading = mode==3;
      h.notifications = mode!=4;
      h.load();
      h.tick();
      check(h.priceMarks().isEmpty() && h.sent.isEmpty(), "early auto alert");
      h.close();
      h.close();
      h.update();
      h.study.clearState();
      h.load();
      h.close();
      check(h.markers().size()==1 && h.priceMarks().size()==1, "closed figure");
      check(h.sent.size()==(mode==1 ? 1 : 0), "alert gate " + mode);
      if (mode==1) check(h.sent.getFirst().message().contains("61.8%/78.6%"), "details");
    }
  }
  private static void modes() {
    var h = new Harness(700);
    h.load();
    h.settings.setValue(PRICE_MARKS,false);
    h.study.onSettingsUpdated(h.ctx);
    check(h.priceMarks().isEmpty() && h.markers().size()==8 && events(h).equals(EXPECTED), "hidden price");
    h.settings.setValue(BULL+USE,true);
    h.study.onSettingsUpdated(h.ctx);
    check(h.study.getLabel().contains("Research off") && events(h).isEmpty(), "invalid cannot fall back");
    h.examples(true,false);
    h.settings.setValue(AUTO,true);
    h.study.onSettingsUpdated(h.ctx);
    check(events(h).contains(130) && !events(h).contains(-462) && !events(h).contains(268), "manual override");
    h.settings.setValue(BULL+USE,false);
    h.study.onSettingsUpdated(h.ctx);
    check(events(h).equals(EXPECTED), "restore automatic");
    h.settings.setValue(AUTO,false);
    h.study.onSettingsUpdated(h.ctx);
    check(h.markers().isEmpty() && events(h).isEmpty() && h.sent.isEmpty(), "off");
  }
  private static void correction() {
    var h = new Harness(269);
    h.load();
    check(!h.last().evidence.isEmpty(), "fixture");
    h.last().low = 94;
    h.close();
    check(h.last().evidence.isEmpty() && h.markers().isEmpty() && h.priceMarks().isEmpty(), "stale correction");
    h.last().low = Harness.wave(268).low;
    h.close();
    check(h.markers().size()==1 && h.sent.isEmpty(), "restore");
    h.bars.get(110).closed = false;
    h.update();
    check(events(h).isEmpty(), "partial history");
    h.bars.get(110).closed = true;
    h.update();
    check(events(h).equals(List.of(268)), "repaired history");
  }
}
