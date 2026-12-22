# Brown Composite Index for MotiveWave

This work was inspired by **Constance Brown** and her discussion of the Composite Index in *The Thirty-Second Jewel*, chapter 5. Her example in Figure 5.2 inspired the comparison of recurring oscillator turns with independent price support. The automatic level detection and BUY/SELL rules are original research features of this study.

This standalone study plots three lines in an automatically scaled oscillator panel. **Auto v1 shows historical BUY and SELL matches by default. Automatic notifications start off.** The study contains no order or position functions. The words BUY and SELL label research conditions for review. They carry no investment recommendation.

## Show the study on a chart

1. Select the chart and analysis you want. Press **⌘T** on Mac or choose **Study → All Studies**. Filter for **Brown Composite Index** and double-click the result. You can also choose **Study → qseworks → Brown Composite Index**. If it is missing, use **Import** in All Studies and select `BrownCompositeIndex.jar`. The ZIP contains source and tests. [MotiveWave import instructions](https://docs.motivewave.com/knowledge-base/study/add-a-custom-study)
2. Click **Add**. Installing the extension makes it available to the study list. Each chart needs its own instance. Look for **Brown Composite Index · Auto v1** below price. Allow 56 closes for all three plots and at least 225 for an automatic match.
3. In **Display**, check **Show on price chart** and **Show in Composite Index panel**. You can also change line colors, dashes, widths, visibility and axis indicators. In **Levels**, each direction has its own **Confirmation marker** style and visibility control. Scroll down to see SELL.
4. For automatic levels, leave **Detect recurring CI turns and price zones** on and both **Manual** boxes off. For only the three oscillator lines, uncheck detection and both manual boxes. If a manual box is selected, it takes priority over automatic detection for the entire study.
5. Use **Cursor Data** to compare values at earlier turns. The study exports the three plots and, on a match, its direction (+1 BUY, −1 SELL), CI reference and price-zone edges. Hovering a marker gives the turn, zone, close and, for Auto, historical pivot ages and retracement ratios. Times and bar sizes follow the chart.

If the panel is present but no match is visible, check the mode in its title, history length, display and direction checkboxes and whether the bar has closed. Some periods have no qualifying bars. On a crowded chart, zoom in horizontally to separate repeated markers. The build scripts do not install the JAR or edit a chart.

## What comes from Brown

Plain RSI measures the balance of recent gains and losses on a 0–100 scale. CI adds the **change in the slower RSI** to a smoothed fast RSI. It can move below zero or above 100. There are no forced axis limits, universal 30/70 bands, automatic divergence calls or horizontal levels.

- In *The Thirty-Second Jewel*, chapter 5, printed pp. 59–60 (PDF pp. 91–92), Brown describes the Composite Index and its two simple averages. The study uses the formula below.
- Figure 5.1 on p. 61 (PDF p. 93) addresses divergence separately. On p. 62 (PDF p. 94) Brown discusses recurring turns within the oscillator range and corroboration on the price chart. Figure 5.2 on p. 63 (PDF p. 95) illustrates Fibonacci support on the monthly India BSE 30 chart.
- The two research modes below translate that context into explicit, testable conditions. **The thresholds, price swing algorithm, resistance mirror, close timing, labels and alert rules are implementation choices.** The book gives no mechanical detection specification for these marks. Neither mode reads chart drawings, chooses a trading position or changes the three lines.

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
| Earliest possible Auto v1 match | 225 | 224 |

An invalid close (NaN or infinity) clears all three values and restarts the count on the next finite close. A finite zero or negative price is valid. A time gap with no bar, including a weekend, adds no sample. The next finite price jump counts as a single change. An invalid high or low blocks that bar’s reaction and leaves the close-based plots alone. Auto requires 202 consecutive completed, finite CI samples with finite high, low and close satisfying low ≤ close ≤ high. A bad range or incomplete bar breaks this history. An invalid close also restarts Wilder seeding. The study requests 225 history bars from MotiveWave. Raw CI and both averages still start at the earlier boundaries above.

The same ordered closes yield the same results on reload. Ticks on a forming bar replace its preview. Earlier completed values stay unchanged when new bars arrive. Inserting earlier history changes the RSI seed, so a full recalculation can change values. Compare platforms using the same starting history, bar type, session and closes.

## Automatic levels and BUY / SELL marks

### Auto v1 reference construction

Let `t` be the completed confirmation bar. The possible CI pivot is `t−1`. Construct all historical references solely from the **200 completed bars t−201 through t−2**, inclusive. A new reference window is evaluated for each bar. The pivot and confirmation bar cannot create or change their own reference set.

1. **Recurring CI level.** Look for two prior troughs for BUY, or two prior peaks for SELL. A trough must be strictly lower than both immediate neighbors, a peak strictly higher. Both neighbors must be inside the reference window. Separate the two pivots by at least five bars, and the newer pivot from `t−1` by at least five. The two values must differ by at most six CI points. Their midpoint must lie within the central 60% of the window's CI range, from `min + 0.2 × (max − min)` through `max − 0.2 × (max − min)`. The CI at `t−1` must be within **±3 points** of that midpoint. Prefer the most recent qualifying pair, comparing the newer date first and then the older date.
2. **Independent price swings.** A swing high must exceed the highs on each of the two bars on either side, and a swing low must undercut all four lows. This takes two completed right-hand bars inside the window. Ignore ties for that extremum and skip a bar that qualifies as both. For support, pair the latest swing low with the next swing high and require a positive rise. For resistance, pair the latest swing high with the next swing low and require a decline. A new same-side start replaces an unpaired start. Consume the start on the next opposite pivot. Keep the last 12 completed legs in the relevant direction.
3. **Price zone.** For each leg calculate `end − ratio × (end − start)` at 38.2%, 50%, 61.8% and 78.6%. The 50% level is a conventional midpoint. Let `V` be the simple mean of the last 14 true ranges ending at `t−2`, using `max(high, prior close) − min(low, prior close)`. Require positive V. Take two distinct legs at **different ratios** whose prices differ by at most `0.30 × V`. Subtract `0.10 × V` from the lower value and add it to the upper one. Use the SDK's float precision for both edges and reject a collapsed or nonfinite zone.
4. **Validity and selection.** For support, `t−2` must close above the zone, with no close below its bottom from the newer swing end's confirmation (end + 2) through `t−2`. For resistance, reverse those conditions. Examine leg pairs newest first, then the ratios in the order listed, newer leg first. Use the first qualifying zone that also passes the reaction on `t`. All candidates use price only. The bar at `t−1` is reserved for the CI pivot. No price reaction on it substitutes for the one required on `t`.
5. **Final check.** Apply the common confirmation table below. Each reference expires as it leaves the rolling window. There is no unconfirmed setup carried into the next bar. A historical match does not move as the window advances.

**Synthetic example.** Suppose two prior troughs at 39 and 41 meet the spacing rule and the CI range is −20 to 120. The reference is 40. A rise from 90 to 110 retraces halfway to 100. Another from 93.82 to 110 retraces 61.8% to about 100. With V about 2.07 the zone is approximately 99.79–100.21. Given an intact zone and an earlier close above it, CI 50 → 40 → 45 plus a final low of 100 and close of 101 gives BUY on the last bar. A low of 99 passes through the far edge and fails. Reflecting prices around 100 and CI around 50 gives CI 50 → 60 → 55, a high of 100 and a close of 99, a SELL on the last bar with a mirrored resistance history.

### Manual v1

1. In **Levels**, select **Manual · Support reclaim**, **Manual · Resistance rejection**, or both. **Either side overrides Auto completely.** For each enabled side enter a recurring CI level selected from prior turns, price zone low and price zone high assessed independently. Enter signed decimals with a point, such as `102.70`. Zero is allowed. Manual levels can come from your own prior analysis and are applied to all loaded bars.
2. Set **CI tolerance** in oscillator points. The manual default is ±1.0. Zero requires equality at full precision. It does not change the automatic ±3 rule.
3. The panel says **Research v1** with its active directions, or **Research off** plus a reason. Invalid or blank enabled inputs disable both sides, including automatic fallback. Low must be strictly below high at float precision. Allowed CI level inputs range from −100 to 200, tolerance from 0 to 300. These checks do not clamp the plots.
4. Recheck manual levels after changing symbol, session or interval. A level chosen after seeing later data introduces hindsight into a manual historical review. Turn both manual switches off to resume Auto when detection is checked.

### Confirmation in either mode at the close of bar t

Let `L`, `P` and `N` be the raw CI on bars `t−2`, `t−1` and `t`. All three must be finite and complete. The middle value `P` must be within the selected side's CI tolerance, inclusive.

| Condition | Bullish support | Bearish resistance |
| --- | --- | --- |
| Confirmed CI turn | `L > P` and `N > P` | `L < P` and `N < P` |
| Price on the same bar `t` | Low inside the zone, including either edge | High inside the zone, including either edge |
| Close of `t` | Strictly above zone high | Strictly below zone low |
| Marker on `t` | Green **BUY** under the bar and CI | Red **SELL** over the bar and CI |

A plateau, a touch on a different bar, an excursion through the far edge, or a close on the boundary fails. Nothing carries forward. Each new bar needs a fresh three-point turn and its own price test. The marker sits on the confirmation bar, one bar after the middle point. The averages are informational. A manual setup can qualify before either average is available.

### Display and notifications

**Display → BUY / SELL marks** controls visibility on the price chart and the CI panel independently. Each side's **Confirmation marker** controls shape, size, color and visibility on both. Each event retains its triangle by default. At dense zoom repeated same-direction text is hidden when horizontal separation from the prior same-side event is below the greater of 46 drawing units and the label width plus four. Zooming in restores text. Data, timing, popups and notifications are independent of text spacing.

For automatic notifications, check **Levels → Allow auto alerts configured in Signals** and configure the desired events under **Signals**. For manual notifications, enable valid manual directions and configure **Signals**. Hiding a marker alone leaves configured alerts available. For no matches or study notifications, turn off automatic detection and both manual directions.

Historical loads and replay can show markers under the current settings. They never send notifications. A live event requires observation of the unfinished latest bar under the same configuration, followed by a completed `onBarClose` callback outside loading and replay, with the platform signal enabled. A marker can appear without a notification if the open bar or close callback was missed. The SDK trigger flag and last sent start time suppress duplicates within this instance. Bars sharing a start time can produce at most one notification. There is no persistent alert log. Changes to input history and settings can revise earlier markers. An already delivered event cannot be retracted.

### Annotated manual example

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
- This version was built with OpenJDK 26.0.2.1 using `--release 25` against the installed MotiveWave 7.1.7 SDK (class-file major 69). The installed app bundles a Java 27 runtime. The headless tests use OpenJDK and never launch that app. The verification run passed 53 checks with 254,031 assertions, including the `qseworks` menu, both views, alert suppression, an exact first-eligible match at close 225 and 700 growing prefixes. Previously completed evidence was checked at every step and again after replacing future bars. These are correctness checks only.
- Tests cover a known RSI series, an independent weighted calculation, all warmup boundaries, signs, missing input, average windows, replay, bar replacements, historical corrections, signal gating, pane descriptors and image rendering. The numerical checks use a tolerance of `2 × 10⁻¹⁰` points against matching input precision.
- Headless tests use the real SDK study, descriptor, settings-base and drawing classes. Synthetic data and context proxies replace the chart. A tiny test-only `Settings` wrapper avoids the running app's theme dependency. It is excluded from the JAR. Before the menu change, the installed extension was separately tested on an actual daily ETH/USDT chart in MotiveWave 7.1.7. Automatic marks appeared in both views. The chart showed no marks with all detection off and displayed a warning for incomplete manual fields. Valid manual settings produced both directions. The extension reload used the SDK update mechanism. The import wizard, a live native-RSI comparison and external notification delivery were not tested.

## Sources

- Constance M. Brown, *The Thirty-Second Jewel*, chapter 5, printed pages 59–63, PDF pages 91–95, especially the discussion on p. 62 and Figure 5.2 on p. 63. The implementation uses the mathematical description. No book pages or example program are included.
- J. Welles Wilder Jr., *New Concepts in Technical Trading Systems* (1978). See also the [Wilder calculation and seed at StockCharts](https://chartschool.stockcharts.com/table-of-contents/technical-indicators-and-overlays/technical-indicators/relative-strength-index-rsi) and MotiveWave's [Relative Strength Index](https://docs.motivewave.com/studies/q-r#relative-strength-index-rsi) and [Smoothed Moving Average](https://docs.motivewave.com/studies/s-t#smoothed-moving-average).
- MotiveWave [SDK guide](https://www.motivewave.com/sdk/MotiveWave_SDK_Programming_Guide.md), [SDK document directory](https://motivewave.com/llms.txt), [Study API](https://www.motivewave.com/sdk/api/study.md), [Common API](https://www.motivewave.com/sdk/api/common.md), [Descriptors](https://www.motivewave.com/sdk/api/common.desc.md) and [Drawing API](https://www.motivewave.com/sdk/api/draw.md).
