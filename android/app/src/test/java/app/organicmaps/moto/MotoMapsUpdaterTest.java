package app.organicmaps.moto;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MotoMapsUpdaterTest
{
  @Test
  public void usableOnlyWhenNewerAndAppNewEnough()
  {
    assertTrue(MotoMapsUpdater.isUsable(261207, "2.3.0", 0, "2.3.0"));
    assertTrue(MotoMapsUpdater.isUsable(261207, "", 261205, "2.3.0"));
    assertTrue(MotoMapsUpdater.isUsable(261207, "2.3.0", 261205, "2.10.0"));
    assertFalse(MotoMapsUpdater.isUsable(261207, "2.3.0", 261207, "2.3.0"));
    assertFalse(MotoMapsUpdater.isUsable(261205, "2.3.0", 261207, "2.3.0"));
    assertFalse(MotoMapsUpdater.isUsable(261207, "2.4.0", 0, "2.3.0"));
  }
}
