package app.organicmaps.moto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONObject;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.mockito.Mockito;

public class MotoMaintenanceLogTest
{
  private static final long TODAY = LocalDate.of(2026, 12, 21).toEpochDay();

  private static MotoMaintenanceLog.Entry oil(long daysAgo, long seq)
  {
    MotoMaintenanceLog.Entry e =
        new MotoMaintenanceLog.Entry("oil" + seq, MotoMaintenanceLog.Type.OIL, TODAY - daysAgo, seq);
    e.brand = "Motul 10W-40";
    e.volumeL = 1.2;
    return e;
  }

  private static MotoMaintenanceLog.Entry fuel(long daysAgo, long seq, double volumeL)
  {
    MotoMaintenanceLog.Entry e =
        new MotoMaintenanceLog.Entry("fuel" + seq, MotoMaintenanceLog.Type.FUEL, TODAY - daysAgo, seq);
    e.volumeL = volumeL;
    return e;
  }

  private static MotoTrips.Trip trip(long daysAgo, double km)
  {
    long startMs =
        LocalDate.ofEpochDay(TODAY - daysAgo).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    return new MotoTrips.Trip(startMs, startMs + 3_600_000L, km * 1000, 3_600_000L, 60f, new double[0], new int[0]);
  }

  private static long timeOnDay(long daysAgo, int hour, int minute)
  {
    return LocalDate.ofEpochDay(TODAY - daysAgo)
        .atTime(hour, minute)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli();
  }

  private static MotoTrips.Trip tripAt(long startMs, double km)
  {
    return new MotoTrips.Trip(startMs, startMs + 1_800_000L, km * 1000, 1_800_000L, 60f, new double[0], new int[0]);
  }

  @Test
  public void oilOkWhenFarFromBothTargets()
  {
    MotoMaintenanceLog.OilInfo info = MotoMaintenanceLog.oilInfo(
        java.util.List.of(oil(10, 1)), java.util.List.of(trip(5, 200)), TODAY, 2500, 3, 500, 30);
    assertEquals(MotoMaintenanceLog.OilKind.OK, info.kind);
    assertEquals(2300, info.remainingKm);
  }

  @Test
  public void oilDueSoonByDistance()
  {
    MotoMaintenanceLog.OilInfo info = MotoMaintenanceLog.oilInfo(
        java.util.List.of(oil(20, 1)), java.util.List.of(trip(10, 2200)), TODAY, 2500, 3, 500, 30);
    assertEquals(MotoMaintenanceLog.OilKind.DUE_SOON, info.kind);
    assertEquals(300, info.remainingKm);
  }

  @Test
  public void oilOverdueByTimeEvenWhenKmRemain()
  {
    // 4 months since the change but only 100 km ridden: time target fires first.
    MotoMaintenanceLog.OilInfo info = MotoMaintenanceLog.oilInfo(
        java.util.List.of(oil(130, 1)), java.util.List.of(trip(100, 100)), TODAY, 2500, 3, 500, 30);
    assertEquals(MotoMaintenanceLog.OilKind.OVERDUE, info.kind);
    assertTrue(info.remainingKm > 0);
    assertTrue(info.remainingDays <= 0);
  }

  @Test
  public void oilOverdueByDistance()
  {
    MotoMaintenanceLog.OilInfo info = MotoMaintenanceLog.oilInfo(
        java.util.List.of(oil(10, 1)), java.util.List.of(trip(2, 2600)), TODAY, 2500, 3, 500, 30);
    assertEquals(MotoMaintenanceLog.OilKind.OVERDUE, info.kind);
    assertEquals(-100, info.remainingKm);
  }

  @Test
  public void oilNoneWithoutEntries()
  {
    MotoMaintenanceLog.OilInfo info =
        MotoMaintenanceLog.oilInfo(java.util.List.of(), java.util.List.of(), TODAY, 2500, 3, 500, 30);
    assertEquals(MotoMaintenanceLog.OilKind.NONE, info.kind);
  }

  @Test
  public void oilUsesNewestEntryAsCycleStart()
  {
    MotoMaintenanceLog.OilInfo info =
        MotoMaintenanceLog.oilInfo(java.util.List.of(oil(90, 1), oil(5, 2)),
                                   java.util.List.of(trip(80, 2000), trip(2, 100)), TODAY, 2500, 3, 500, 30);
    assertEquals(MotoMaintenanceLog.OilKind.OK, info.kind);
    assertEquals(100.0, info.distKm, 0.001);
  }

  @Test
  public void fuelFirstEntryIsBaselineThenAverages()
  {
    MotoMaintenanceLog.Entry f1 = fuel(20, 1, 10.0);
    MotoMaintenanceLog.Entry f2 = fuel(10, 2, 10.0);
    MotoMaintenanceLog.Entry f3 = fuel(0, 3, 5.0);
    MotoMaintenanceLog.FuelInfo info =
        MotoMaintenanceLog.fuelInfo(java.util.List.of(f3, f1, f2), // intentionally unordered input
                                    java.util.List.of(trip(15, 400), trip(5, 200)));
    assertFalse(info.segmentKm.containsKey(f1.id));
    assertEquals(400.0, info.segmentKm.get(f2.id), 0.001);
    assertEquals(200.0, info.segmentKm.get(f3.id), 0.001);
    assertEquals(40.0, info.avgKmPerL, 0.001); // 600 km / (10 + 5) L after the baseline
    assertEquals(f3.id, info.lastFuel.id);
  }

  @Test
  public void fuelUnknownSegmentExcludedFromAverage()
  {
    MotoMaintenanceLog.Entry f1 = fuel(20, 1, 10.0);
    MotoMaintenanceLog.Entry f2 = fuel(10, 2, 10.0); // no trips in this window
    MotoMaintenanceLog.Entry f3 = fuel(0, 3, 10.0);
    MotoMaintenanceLog.FuelInfo info =
        MotoMaintenanceLog.fuelInfo(java.util.List.of(f1, f2, f3), java.util.List.of(trip(5, 300)));
    assertFalse(info.segmentKm.containsKey(f2.id));
    assertEquals(30.0, info.avgKmPerL, 0.001); // only f3 segment counts
  }

  @Test
  public void fuelManualDistanceOverridesTrips()
  {
    MotoMaintenanceLog.Entry f1 = fuel(20, 1, 10.0);
    MotoMaintenanceLog.Entry f2 = fuel(10, 2, 10.0);
    f2.manualKm = 350.0;
    MotoMaintenanceLog.FuelInfo info =
        MotoMaintenanceLog.fuelInfo(java.util.List.of(f1, f2), java.util.List.of(trip(15, 999)));
    assertEquals(350.0, info.segmentKm.get(f2.id), 0.001);
    assertEquals(35.0, info.avgKmPerL, 0.001);
  }

  @Test
  public void fuelBaselineOnlyHasNoAverage()
  {
    MotoMaintenanceLog.FuelInfo info =
        MotoMaintenanceLog.fuelInfo(java.util.List.of(fuel(3, 1, 8.0)), java.util.List.of(trip(1, 100)));
    assertEquals(-1.0, info.avgKmPerL, 0.001);
    assertTrue(info.segmentKm.isEmpty());
  }

  @Test
  public void odometerUnknownWithoutTrips()
  {
    assertEquals(-1.0, MotoMaintenanceLog.odometerKm(java.util.List.of(), TODAY), 0.001);
    assertEquals(-1.0, MotoMaintenanceLog.odometerKm(java.util.List.of(trip(5, 10)), TODAY - 10), 0.001);
    assertEquals(10.0, MotoMaintenanceLog.odometerKm(java.util.List.of(trip(5, 10)), TODAY), 0.001);
  }

  @Test
  public void brandsNewestFirstDistinct()
  {
    MotoMaintenanceLog.Entry a = oil(30, 1);
    MotoMaintenanceLog.Entry b = oil(20, 2);
    b.brand = "Shell 10W-40";
    MotoMaintenanceLog.Entry c = oil(10, 3);
    c.brand = "Shell 10W-40";
    java.util.List<String> brands = MotoMaintenanceLog.brands(java.util.List.of(a, b, c));
    assertEquals(java.util.List.of("Shell 10W-40", "Motul 10W-40"), brands);
  }

  @Test
  public void fuelSameDayMultipleRefuelsWithTimestamps()
  {
    // Morning baseline at 08:00, midday refuel at 12:30, evening refuel at 17:30.
    // Deliberately reverse seq on f2/f3 to simulate a head-unit reboot between fills.
    MotoMaintenanceLog.Entry f1 = fuel(0, 10, 5.0);
    f1.timeMs = timeOnDay(0, 8, 0);
    MotoMaintenanceLog.Entry f2 = fuel(0, 20, 3.0);
    f2.timeMs = timeOnDay(0, 12, 30);
    MotoMaintenanceLog.Entry f3 = fuel(0, 5, 3.0);
    f3.timeMs = timeOnDay(0, 17, 30);

    MotoTrips.Trip preBaseline = tripAt(timeOnDay(0, 6, 30), 50);
    MotoTrips.Trip leg1 = tripAt(timeOnDay(0, 9, 0), 120);
    MotoTrips.Trip leg2 = tripAt(timeOnDay(0, 14, 0), 90);
    MotoTrips.Trip afterLast = tripAt(timeOnDay(0, 19, 0), 40);

    MotoMaintenanceLog.FuelInfo info = MotoMaintenanceLog.fuelInfo(
        java.util.List.of(f3, f1, f2), java.util.List.of(preBaseline, leg1, leg2, afterLast));
    assertFalse(info.segmentKm.containsKey(f1.id));
    assertEquals(120.0, info.segmentKm.get(f2.id), 0.001);
    assertEquals(90.0, info.segmentKm.get(f3.id), 0.001);
    assertEquals(35.0, info.avgKmPerL, 0.001); // (120 + 90) km / (3 + 3) L
    assertEquals(f3.id, info.lastFuel.id);
  }

  @Test
  public void fuelSplitsRefuelDayTripsBeforeAndAfterRefuelTime()
  {
    MotoMaintenanceLog.Entry f1 = fuel(2, 1, 5.0);
    f1.timeMs = timeOnDay(2, 18, 0);
    MotoMaintenanceLog.Entry f2 = fuel(1, 2, 5.0);
    f2.timeMs = timeOnDay(1, 12, 0);
    MotoMaintenanceLog.Entry f3 = fuel(0, 3, 5.0);
    f3.timeMs = timeOnDay(0, 18, 0);

    MotoTrips.Trip morningBeforeF2 = tripAt(timeOnDay(1, 8, 30), 80);
    MotoTrips.Trip afternoonAfterF2 = tripAt(timeOnDay(1, 14, 30), 120);

    MotoMaintenanceLog.FuelInfo info = MotoMaintenanceLog.fuelInfo(
        java.util.List.of(f1, f2, f3), java.util.List.of(morningBeforeF2, afternoonAfterF2));
    assertEquals(80.0, info.segmentKm.get(f2.id), 0.001);
    assertEquals(120.0, info.segmentKm.get(f3.id), 0.001);
    assertEquals(20.0, info.avgKmPerL, 0.001);
  }

  @Test
  public void fuelBackdatedSameDayDoesNotDoubleCountWithoutManualKm()
  {
    MotoMaintenanceLog.Entry f1 = fuel(5, 1, 4.0); // timeMs == 0
    MotoMaintenanceLog.Entry f2 = fuel(5, 2, 4.0); // timeMs == 0, same day
    MotoMaintenanceLog.Entry f3 = fuel(0, 3, 5.0); // timeMs == 0

    MotoMaintenanceLog.FuelInfo info =
        MotoMaintenanceLog.fuelInfo(java.util.List.of(f1, f2, f3), java.util.List.of(trip(5, 150)));
    assertFalse(info.segmentKm.containsKey(f1.id));
    assertFalse(info.segmentKm.containsKey(f2.id));
    assertEquals(150.0, info.segmentKm.get(f3.id), 0.001);
    assertEquals(30.0, info.avgKmPerL, 0.001);

    // Manual distance override still works for a same-day backdated entry.
    f2.manualKm = 110.0;
    MotoMaintenanceLog.FuelInfo withManual =
        MotoMaintenanceLog.fuelInfo(java.util.List.of(f1, f2, f3), java.util.List.of(trip(5, 150)));
    assertEquals(110.0, withManual.segmentKm.get(f2.id), 0.001);
    assertEquals(150.0, withManual.segmentKm.get(f3.id), 0.001);
  }

  /// Backs android.jar's unmocked org.json.JSONObject with an in-memory map for JVM unit tests.
  private static MockedConstruction<JSONObject> mockJsonObjects()
  {
    return Mockito.mockConstruction(JSONObject.class, (mock, ctx) -> {
      Map<String, Object> map = new HashMap<>();
      when(mock.put(anyString(), any())).thenAnswer(inv -> {
        map.put(inv.getArgument(0), inv.getArgument(1));
        return mock;
      });
      when(mock.put(anyString(), anyLong())).thenAnswer(inv -> {
        map.put(inv.getArgument(0), inv.getArgument(1));
        return mock;
      });
      when(mock.put(anyString(), anyDouble())).thenAnswer(inv -> {
        map.put(inv.getArgument(0), inv.getArgument(1));
        return mock;
      });
      when(mock.has(anyString())).thenAnswer(inv -> map.containsKey(inv.<String>getArgument(0)));
      when(mock.isNull(anyString())).thenAnswer(inv -> map.get(inv.<String>getArgument(0)) == null);
      when(mock.getString(anyString())).thenAnswer(inv -> (String) map.get(inv.<String>getArgument(0)));
      when(mock.getLong(anyString())).thenAnswer(inv -> ((Number) map.get(inv.<String>getArgument(0))).longValue());
      when(mock.getDouble(anyString())).thenAnswer(inv -> ((Number) map.get(inv.<String>getArgument(0))).doubleValue());
      when(mock.optString(anyString(), anyString())).thenAnswer(inv -> {
        Object v = map.get(inv.<String>getArgument(0));
        return v instanceof String s ? s : inv.getArgument(1);
      });
      when(mock.optLong(anyString(), anyLong())).thenAnswer(inv -> {
        Object v = map.get(inv.<String>getArgument(0));
        return v instanceof Number n ? n.longValue() : inv.getArgument(1);
      });
      when(mock.optDouble(anyString(), anyDouble())).thenAnswer(inv -> {
        Object v = map.get(inv.<String>getArgument(0));
        return v instanceof Number n ? n.doubleValue() : inv.getArgument(1);
      });
    });
  }

  @Test
  public void entryJsonRoundTripWithAndWithoutTimestamp() throws Exception
  {
    try (MockedConstruction<JSONObject> ignored = mockJsonObjects())
    {
      MotoMaintenanceLog.Entry withTs = fuel(0, 42, 4.5);
      withTs.timeMs = 1_797_840_000_000L;
      withTs.manualKm = 125.5;
      JSONObject jsonWithTs = withTs.toJson();
      assertTrue(jsonWithTs.has("ts"));
      MotoMaintenanceLog.Entry parsedWithTs = MotoMaintenanceLog.Entry.fromJson(jsonWithTs);
      assertEquals(1_797_840_000_000L, parsedWithTs.timeMs);
      assertEquals(125.5, parsedWithTs.manualKm, 0.001);

      MotoMaintenanceLog.Entry backdated = fuel(3, 43, 4.0);
      JSONObject jsonWithoutTs = backdated.toJson();
      assertFalse(jsonWithoutTs.has("ts"));
      MotoMaintenanceLog.Entry parsedWithoutTs = MotoMaintenanceLog.Entry.fromJson(jsonWithoutTs);
      assertEquals(0L, parsedWithoutTs.timeMs);
    }
  }
}
