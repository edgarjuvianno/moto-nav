package app.organicmaps.moto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MotoDetourTest
{
  private static final double LAT = -6.9;
  // Straight east-west route of ~2.2 km along LAT.
  private static final double[] LINE = {LAT, 107.58, LAT, 107.59, LAT, 107.60};
  private static final double DEG_LAT_M = 110_540;

  @Test
  public void placeOnTheRouteIsOnRoute()
  {
    MotoDetour d = MotoDetour.estimate(LINE, 0, LAT + 50 / DEG_LAT_M, 107.595, 10);
    assertTrue(d.onRoute());
    assertEquals("on route", d.offLabel());
    assertEquals(1, d.minutes);
    assertEquals(107.595, d.joinLon, 1e-6);
    assertEquals(LAT, d.joinLat, 1e-6);
  }

  @Test
  public void placeOffTheRouteCostsTheWayThereAndBack()
  {
    // 1.3 km off at 10 m/s: 2 * 1.3 * 1300 / 10 / 60 = 5.6 min, plus 1.
    MotoDetour d = MotoDetour.estimate(LINE, 0, LAT + 1300 / DEG_LAT_M, 107.585, 10);
    assertFalse(d.onRoute());
    assertEquals("1.3 km off", d.offLabel());
    assertEquals(7, d.minutes);
    assertEquals(1300, d.offM, 1);
  }

  @Test
  public void shortDistanceOffIsInMetres()
  {
    MotoDetour d = MotoDetour.estimate(LINE, 0, LAT + 433 / DEG_LAT_M, 107.585, 10);
    assertEquals("430 m off", d.offLabel());
  }

  @Test
  public void placeBehindIsMeasuredFromWhereTheRiderIs()
  {
    // Halfway done: the rider is at 107.59. A place by the route start is behind and counts from there.
    MotoDetour d = MotoDetour.estimate(LINE, 0.5, LAT, 107.58, 10);
    assertEquals(107.59, d.joinLon, 1e-6);
    assertEquals(1104, d.offM, 5);
  }

  @Test
  public void noRouteNoDetour()
  {
    assertNull(MotoDetour.estimate(new double[] {LAT, 107.58}, 0, LAT, 107.58, 10));
  }
}
