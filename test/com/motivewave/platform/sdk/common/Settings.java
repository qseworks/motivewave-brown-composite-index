package com.motivewave.platform.sdk.common;

import com.motivewave.platform.sdk.common.desc.SettingsDescriptor;

/**
 * Test-only stand-in for the GUI-owned Settings constructor (requires an
 * initialized MotiveWave theme). Use the installed SDK's SettingsBase for
 * actual descriptor lookup, values, colors and marker styles.
 * Compiled into the test class path only, never the importable JAR.
 */
public final class Settings extends SettingsBase {
  private boolean barUpdates;

  public Settings(SettingsDescriptor descriptor) { super(descriptor); }
  public java.util.Set<String> getGuides() { return java.util.Set.of(); }
  public boolean isBarUpdates() { return barUpdates; }
  public void setBarUpdates(boolean enabled) { barUpdates = enabled; }
}
