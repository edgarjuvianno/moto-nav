package app.organicmaps.moto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MotoTripTrackTest
{
  private static final long START = 5_000_000L;

  @Test
  public void keepsOnlyFixesFarEnoughInTimeAndDistance()
  {
    MotoTripTrack.Recorder r = new MotoTripTrack.Recorder(START);
    r.onFix(START, -6.9, 107.6, 700f, 0);
    // Too soon, too close, and too soon even though far.
    r.onFix(START + 1_000, -6.9001, 107.6, 700f, 20);
    r.onFix(START + 3_000, -6.90001, 107.6, 700f, 1);
    r.onFix(START + 4_000, -6.9002, 107.6, Float.NaN, 22);
    assertEquals(2, r.size());
    MotoTripTrack t = r.track();
    assertEquals(0, t.sec[0]);
    assertEquals(4, t.sec[1]);
    assertTrue(Float.isNaN(t.altitude[1]));
  }

  @Test
  public void encodeDecodeRoundTrip() throws Exception
  {
    MotoTripTrack.Recorder r = new MotoTripTrack.Recorder(START);
    for (int i = 0; i < 500; i++)
      r.onFix(START + i * 3_000L, -6.9 + i * 0.0001, 107.6 - i * 0.00007, i % 40 == 0 ? Float.NaN : 700f + i * 0.1f, 20);
    MotoTripTrack t = MotoTripTrack.decode(MotoTripTrack.encode(r.track()));
    assertEquals(500, t.size());
    assertEquals(-6.9 + 499 * 0.0001, t.lat[499], 1e-6);
    assertEquals(107.6 - 499 * 0.00007, t.lon[499], 1e-6);
    assertEquals(1497, t.sec[499]);
    assertEquals(749.9f, t.altitude[499], 0.06f);
    assertTrue(Float.isNaN(t.altitude[40]));
  }

  @Test
  public void climbIgnoresSmallWiggles()
  {
    assertEquals(10f, MotoTripSamples.climb(new float[] {100, 101, 100, 102, 110}), 1e-4);
  }
}
