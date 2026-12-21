# Brown Composite Index for MotiveWave

A standalone study for private testing. It plots Constance Brown's Composite Index (CI) and two simple averages in their own panel. **Both research directions start off.** The study has no trading or order functions.

## Try the oscillator

1. In MotiveWave, choose **Study → All Studies → Import** and select `BrownCompositeIndex.jar`. The source ZIP is for reading and rebuilding. [MotiveWave import instructions](https://docs.motivewave.com/knowledge-base/study/add-a-custom-study)
2. Add **Private Studies → Brown Composite Index** to a test chart. Load at least 56 consecutive closes for all three plots. A longer history makes comparisons between RSI calculations more useful.
3. Leave both switches off in **Research v1**. In **Display**, adjust line colors, widths, dashes, visibility and the individual latest-value indicators. The three lines share an automatically scaled axis.
4. Open **Cursor Data** and move between past turning bars. Compare the CI at each turn, even if the turns are far apart in time. Write down any level you want to revisit. The moving averages describe the same CI at different speeds.
5. Check the latest value again after the bar closes. With bar updates enabled, the last point is provisional. With bar updates disabled, the current point stays blank until completion.

The build and tests never import the JAR, start MotiveWave or edit charts, preferences or extension folders.

## Reading the panel

Plain RSI describes the balance of recent gains and losses on a 0–100 scale. CI adds the **change in the slower RSI** to a smoothed fast RSI. It can move below zero or above 100. A visible swing can recur near the middle of its range. There are no fixed 30/70 bands, automated levels or automatic divergence calls.

Brown's Figure 5.2 pairs a recurring oscillator turn with independently assessed price support. To explore that idea, identify the oscillator level from earlier turns and the price zone separately, before the next test. The study never infers such a level, reads a drawing or calculates a Fibonacci zone.

## Published calculation

For completed close `C[t]`, let `R(n,t)` be Wilder RSI over `n` close-to-close changes. The periods are fixed.

```text
Change[t]  = R(14,t) − R(14,t−9)
Fast[t]    = (R(3,t−2) + R(3,t−1) + R(3,t)) / 3
CI[t]      = Change[t] + Fast[t]
CI SMA 13  = mean(CI[t−12] … CI[t])
CI SMA 33  = mean(CI[t−32] … CI[t])
```

The subtraction measures RSI points. Only the fast RSI receives the three-bar smoothing. Both trailing averages include the current raw CI. Internal calculations retain double precision after reading the SDK's float prices.

### Worked example

On synthetic bar 131, RSI(14) is 67.95217. It was 62.10430 nine bars earlier. The latest three RSI(3) values are 41.84936, 78.24051 and 89.61698.

```text
Change = 67.95217 − 62.10430                 ≈  5.84787
Fast   = (41.84936 + 78.24051 + 89.61698)/3 ≈ 69.90228
CI     = 5.84787 + 69.90228                  ≈ 75.75015
```

The cursor reads **75.75**. The 13- and 33-bar averages are **90.94** and **47.88** on that bar. Intermediate values here are rounded for display.

### Seeding, warmup and gaps

For change `d`, gain is `max(d,0)` and loss is `max(−d,0)`. The first close establishes a starting price. Seed average gain and loss separately with the arithmetic means of the first `n` changes. Thereafter each mean advances as `((n−1) × prior mean + current observation) / n`. RSI equals `100 × average gain / (average gain + average loss)`. With only gains RSI is 100 and with only losses it is 0. When both averages are zero the study uses 50, a neutral implementation choice. A single flat bar after movement still uses the smoothed history.

| First available result | Close number | Zero-based index |
| --- | ---: | ---: |
| RSI(3) | 4 | 3 |
| Three-bar mean of RSI(3) | 6 | 5 |
| RSI(14) | 15 | 14 |
| Raw CI | 24 | 23 |
| Earliest possible three-point turn | 26 | 25 |
| CI SMA 13 | 36 | 35 |
| CI SMA 33 | 56 | 55 |

An invalid close (NaN or infinity) clears all three values and restarts the count on the next finite close. A finite zero or negative price is valid. A time gap with no bar, including a weekend, adds no sample. The next finite price jump counts as a single change. An invalid high or low blocks the optional setup for that bar and leaves the close-based plots alone.

The same ordered closes yield the same results on reload. Ticks on a forming bar replace its preview. Earlier completed values stay unchanged when new bars arrive. Inserting earlier history changes the RSI seed, so a full recalculation can change values. Compare platforms using the same starting history, bar type, session and closes.

## Optional BUY and SELL marks

The marks appear on completed bars only. With the research directions off, the panel shows the oscillator and its averages alone.

- **BUY** sits below the low of the confirmation bar and below the corresponding CI value.
- **SELL** sits above the high of the confirmation bar and above the corresponding CI value.
- **Display → BUY / SELL marks** lets you show either location or both. Both locations are selected initially. Visibility alone never arms a setup. You can review historical marks with platform notifications off.

### Configure the levels

**Research v1** is an original test rule inspired by the context in Figure 5.2. Brown's published calculation ends with the three plots. The thresholds, timing, validation and conditions below are implementation choices. A marker records a match for review. It carries no investment recommendation.

1. In **Research v1**, explicitly enable **BUY · Bullish support**, **SELL · Bearish resistance** or both. Each enabled side needs a recurring CI level, price-zone low and price-zone high. Enter plain signed decimals with a point, such as `102.70`. A blank is missing. An explicit zero is allowed.
2. Set the shared **CI tolerance** in oscillator points. The initial value is ±1.0. Zero requires equality at full precision. Use a tolerance suited to the precision of the values you recorded.
3. Check the panel title after applying. It names the active directions. **Research off** plus a reason means both sides are disabled until the enabled entries are valid. Low must be strictly below high at the SDK's float precision. CI levels can range from −100 to 200, the algebraic limits of the formula. Tolerance can range from 0 to 300. These are input checks only. The plots have no clamp.
4. To receive a platform notification, configure the corresponding research event under **Signals**. Each direction has a marker control for its shape, color, size and visibility. Both views share a single event. Hiding the marker leaves an enabled event available. Turn the direction off to stop matching.
5. Recheck saved levels after changing the instrument, session or bar size. They are absolute values in the current chart's units. Turn both switches off for the pure oscillator.

### Exact conditions at the close of bar t

Let `L`, `P` and `N` be the raw CI on bars `t−2`, `t−1` and `t`. All three must be finite and complete. The middle value `P` must be within the selected side's CI tolerance, inclusive.

| Condition | Bullish support | Bearish resistance |
| --- | --- | --- |
| Confirmed CI turn | `L > P` and `N > P` | `L < P` and `N < P` |
| Price on the same bar `t` | Low inside the zone, including either edge | High inside the zone, including either edge |
| Close of `t` | Strictly above zone high | Strictly below zone low |
| Marker on `t` | Green **BUY** under the bar and CI | Red **SELL** over the bar and CI |

A plateau, a touch on a different bar, an excursion through the far edge, or a close on the boundary fails. Nothing carries forward. Each new bar needs a fresh three-point turn and its own price test. The marker sits on the confirmation bar, one bar after the middle point. Both averages are informational and need not be available yet.

Historical loads and replay can show markers under the current settings. They never send notifications. A live event requires the study to observe the unfinished latest bar under the same configuration, then receive a completed `onBarClose` callback outside loading and replay, with the platform signal enabled. No prior observation of the open bar or an incomplete final callback can therefore leave a marker without a notification. Repeated callbacks are suppressed by the SDK trigger flag and the last sent start time in this study instance. Bars sharing a start time can produce at most one notification. There is no persistent alert log. Corrections can change historical markers. They cannot retract an already delivered event.

### Annotated synthetic example

![Synthetic price and CI panels showing SELL on bar 103 and BUY on bar 131](docs/preview.png)

The headless example uses 157 generated closes, each with a low one unit below and a high one unit above. The image starts on bar 56. Both directions are explicitly enabled with **±3 CI points** for this illustration. The highlighted columns and captions belong to the illustration. The chart above the oscillator uses high-low bars with right-facing close ticks. The native study adds its marks to the existing price bars and the CI panel.

| Confirmation | Selected CI level | CI on the three bars | Independent price zone | Price reaction |
| --- | ---: | --- | --- | --- |
| Bar 103, bearish | 76 | 55.47 → 76.26 → 62.92 | 104.20–104.60 | High 104.41, close 103.41 |
| Bar 131, bullish | 60 | 58.21 → 57.87 → 75.75 | 102.70–103.10 | Low 102.91, close 103.91 |

These numbers were chosen to exercise both branches on artificial data. The preview uses the real SDK marker layout and draw methods with a test renderer for paths, axes and text.

## Rebuild and verify

Run from the extracted source folder on macOS with JDK 25 or newer and the MotiveWave 7.1 SDK.

```sh
./build.sh
```

The default build compiles the study for Java 25, packages it, then runs the tests against that exact JAR. On success it copies the candidate to `dist/BrownCompositeIndex.jar` and prints the generated preview path. Use `./build.sh jar` for a compile-only build without tests. Neither command installs anything.

- The script uses `JAVA_HOME`, Homebrew OpenJDK on Apple silicon, or the JDK on `PATH`. The default `MW_HOME` is `/Applications/MotiveWave.app/Contents`. Set `MW_SDK` to override the path to `mwave_sdk.jar`. Full tests also use the local application support libraries under `Java` and `javafx`. Set `MW_RUNTIME` to override that classpath.
- The installed SDK lacks the nested-class metadata used by `javac` for nested enum names. The build detects this and adjusts those names in temporary source copies. The SDK and original files stay unchanged.
- The package contains only the study and its helper classes. No SDK, test classes, external services, broker connections or account inputs are required inside the study.
- This version was built with OpenJDK 26.0.2.1 using `--release 25` against the installed MotiveWave 7.1.7 SDK (class-file major 69). The installed app bundles a Java 27 runtime. The headless tests use OpenJDK and never launch that app. The verification run passed 41 checks, including label placement, visibility and duplicate suppression for both views.
- Tests cover a known RSI series, an independent weighted calculation, all warmup boundaries, signs, missing input, average windows, replay, bar replacements, historical corrections, signal gating, pane descriptors and image rendering. The numerical checks use a tolerance of `2 × 10⁻¹⁰` points against matching input precision.
- Headless tests use the real SDK study, descriptor, settings-base and drawing classes. Synthetic data and context proxies replace the chart. A tiny test-only `Settings` wrapper avoids the running app's theme dependency. It is excluded from the JAR. Actual GUI import, chart rendering, comparison with a live native RSI, broker data and end-to-end notification delivery remain unverified.

## Sources

- Constance M. Brown, *The Thirty-Second Jewel*, chapter 5, printed pages 59–63, especially Figure 5.2. The implementation uses the mathematical description. No book pages or example program are included.
- J. Welles Wilder Jr., *New Concepts in Technical Trading Systems* (1978). See also the [Wilder calculation and seed at StockCharts](https://chartschool.stockcharts.com/table-of-contents/technical-indicators-and-overlays/technical-indicators/relative-strength-index-rsi) and MotiveWave's [Relative Strength Index](https://docs.motivewave.com/studies/q-r#relative-strength-index-rsi) and [Smoothed Moving Average](https://docs.motivewave.com/studies/s-t#smoothed-moving-average).
- MotiveWave [SDK guide](https://www.motivewave.com/sdk/MotiveWave_SDK_Programming_Guide.md), [SDK document directory](https://motivewave.com/llms.txt), [Study API](https://www.motivewave.com/sdk/api/study.md), [Common API](https://www.motivewave.com/sdk/api/common.md), [Descriptors](https://www.motivewave.com/sdk/api/common.desc.md) and [Drawing API](https://www.motivewave.com/sdk/api/draw.md).
