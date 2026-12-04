package app.organicmaps.moto;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MotoUpdaterTest
{
  @Test
  public void oldAndNewHeadUnitNamesMatchButNotLink()
  {
    assertTrue(MotoUpdater.Release.isHeadUnitApk("MotoNav-v1.12.0-arm64.apk"));
    assertTrue(MotoUpdater.Release.isHeadUnitApk("RYDNEX-v1.13.0-arm64.apk"));
    assertFalse(MotoUpdater.Release.isHeadUnitApk("RYDNEX-LINK-v1.3.0.apk"));
    assertFalse(MotoUpdater.Release.isHeadUnitApk("RYDNEX-v1.13.0-arm64.apk.sha256"));
    assertFalse(MotoUpdater.Release.isHeadUnitApk("SHA256SUMS"));
  }
}
