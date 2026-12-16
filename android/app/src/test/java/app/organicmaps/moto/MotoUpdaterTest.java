package app.organicmaps.moto;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import app.organicmaps.BuildConfig;
import org.junit.Test;

public class MotoUpdaterTest
{
  @Test
  public void ownFlavorAssetMatchesButNotTheOtherOrLink()
  {
    assertFalse(MotoUpdater.Release.isHeadUnitApk("RYDNEX-LINK-v1.10.1.apk"));
    assertFalse(MotoUpdater.Release.isHeadUnitApk("RYDNEX-v2.7.1.apk.sha256"));
    assertFalse(MotoUpdater.Release.isHeadUnitApk("SHA256SUMS"));
    assertFalse(MotoUpdater.Release.isHeadUnitApk("MotoNav-v1.12.0-arm64.apk"));
    if (BuildConfig.MOTO_ROOTED)
    {
      assertTrue(MotoUpdater.Release.isHeadUnitApk("rooted-RYDNEX-v2.7.1.apk"));
      assertFalse(MotoUpdater.Release.isHeadUnitApk("RYDNEX-v2.7.1.apk"));
      assertFalse(MotoUpdater.Release.isHeadUnitApk("RYDNEX-v2.7.1-arm64.apk"));
    }
    else
    {
      assertTrue(MotoUpdater.Release.isHeadUnitApk("RYDNEX-v2.7.1.apk"));
      assertFalse(MotoUpdater.Release.isHeadUnitApk("rooted-RYDNEX-v2.7.1.apk"));
      assertFalse(MotoUpdater.Release.isHeadUnitApk("RYDNEX-v2.7.1-arm64.apk"));
    }
  }
}
