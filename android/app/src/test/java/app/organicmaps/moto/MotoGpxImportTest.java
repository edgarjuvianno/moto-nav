package app.organicmaps.moto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import id.moto.link.protocol.Gpx;
import id.moto.link.protocol.StopType;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

public class MotoGpxImportTest
{
  private static final MotoGpxImport.Namer NO_NAMES = (lat, lon) -> "";

  // A straight track north along lon 107.6 from -6.9, one point every ~111 m.
  private static Gpx.Trip track(double km, String wpts) throws Exception
  {
    StringBuilder sb = new StringBuilder("<gpx>").append(wpts).append("<trk><trkseg>");
    int n = (int) Math.round(km * 1000 / 111.2) + 1;
    for (int i = 0; i < n; i++)
      sb.append("<trkpt lat=\"").append(-6.9 + i * 0.001).append("\" lon=\"107.6\"/>");
    sb.append("</trkseg></trk></gpx>");
    return Gpx.parse(new ByteArrayInputStream(sb.toString().getBytes(StandardCharsets.UTF_8)), "ride.gpx");
  }

  @Test
  public void trackBecomesFreshPlanWithSilentVias() throws Exception
  {
    MotoTripPlans.Plan plan = MotoGpxImport.toPlan(track(100, ""), "Ride", (lat, lon) -> lat < -6.8 ? "Cimahi" : "");

    assertTrue(plan.fresh);
    assertEquals("Cimahi", plan.start.title);
    assertEquals("Destination", plan.destination().title);
    assertEquals(6, plan.viaCount());
    assertEquals(0, plan.stopCount());
    assertEquals(MotoGpxImport.VIA_TITLE, plan.waypoints.get(0).title);
    // ~100 km at 40 km/h.
    assertEquals(9_000, plan.route.seconds, 60);
  }

  @Test
  public void unnamedStopsAreNumberedSkippingVias() throws Exception
  {
    String xml = "<gpx><rte><rtept lat=\"1\" lon=\"1\"/><rtept lat=\"1.1\" lon=\"1\"/>"
               + "<rtept lat=\"1.2\" lon=\"1\"><name>Kopi</name></rtept><rtept lat=\"1.3\" lon=\"1\"/></rte></gpx>";
    Gpx.Trip trip = Gpx.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "r.gpx");

    MotoTripPlans.Plan plan = MotoGpxImport.toPlan(trip, "r", NO_NAMES);

    assertEquals("Start", plan.start.title);
    assertEquals("Stop 1", plan.waypoints.get(0).title);
    assertEquals("Kopi", plan.waypoints.get(1).title);
    assertEquals("Destination", plan.waypoints.get(2).title);
    assertEquals(2, plan.stopCount());
  }

  @Test
  public void nearStartNeedsNoJoin() throws Exception
  {
    MotoTripPlans.Plan plan = MotoGpxImport.toPlan(track(50, ""), "Ride", NO_NAMES);

    assertNull(MotoGpxImport.join(plan, -6.905, 107.6));
  }

  @Test
  public void stopTypesReachThePlanAndItsMapSymbols() throws Exception
  {
    String wpts = "<wpt lat=\"-6.8\" lon=\"107.6\"><name>SPBU</name><sym>Gas Station</sym></wpt>"
                + "<wpt lat=\"-6.7\" lon=\"107.6\"><name>Warung</name></wpt>";
    MotoTripPlans.Plan plan = MotoGpxImport.toPlan(track(50, wpts), "Ride", NO_NAMES);

    MotoTripPlans.Waypoint fuel = plan.waypoints.stream().filter(w -> "SPBU".equals(w.title)).findFirst().get();
    MotoTripPlans.Waypoint plain = plan.waypoints.stream().filter(w -> "Warung".equals(w.title)).findFirst().get();
    MotoTripPlans.Waypoint via = plan.waypoints.stream().filter(w -> w.via).findFirst().get();
    assertEquals(StopType.FUEL, fuel.type);
    assertEquals(StopType.STOP, plain.type);
    assertEquals("search-result-fuel", MotoStopTypes.symbol(fuel.type, fuel.via));
    assertEquals("", MotoStopTypes.symbol(plain.type, plain.via));
    assertEquals("via-dot", MotoStopTypes.symbol(via.type, via.via));
    for (StopType t : StopType.values())
      assertEquals(t, MotoStopTypes.fromSymbol(MotoStopTypes.symbol(t, false)));
    assertEquals(StopType.STOP, MotoStopTypes.fromSymbol("via-dot"));
  }

  @Test
  public void farRiderJoinsAtNearestPointAndSkipsEarlierStops() throws Exception
  {
    String wpts = "<wpt lat=\"-6.8\" lon=\"107.6\"><name>Early</name></wpt>"
                + "<wpt lat=\"-6.6\" lon=\"107.6\"><name>Late</name></wpt>";
    MotoTripPlans.Plan plan = MotoGpxImport.toPlan(track(50, wpts), "Ride", NO_NAMES);

    // 10 km east of the track at -6.7.
    MotoGpxImport.Join join = MotoGpxImport.join(plan, -6.7, 107.69);

    assertEquals(-6.7, join.lat, 1e-6);
    assertEquals(107.6, join.lon, 1e-6);
    assertEquals(9_930, join.meters, 100);
    List<MotoTripPlans.Waypoint> w = join.waypoints;
    assertTrue(w.get(0).via);
    assertEquals(-6.7, w.get(0).lat, 1e-6);
    for (MotoTripPlans.Waypoint p : w)
      assertFalse("Early".equals(p.title));
    assertTrue(w.stream().anyMatch(p -> "Late".equals(p.title)));
    assertEquals(plan.destination().lat, w.get(w.size() - 1).lat, 1e-9);
  }

  @Test
  public void joinRightAtAStopGoesStraightToIt() throws Exception
  {
    String wpts = "<wpt lat=\"-6.7\" lon=\"107.6\"><name>Here</name></wpt>";
    MotoTripPlans.Plan plan = MotoGpxImport.toPlan(track(50, wpts), "Ride", NO_NAMES);

    MotoGpxImport.Join join = MotoGpxImport.join(plan, -6.7001, 107.6001);

    assertEquals("Here", join.waypoints.get(0).title);
  }

  @Test
  public void duplicateNamesGetANumber()
  {
    MotoTripPlans.Waypoint end = new MotoTripPlans.Waypoint("End", 1, 1);
    List<MotoTripPlans.Plan> plans = List.of(new MotoTripPlans.Plan("Lembang loop", null, List.of(end), null),
                                             new MotoTripPlans.Plan("lembang loop (2)", null, List.of(end), null));

    assertEquals("Lembang loop (3)", MotoTripPlans.uniqueName(plans, "Lembang loop"));
    assertEquals("Garut", MotoTripPlans.uniqueName(plans, "Garut"));
  }
}
