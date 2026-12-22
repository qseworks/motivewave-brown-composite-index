package local.brown.composite;

import com.motivewave.platform.sdk.common.desc.PathDescriptor;
import com.motivewave.platform.sdk.study.Study;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.jar.JarFile;
import static local.brown.composite.Checks.*;
import static local.brown.composite.ResearchRules.Event.*;
import static local.brown.composite.StudySettings.*;
import static local.brown.composite.StudySettings.Value.*;

final class SdkChecks {
  static void run(Path jar) {
    test("Packaged entry point, Java 25 target and class whitelist", () -> archive(jar));
    test("Independent oscillator pane, native styles, axis and cursor exports", SdkChecks::pane);
    test("Empty series, bar completion and each path's warmup", SdkChecks::warmup);
    test("Tick preview replaces exactly one bar, close and updates disabled", SdkChecks::updates);
    test("Every prefix agrees with a reload, including next-bar opens", SdkChecks::prefixes);
    test("Prepend, retained completion flags, correction, shrink and new series", SdkChecks::history);
    test("Price gap continues, invalid close clears stale values and breaks paths", SdkChecks::gap);
    test("Explicit oscillator-only mode, unchanged plots when enabled", SdkChecks::off);
    test("Incomplete or invalid settings visible, safe, reversible", SdkChecks::invalid);
    test("Same-bar markers require three completed CI values", SdkChecks::needed);
    test("Bullish confirmation on close only, never on pivot", () -> live(true));
    test("Bearish confirmation on close only, never on pivot", () -> live(false));
    test("No price touch, no CI turn, wrong side or a late confirmation", SdkChecks::mismatch);
    test("Full reload, recalculation and repeated close do not send history", SdkChecks::historyMarkers);
    test("Replay, loading, stale chart and disabled platform notifications", SdkChecks::muted);
    test("One alert per live close, re-arm only on a new eligible bar", SdkChecks::rearm);
    test("Hidden marker still permits explicitly enabled notification", () -> {
      var h = pending(true);
      var visible = h.settings.getMarker(BULL + MARK);
      var hidden = new com.motivewave.platform.sdk.common.MarkerInfo(visible.getType(), visible.getSize(),
          visible.getFillColor(), visible.getOutlineColor(), false);
      h.settings.setValue(BULL + MARK, hidden);
      h.study.onSettingsUpdated(h.ctx);
      h.close();
      check(h.markers().isEmpty() && h.priceMarks().isEmpty() && h.sent.size() == 1,
          "marker toggle mixed with notifications");
    });
    test("Replacement SDK wrapper preserves an observed live close", () -> {
      var h = pending(false);
      h.replaceWrapper();
      h.close();
      check(h.sent.size() == 1 && h.markers().size() == 1, "lost observed close");
    });
    test("Unseen closed bar cannot trigger on a newly loaded series", () -> {
      var h = pending(false);
      var historical = new Harness(103);
      h.study.onNewDataSeries(historical.ctx);
      h.study.onBarClose(historical.ctx);
      check(historical.sent.isEmpty() && h.markers().size() == 1, "leaked watch across series");
    });
    test("Corrected bar removes the prior marker without a second notification", SdkChecks::correction);
    test("BUY below support bar, SELL above resistance bar with matching CI marks", SdkChecks::marks);
    test("Independent price and CI display controls preserve data and signals", SdkChecks::visibility);
    test("Both views replace, suppress and remove marks together", SdkChecks::markLifecycle);
  }

  private static void marks() {
    var h = new Harness(157);
    h.load();
    check(h.priceMarks().isEmpty() && h.markers().isEmpty(), "auto mark during warmup");
    h.examples(true, true);
    h.study.onSettingsUpdated(h.ctx);
    check(h.study.getRuntimeDescriptor().isPricePlotRequired(), "price figures not routed");
    check(h.priceMarks().size() == 2 && h.markers().size() == 2, "missing marks");
    for (int k = 0; k < 2; k++) {
      boolean up = k == 1;
      var bar = h.bars.get(up ? 130 : 102);
      var price = h.priceMarks().get(k);
      var panel = h.markers().get(k);
      check(price != panel && price.getTime() == bar.time && panel.getTime() == bar.time,
          "wrong time or sharing figure instances");
      near(price.getValue(), up ? bar.low : bar.high);
      near(panel.getValue(), bar.ci());
      for (var mark : List.of(price, panel)) {
        check((up ? "BUY" : "SELL").equals(mark.getText().getText()), "missing label");
        check(mark.getPosition().name().equals(up ? "BOTTOM" : "TOP"), "direction");
        check(mark.getTextPosition() == mark.getPosition(), "text on wrong side");
        check(mark.getText().isShowOutline() && mark.getText().getBackground() != null,
            "blank label background");
      }
    }
    check(h.sent.isEmpty(), "alerts during historical render");
  }

  private static void visibility() {
    for (boolean panel : List.of(true, false)) for (boolean price : List.of(true, false)) {
      var h = pending(true);
      var plots = h.last().values.clone();
      h.settings.setValue(PANEL_MARKS, panel);
      h.settings.setValue(PRICE_MARKS, price);
      h.study.onSettingsUpdated(h.ctx);
      h.tick();
      check(h.priceMarks().isEmpty() && h.markers().isEmpty(), "provisional mark");
      h.close();
      h.close();
      check(h.markers().size() == (panel ? 1 : 0), "panel toggle");
      check(h.priceMarks().size() == (price ? 1 : 0), "price toggle");
      check(h.sent.size() == 1 && h.last().values.equals(plots), "display changed data or alert");
      h.settings.setValue(PRICE_MARKS, false);
      h.settings.setValue(PANEL_MARKS, false);
      h.study.onSettingsUpdated(h.ctx);
      check(h.priceMarks().isEmpty() && h.markers().isEmpty(), "stale mark after hiding");
    }
  }

  private static void markLifecycle() {
    var h = pending(false);
    h.replay = true;
    h.close();
    h.update();
    h.study.recalculate(h.ctx);
    h.close();
    check(h.priceMarks().size() == 1 && h.markers().size() == 1 && h.sent.isEmpty(), "replay");
    h.last().high = 104.0f;
    h.close();
    check(h.priceMarks().isEmpty() && h.markers().isEmpty(), "stale mark after correction");
    h.last().high = 104.4f;
    h.close();
    check(h.priceMarks().size() == 1 && h.markers().size() == 1, "missing restored match");
    h.settings.setValue(BEAR + TARGET, "");
    h.study.onSettingsUpdated(h.ctx);
    check(h.markers().isEmpty() && h.priceMarks().isEmpty(), "invalid setup left marks");
    h.examples(true,true);
    h.update();
    h.study.clearState();
    check(h.markers().isEmpty() && h.priceMarks().isEmpty(), "markers survived clearState");
  }

  private static void archive(Path jar) {
    try (var file = new JarFile(jar.toFile())) {
      var type = BrownCompositeIndex.class;
      check(type.getProtectionDomain().getCodeSource().getLocation().toURI().equals(jar.toAbsolutePath().toUri()),
          "entry point not loaded from candidate");
      int entries = 0;
      for (var entry : file.stream().toList()) {
        if (entry.isDirectory() || entry.getName().equals("META-INF/MANIFEST.MF")) continue;
        check(entry.getName().matches("local/brown/composite/(BrownCompositeIndex|CompositeIndex|ResearchRules|AutoLevels|StudySettings)(\\$\\w+)?\\.class"),
            "unexpected package entry " + entry.getName());
        try (var in = file.getInputStream(entry)) {
          byte[] bytes = in.readNBytes(8);
          check(bytes[6] == 0 && bytes[7] == 69, "class target");
        }
        entries++;
      }
      check(entries >= 4 && type.getSuperclass() == Study.class, "SDK entry class");
    } catch (IOException e) { throw new UncheckedIOException(e); }
    catch (java.net.URISyntaxException e) { throw new AssertionError(e); }
  }

  private static void pane() {
    var h = new Harness(0);
    var header = h.study.getHeader();
    check("qseworks".equals(header.menu()), "study menu");
    check(!header.overlay() && !header.studyOverlay() && !header.strategy() && header.signals(), "study type");
    check(header.barUpdatesByDefault() && h.study.getMinBars() == 225, "bar defaults");
    var rd = h.study.getRuntimeDescriptor();
    var plot = rd.getDefaultPlot();
    check(rd.getRangeKeys().equals(List.of(CI,SMA13,SMA33)), "range keys");
    check(plot.getFixedTopValue() == null && plot.getFixedBottomValue() == null
        && plot.getMinTopValue() == null && plot.getMaxBottomValue() == null, "clamp");
    check(plot.getHorizontalLines().isEmpty() && plot.getGuides().isEmpty(), "extra levels");
    check(rd.getSignals().size() == 2 && plot.getPaths().size() == 3
        && plot.getIndicators().size() == 3 && rd.getExportedValues().size() == 7, "native outputs");
    check(rd.getPricePlot().getPaths().isEmpty(), "uses price plot");
    near(plot.getMinTick(), .01);
    var colors = new HashSet<Integer>();
    for (var key : Value.values()) {
      String id = (String) plot.getPaths().get(key);
      var path = h.settings.getPath(id);
      check(path.isEnabled() && path.isShowPath() && !path.isContinuous(), "missing/gapped " + key);
      check(path.getStrokeWidth() >= 1.5 && colors.add(path.getColor().getRGB()), "style " + key);
      check(h.study.getSettingsDescriptor().getSetting(id) instanceof PathDescriptor, "editable path");
      var indicator = h.settings.getIndicator((String) plot.getIndicators().get(key));
      check(indicator.isEnabled() && !indicator.isShowLine(), "axis labels");
      var formatter = rd.getExportedValue(key).getFormatter();
      check("-17.38".equals(formatter.format(-17.379)), "signed export");
      check("—".equals(formatter.format(null)), "empty export");
    }
  }

  private static void warmup() {
    var h = new Harness(0);
    h.load();
    h.tick();
    h.study.onBarClose(h.ctx);
    check(h.markers().isEmpty(), "empty series");
    for (int i = 0; i < 60; i++) h.bars.add(Harness.wave(i));
    h.update();
    for (int i = 0; i < h.bars.size(); i++) {
      var b = h.bars.get(i);
      check(b.complete, "unmarked history");
      for (var k : Value.values()) {
        int first = switch (k) { case CI -> 23; case SMA13 -> 35; case SMA33 -> 55; };
        check(b.values.containsKey(k) == (i >= first), "missing output " + k);
        check(b.breaks.contains(k) == (i < first), "path gap " + k);
      }
    }
  }

  private static void updates() {
    var h = new Harness(97);
    h.last().closed = false;
    h.load();
    check(!h.last().complete && h.last().values.size() == 3, "live default");
    var historical = h.bars.get(95).values.clone();
    h.closeReads = 0;
    for (float p : new float[] {88,113,Float.NaN,110}) {
      h.last().price(p);
      h.tick();
      var reloaded = new Harness(97);
      reloaded.last().price(p);
      reloaded.load();
      check(h.last().values.equals(reloaded.last().values), "intrabar drift");
      check(historical.equals(h.bars.get(95).values), "changed previous bar");
    }
    check(h.closeReads == 4, "reread full series on every tick");
    h.settings.setBarUpdates(false);
    h.study.onSettingsUpdated(h.ctx);
    check(!h.last().complete && h.last().values.isEmpty(), "bar updates disabled");
    h.close();
    check(h.last().complete && h.last().values.size() == 3, "final close missing");
  }

  private static void prefixes() {
    var full = new Harness(170);
    full.load();
    var growing = new Harness(0);
    growing.load();
    for (int i = 0; i < full.bars.size(); i++) {
      growing.bars.add(Harness.wave(i));
      growing.last().closed = false;
      growing.study.onBarOpen(growing.ctx);
      check(growing.last().values.equals(full.bars.get(i).values), "open " + i);
      growing.close();
      check(growing.last().values.equals(full.bars.get(i).values), "closed " + i);
    }
    for (int i = 0; i < 170; i++)
      check(growing.bars.get(i).values.equals(full.bars.get(i).values), "repaint " + i);
  }

  private static void history() {
    var h = new Harness(130);
    var earlier = List.copyOf(h.bars.subList(0, 30));
    h.bars.subList(0,30).clear();
    h.load();
    double truncated = h.last().ci();
    h.bars.addAll(0,earlier);
    h.update();
    var clean = new Harness(130);
    clean.load();
    check(truncated != h.last().ci(), "no re-seed");
    check(clean.last().values.equals(h.last().values), "prepended prefix");
    h.bars.get(93).price(111);
    clean.bars.get(93).price(111);
    h.update();
    clean.load();
    check(clean.last().values.equals(h.last().values), "historical correction");
    h.bars.subList(25,130).clear();
    h.update();
    check(h.last().values.size() == 1, "shortened history");
    var other = new Harness(97);
    h.study.onNewDataSeries(other.ctx);
    var expected = new Harness(97);
    expected.load();
    check(other.last().values.equals(expected.last().values), "new series");
  }

  private static void gap() {
    var h = new Harness(155);
    h.load();
    h.bars.get(80).price(9999);
    h.update();
    check(h.bars.get(80).values.size() == 3, "finite jump");
    h.bars.get(80).price(Float.NaN);
    h.update();
    for (int i = 80; i <= 136; i++) {
      var b = h.bars.get(i);
      int count = i < 104 ? 0 : i < 116 ? 1 : i < 136 ? 2 : 3;
      check(b.values.size() == count && b.breaks.size() == 3-count, "invalid data at " + i);
    }
    h.bars.get(80).price(Harness.wave(80).close);
    h.update();
    check(h.bars.get(81).breaks.isEmpty(), "stale path breaks");
  }

  private static Harness pending(boolean up) {
    var h = new Harness(up ? 131 : 103);
    h.examples(up, !up);
    h.last().closed = false;
    h.load();
    return h;
  }

  private static void off() {
    var h = new Harness(157);
    var base = new Harness(157);
    base.settings.setValue(AUTO, false);
    h.examples(false,false);
    base.load();
    h.load();
    for (var setup : List.of(base, h)) {
      check(setup.markers().isEmpty() && setup.sent.isEmpty(), "off produced output");
      check(setup.study.getLabel().equals("Brown Composite Index"), "unexpected status");
    }
    h.examples(true,true);
    h.study.onSettingsUpdated(h.ctx);
    check(h.markers().size() == 2 && h.sent.isEmpty(), "enabled history");
    for (int i = 0; i < 157; i++)
      check(h.bars.get(i).values.equals(base.bars.get(i).values), "changed raw/averages");
    h.examples(false,false);
    h.study.onSettingsUpdated(h.ctx);
    check(h.markers().isEmpty(), "stale after off");
    var disabled = pending(true);
    disabled.settings.setValue(BULL + USE, false);
    disabled.study.onSettingsUpdated(disabled.ctx);
    disabled.close();
    check(disabled.markers().isEmpty() && disabled.sent.isEmpty(), "disabled live");
  }

  private static void invalid() {
    var h = new Harness(131);
    h.settings.setValue(BULL + USE, true);
    h.load();
    check(h.study.getLabel().contains("Research off") && h.study.getLabel().contains("Support CI"),
        "blank not flagged");
    h.examples(true,true);
    h.settings.setValue(BEAR + LOW, "106");
    h.study.onSettingsUpdated(h.ctx);
    check(h.study.getLabel().contains("Resistance needs low < high"), "no status");
    check(h.markers().isEmpty() && h.last().values.size() == 3, "fail closed, keep pane");
    h.settings.setValue(BEAR + LOW, "104.2");
    h.study.onSettingsUpdated(h.ctx);
    check(h.study.getLabel().contains("Bullish + bearish") && h.markers().size() == 2, "recovery");
    check(h.sent.isEmpty(), "settings emitted notification");
  }

  private static void needed() {
    var h = new Harness(25);
    h.examples(true, true);
    h.settings.setValue(TOLERANCE,300.0);
    h.settings.setValue(BULL + LOW,"0");
    h.settings.setValue(BULL + HIGH,"96.8");
    h.last().closed = false;
    h.load();
    h.close();
    check(h.markers().isEmpty() && h.sent.isEmpty(), "only two CI values");
    var missing = pending(true);
    missing.bars.get(129).closed = false;
    missing.close();
    check(missing.markers().isEmpty() && missing.sent.isEmpty(), "incomplete pivot");
    var gap = pending(true);
    gap.bars.get(124).price(Float.NaN);
    gap.update();
    gap.close();
    check(gap.sent.isEmpty() && gap.markers().isEmpty(), "gap match");
  }

  private static void live(boolean bullish) {
    var h = pending(bullish);
    h.tick();
    h.tick();
    h.study.onBarClose(h.ctx); // incomplete bar, even if the callback name says close
    check(h.markers().isEmpty() && h.sent.isEmpty(), "provisional marker or alert");
    h.close();
    check(h.markers().size() == 1 && h.sent.size() == 1, "expected marker and notification");
    var marker = h.markers().getFirst();
    check(marker.getTime() == h.last().time, "backdated marker");
    near(marker.getValue(), h.last().ci());
    var n = h.sent.getFirst();
    check(n.index() == h.bars.size() - 1 && n.event() == (bullish ? BULLISH : BEARISH), "direction/time");
    near(n.close().doubleValue(), h.last().close);
    check(n.message().contains("research v1") && n.message().contains("zone"), "missing context");
    h.close();
    h.update();
    h.study.recalculate(h.ctx);
    h.close();
    check(h.sent.size() == 1 && h.markers().size() == 1, "duplicate on repeated close");
  }

  private static void mismatch() {
    for (int change = 0; change < 4; change++) {
      var h = pending(true);
      switch (change) {
        case 0 -> h.last().low = 103.4f;
        case 1 -> h.settings.setValue(BULL + TARGET, "44");
        case 2 -> h.examples(false,true);
        case 3 -> h.last().low = 102.5f;
      }
      h.tick();
      h.close();
      check(h.last().evidence.isEmpty() && h.sent.isEmpty(), "mismatch " + change);
      if (change == 2) {
        // Switching from BUY to SELL during the preview rebuilds the prefix.
        // Only the earlier, historical SELL at index 102 should be drawn.
        check(h.markers().size() == 1 && h.markers().getFirst().getTime() == h.bars.get(102).time,
            "wrong-side change left incorrect historical marks");
      } else check(h.markers().isEmpty(), "unexpected historical mark");
    }
    var h = pending(true);
    h.last().low = 103.5f;
    h.close();
    h.bars.add(Harness.wave(131));
    h.last().low = 102.8f;
    h.last().closed = false;
    h.study.onBarOpen(h.ctx);
    h.close();
    check(h.sent.isEmpty() && h.markers().isEmpty(), "next-bar touch");
  }

  private static void historyMarkers() {
    var h = new Harness(131);
    h.examples(true,true);
    h.load();
    for (int pass = 0; pass < 3; pass++) {
      h.close();
      h.study.clearState();
      h.load();
      h.study.recalculate(h.ctx);
      h.update();
      check(h.sent.isEmpty() && h.markers().size() == 2, "historical duplicate");
      check(h.markers().getFirst().getTime() == h.bars.get(102).time, "bear timing");
      check(h.markers().getLast().getTime() == h.bars.get(130).time, "bull timing");
    }
  }

  private static void muted() {
    for (int mode = 0; mode < 5; mode++) {
      var h = pending(true);
      switch (mode) {
        case 0 -> h.replay = true;
        case 1 -> h.loading = true;
        case 2 -> h.latest = false;
        case 3 -> h.notifications = false;
        case 4 -> h.last().triggered.add(BULLISH);
      }
      h.tick();
      h.close();
      h.replay = h.loading = false;
      h.latest = h.notifications = true;
      h.close();
      check(h.markers().size() == 1 && h.sent.isEmpty(), "notification gate " + mode);
    }
  }

  private static void rearm() {
    var h = pending(false);
    h.examples(true,true);
    h.tick();
    h.close();
    h.last().triggered.clear();
    h.last().closed = false;
    h.study.clearState();
    h.load();
    h.close();
    check(h.sent.size() == 1, "same time sent twice after reload");
    for (int i = 103; i <= 130; i++) h.bars.add(Harness.wave(i));
    h.last().closed = false;
    h.study.onBarOpen(h.ctx);
    h.last().closed = true;
    h.update(); // bulk completion arrives ahead of the close callback
    h.close();
    check(h.sent.size() == 2 && h.sent.getLast().event() == BULLISH, "missing next eligible alert");
  }

  private static void correction() {
    var h = pending(false);
    h.close();
    h.last().high = 104.0f;
    h.close();
    check(h.sent.size() == 1 && h.markers().isEmpty(), "stale marker after correction");
    h.last().high = 104.4f;
    h.close();
    check(h.sent.size() == 1 && h.markers().size() == 1, "corrected data double sent");
  }
}
