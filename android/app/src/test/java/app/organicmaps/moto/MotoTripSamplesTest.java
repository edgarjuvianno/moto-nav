package app.organicmaps.moto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MotoTripSamplesTest
{
  private static final long START = 1_000_000L;

  @Test
  public void recorderKeepsOneSamplePerSecondAndAveragesYawRate()
  {
    MotoTripSamples.Recorder recorder = new MotoTripSamples.Recorder(START);
    recorder.onFix(START + 100, 10f, 700f);
    recorder.onYawRate(START + 200, 0.1f);
    recorder.onYawRate(START + 600, 0.2f);
    // Nothing in second 1, then a fix in second 2.
    recorder.onFix(START + 2_500, 12f, 702f);

    MotoTripSamples.Raw raw = recorder.raw();

    assertEquals(3, raw.size());
    assertEquals(36f, raw.speedKmh[0], 1e-4);
    assertEquals(0.15f, raw.yawRate[0], 1e-5);
    assertTrue(Float.isNaN(raw.speedKmh[1]));
    assertTrue(Float.isNaN(raw.yawRate[1]));
    assertEquals(702f, raw.altitudeM[2], 1e-4);
  }

  @Test
  public void leanComesFromSpeedAndYawRate()
  {
    // 36 km/h = 10 m/s; a left turn at 0.981 rad/s balances at 45 degrees, a right one at 0.5 rad/s at -27 degrees.
    float[] speed = {36, 36, 36};
    float[] yaw = {0, 0.981f, -0.5f};
    MotoTripSamples.Raw raw = new MotoTripSamples.Raw(speed, new float[3], yaw);

    MotoTripSamples.Series series = MotoTripSamples.analyze(raw);

    assertEquals(0, series.leanDeg[0], 1e-3);
    assertEquals(45, series.leanDeg[1], 0.05);
    assertEquals(-27.0, series.leanDeg[2], 0.05);
  }

  @Test
  public void accelerationComesFromSpeedChange()
  {
    // 36 -> 43.2 -> 50.4 -> 57.6 -> 64.8 km/h: +2 m/s each second.
    float[] speed = {36f, 43.2f, 50.4f, 57.6f, 64.8f};
    MotoTripSamples.Raw raw = new MotoTripSamples.Raw(speed, new float[5], new float[5]);

    MotoTripSamples.Series series = MotoTripSamples.analyze(raw);

    assertTrue(Float.isNaN(series.accel[0]));
    assertEquals(2f, series.accel[1], 1e-3);
    assertEquals(2f, series.accel[2], 1e-3);
    assertEquals(2f, series.accel[3], 1e-3);
    assertTrue(Float.isNaN(series.accel[4]));
  }

  @Test
  public void aOneSecondSpeedSpikeAveragesOut()
  {
    float[] speed = {36f, 36f, 50.4f, 36f, 36f, 36f};
    MotoTripSamples.Raw raw = new MotoTripSamples.Raw(speed, new float[6], new float[6]);

    MotoTripSamples.Series series = MotoTripSamples.analyze(raw);

    assertEquals(0f, series.accel[2], 1e-3);
  }

  @Test
  public void leanIsDroppedWhenSlowOrImpossible()
  {
    // Turning in place (a U-turn at walking pace), then a spin no bike could ride (the phone handled).
    float[] speed = {30, 30, 30, 5, 30};
    float[] yaw = {0, 0, 0, 1f, 5f};
    MotoTripSamples.Raw raw = new MotoTripSamples.Raw(speed, new float[5], yaw);

    MotoTripSamples.Series series = MotoTripSamples.analyze(raw);

    assertEquals(0, series.leanDeg[0], 1e-4);
    assertTrue(Float.isNaN(series.leanDeg[3]));
    assertTrue(Float.isNaN(series.leanDeg[4]));
  }

  @Test
  public void encodingRoundTripsWithinItsResolution() throws Exception
  {
    float[] speed = {0f, 12.34f, Float.NaN, 131.06f};
    float[] altitude = {720.4f, Float.NaN, 1730f, -3f};
    float[] yaw = {-0.4127f, 0f, 1.25f, Float.NaN};

    MotoTripSamples.Raw back =
        MotoTripSamples.decode(MotoTripSamples.encode(new MotoTripSamples.Raw(speed, altitude, yaw)));

    assertEquals(4, back.size());
    assertEquals(12.3f, back.speedKmh[1], 1e-4);
    assertTrue(Float.isNaN(back.speedKmh[2]));
    assertEquals(131.1f, back.speedKmh[3], 1e-4);
    assertEquals(720f, back.altitudeM[0], 1e-4);
    assertTrue(Float.isNaN(back.altitudeM[1]));
    assertEquals(-0.413f, back.yawRate[0], 1e-4);
    assertTrue(Float.isNaN(back.yawRate[3]));
  }

  @Test
  public void halfHourRideStaysSmall() throws Exception
  {
    int n = 1800;
    float[] speed = new float[n];
    float[] altitude = new float[n];
    float[] yaw = new float[n];
    java.util.Random random = new java.util.Random(7);
    for (int i = 0; i < n; i++)
    {
      speed[i] = 40 + 20 * (float) Math.sin(i / 60.0) + random.nextFloat();
      altitude[i] = 700 + 50 * (float) Math.sin(i / 300.0);
      yaw[i] = 0.3f * (float) Math.sin(i / 15.0) + random.nextFloat() * 0.01f;
    }

    byte[] data = MotoTripSamples.encode(new MotoTripSamples.Raw(speed, altitude, yaw));

    assertTrue("got " + data.length + " bytes", data.length < 12_000);
  }
}
