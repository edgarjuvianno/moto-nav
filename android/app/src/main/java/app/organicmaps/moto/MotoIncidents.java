package app.organicmaps.moto;

import android.content.Context;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import app.organicmaps.sdk.Framework;
import app.organicmaps.sdk.routing.RoutingController;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/// Traffic incidents (accidents, closures, jams, roadworks) from TomTom over the BLE
/// relay, shown only while navigating. Incidents change far slower than flow speeds, so
/// they are polled on their own slow tick (2 min, or sooner after moving ~2 km) with a
/// bounding box around the road ahead — never on every location change. Incidents whose
/// geometry does not touch the active route corridor are dropped, so nearby side-road
/// alerts do not spam the rider. Matching incidents recolour their stretch of the route
/// via the same native traffic path as flow segments, and each new accident/closure
/// warns once per ride through {@link IncidentListener}.
public final class MotoIncidents
{
  private static final String TAG = "MotoIncidents";

  // TomTom iconCategory values (see incidentDetails docs).
  private static final int CAT_ACCIDENT = 1;
  private static final int CAT_JAM = 6;
  private static final int CAT_LANE_CLOSED = 7;
  private static final int CAT_ROAD_CLOSED = 8;
  private static final int CAT_ROAD_WORKS = 9;

  private static final long POLL_INTERVAL_MS = 120_000L;
  // Shorter than the poll interval: the tick is a cheap local check, and the
  // phone-side relay already rate-limits incident fetches to 30 s.
  private static final long BACKOFF_INTERVAL_MS = 30_000L;
  // Local re-evaluation delay when a valid incident could not be shown because
  // another banner occupied MotoBar; avoids burning TomTom quota to retry.
  private static final long SUPPRESSED_RETRY_MS = 10_000L;
  private static final double BBOX_HALF_DEG = 0.045; // ~5 km at the equator
  private static final double CORRIDOR_TOLERANCE_M = 150.0;
  private static final double MOVE_REPOLL_M = 2_000.0;
  // Warn only once the incident is this close ahead along the route; farther
  // ones stay pending (unseen) and fire on a later poll as the rider nears.
  private static final double WARN_AHEAD_MAX_M = 5_000.0;

  public interface IncidentListener
  {
    /// @return true when the warning was shown (or already shown this ride);
    /// false when suppressed (e.g. a call banner is up), in which case the
    /// incident stays unseen here and is retried on the next poll.
    boolean onIncident(@NonNull String id, int category, @NonNull String description, double lat, double lon,
                       double aheadMeters, int delaySec);
  }

  private final Context mContext;
  private final Handler mMainHandler = new Handler(Looper.getMainLooper());
  private final RoutingController.NavigationStateListener mNavListener =
      active -> setSampling(active && RoutingController.get().isVehicleRouterType());

  private final Runnable mTick = new Runnable() {
    @Override
    public void run()
    {
      if (!mSampling)
        return;
      fetchAhead();
      mMainHandler.postDelayed(this, mNextIntervalMs);
    }
  };

  @Nullable
  private IncidentListener mListener;
  private boolean mSampling;
  private boolean mFetchInFlight;
  // False while the map activity is stopped (screen off / home): polling may
  // continue during background navigation, but warnings are held — not fired
  // and not marked seen — until the rider can actually see the banner.
  private boolean mVisible = true;
  private long mNextIntervalMs = POLL_INTERVAL_MS;
  private double mLastPollLat = Double.NaN;
  private double mLastPollLon = Double.NaN;
  /// Incident ids already coloured/warned this ride; cleared when navigation starts.
  private final Set<String> mSeen = new HashSet<>();
  @Nullable
  private JSONObject mPendingData;
  @Nullable
  private double[] mPendingLine;
  private final Runnable mRetryPending = this::retryPendingIncidents;

  public MotoIncidents(@NonNull Context context)
  {
    mContext = context.getApplicationContext();
  }

  public void setListener(@Nullable IncidentListener listener)
  {
    mListener = listener;
  }

  public void setSampling(boolean sampling)
  {
    if (mSampling == sampling)
      return;
    mSampling = sampling;
    clearPending();
    if (mSampling)
    {
      mSeen.clear();
      mNextIntervalMs = POLL_INTERVAL_MS;
      mMainHandler.post(mTick);
    }
    else
    {
      mMainHandler.removeCallbacks(mTick);
    }
  }

  public boolean isSampling()
  {
    return mSampling;
  }

  public void setVisible(boolean visible)
  {
    mVisible = visible;
    if (!visible)
    {
      mMainHandler.removeCallbacks(mRetryPending);
      return;
    }
    if (mSampling)
    {
      if (mPendingData != null)
      {
        mMainHandler.removeCallbacks(mRetryPending);
        mMainHandler.post(mRetryPending);
      }
      else if (!mFetchInFlight)
      {
        // Deliver anything missed while hidden instead of waiting out the poll timer.
        mMainHandler.removeCallbacks(mTick);
        mMainHandler.post(mTick);
      }
    }
  }

  public void attach()
  {
    RoutingController.get().addNavigationStateListener(mNavListener);
    setSampling(RoutingController.get().isNavigating() && RoutingController.get().isVehicleRouterType());
  }

  public void detach()
  {
    RoutingController.get().removeNavigationStateListener(mNavListener);
    setSampling(false);
  }

  /// Called on every location fix so a long ride re-polls when it has genuinely moved,
  /// instead of only on the fixed timer. Cheap: no network unless the move threshold
  /// or the timer says so, and only while sampling (navigating).
  public void onLocation(@NonNull Location loc)
  {
    if (!mSampling || mFetchInFlight || Double.isNaN(mLastPollLat))
      return;
    double moved = distanceMeters(mLastPollLat, mLastPollLon, loc.getLatitude(), loc.getLongitude());
    if (moved >= MOVE_REPOLL_M)
    {
      mMainHandler.removeCallbacks(mTick);
      mMainHandler.post(mTick);
    }
  }

  private void fetchAhead()
  {
    if (!mSampling || mFetchInFlight)
      return;
    RoutingController routing = RoutingController.get();
    if (!routing.isNavigating() || !routing.isVehicleRouterType())
      return;

    Location loc = app.organicmaps.MwmApplication.from(mContext).getLocationHelper().getSavedLocation();
    if (loc == null)
      return;

    double[] line = routeLine();
    if (line == null || line.length < 4)
      return;

    double[] center = pointAheadOnRoute(line, loc, 3_000.0);
    if (center == null)
      center = new double[] {loc.getLatitude(), loc.getLongitude()};

    mFetchInFlight = true;
    final double[] bboxCenter = center;
    MotoOnlineRelay relay = MotoOnlineRelay.get(mContext);
    if (!relay.isIncidentsAvailable())
    {
      mFetchInFlight = false;
      mNextIntervalMs = BACKOFF_INTERVAL_MS;
      return;
    }
    double minLon = bboxCenter[1] - BBOX_HALF_DEG;
    double maxLon = bboxCenter[1] + BBOX_HALF_DEG;
    double minLat = bboxCenter[0] - BBOX_HALF_DEG;
    double maxLat = bboxCenter[0] + BBOX_HALF_DEG;
    // Incident descriptions follow the head unit's app language (MotoI18n: id/en).
    String language = MotoI18n.isIndonesian() ? "id-ID" : "en-US";
    relay.incidents(minLon, minLat, maxLon, maxLat, language, (status, data) -> {
      mFetchInFlight = false;
      mLastPollLat = bboxCenter[0];
      mLastPollLon = bboxCenter[1];
      if (!MotoOnlineRelay.STATUS_OK.equalsIgnoreCase(status) || data == null)
        mNextIntervalMs = BACKOFF_INTERVAL_MS;
      else
      {
        mNextIntervalMs = POLL_INTERVAL_MS;
        // Drop stale answers: navigation ended, or a new route replaced the
        // one this fetch was made against, while the request was in flight.
        double[] current = routeLine();
        if (mSampling && isSameRoute(current, line))
          handleIncidents(data, line, loc);
      }
      // The tick already scheduled its next run before this async answer
      // arrived; re-schedule so the interval above actually takes effect.
      mMainHandler.removeCallbacks(mTick);
      if (mSampling)
        mMainHandler.postDelayed(mTick, mNextIntervalMs);
    });
  }

  private void handleIncidents(@NonNull JSONObject root, @NonNull double[] line, @NonNull Location loc)
  {
    mMainHandler.removeCallbacks(mRetryPending);
    JSONArray arr = root.optJSONArray("incidents");
    if (arr == null)
    {
      clearPending();
      return;
    }

    // Cumulative distance along the route and where the rider currently is on
    // it, so each incident gets an along-route distance ahead of the rider.
    double[] cumulative = cumulativeMeters(line);
    int riderIdx = (int) nearestOnRoute(line, new double[] {loc.getLatitude(), loc.getLongitude()})[0];
    double riderAt = riderIdx >= 0 ? cumulative[riderIdx] : 0;

    List<ParsedIncident> fresh = new ArrayList<>();
    for (int i = 0; i < arr.length(); i++)
    {
      JSONObject item = arr.optJSONObject(i);
      if (item == null)
        continue;
      JSONObject props = item.optJSONObject("properties");
      JSONObject geom = item.optJSONObject("geometry");
      if (props == null || geom == null)
        continue;
      String id = props.optString("id", "");
      if (id.isEmpty())
        continue;
      int category = props.optInt("iconCategory", 0);
      if (!isAlertCategory(category))
        continue;
      double[] flat = parseGeometry(geom);
      if (flat == null || flat.length < 2)
        continue;
      double[] near = nearestOnRoute(line, flat);
      int incIdx = (int) near[0];
      if (incIdx < 0 || near[1] > CORRIDOR_TOLERANCE_M)
        continue; // Not on the rider's corridor.
      double ahead = cumulative[incIdx] - riderAt;
      if (ahead < -25.0)
        continue; // Behind the rider: not a warning.
      String description = firstDescription(props);
      int level = levelFor(category, props.optInt("magnitudeOfDelay", 0));
      fresh.add(new ParsedIncident(id, category, description, flat, level, flat[0], flat[1], Math.max(0.0, ahead),
                                   props.optInt("delay", 0)));
    }

    if (fresh.isEmpty())
    {
      clearPending();
      return;
    }

    // Incidents are notification-only: no recolouring here (the tile flow drawn by
    // MotoTrafficOverlay already colours the corridor; drawing both would fight over
    // the same overlay slot).

    boolean anySuppressed = false;
    for (ParsedIncident inc : fresh)
    {
      if (inc.aheadMeters > WARN_AHEAD_MAX_M)
        continue; // Still far ahead: fires on a later poll as the rider nears.
      if (mSeen.contains(inc.id))
        continue;
      if (!mVisible)
      {
        anySuppressed = true;
        continue; // Held, not marked seen: retried once visible.
      }
      IncidentListener listener = mListener;
      // Only mark seen when the listener actually warned; a suppressed
      // warning (banner busy, bar gone) is retried locally without network I/O.
      if (listener != null
          && listener.onIncident(inc.id, inc.category, inc.description, inc.lat, inc.lon, inc.aheadMeters,
                                 inc.delaySec))
        mSeen.add(inc.id);
      else
        anySuppressed = true;
    }

    if (anySuppressed)
    {
      mPendingData = root;
      mPendingLine = line;
      if (mVisible && mSampling)
        mMainHandler.postDelayed(mRetryPending, SUPPRESSED_RETRY_MS);
    }
    else
    {
      clearPending();
    }
  }

  private void retryPendingIncidents()
  {
    if (!mSampling || mPendingData == null || mPendingLine == null)
    {
      clearPending();
      return;
    }
    if (!mVisible)
      return;
    RoutingController routing = RoutingController.get();
    if (!routing.isNavigating() || !routing.isVehicleRouterType())
    {
      clearPending();
      return;
    }
    double[] current = routeLine();
    if (!isSameRoute(current, mPendingLine))
    {
      clearPending();
      return;
    }
    Location loc = app.organicmaps.MwmApplication.from(mContext).getLocationHelper().getSavedLocation();
    if (loc == null)
    {
      mMainHandler.postDelayed(mRetryPending, SUPPRESSED_RETRY_MS);
      return;
    }
    handleIncidents(mPendingData, mPendingLine, loc);
  }

  private void clearPending()
  {
    mPendingData = null;
    mPendingLine = null;
    mMainHandler.removeCallbacks(mRetryPending);
  }

  private static boolean isSameRoute(@Nullable double[] a, @Nullable double[] b)
  {
    return a != null && b != null && a.length == b.length && a[0] == b[0] && a[1] == b[1]
 && a[a.length - 2] == b[b.length - 2] && a[a.length - 1] == b[b.length - 1];
  }

  private static boolean isAlertCategory(int category)
  {
    return category == CAT_ACCIDENT || category == CAT_LANE_CLOSED || category == CAT_ROAD_CLOSED
 || category == CAT_ROAD_WORKS || category == CAT_JAM;
  }

  /// Native traffic levels: 0 free, 1 slow, 2 jam, 3 closed.
  private static int levelFor(int category, int magnitudeOfDelay)
  {
    if (category == CAT_ROAD_CLOSED || category == CAT_LANE_CLOSED)
      return 3;
    if (category == CAT_ACCIDENT)
      return magnitudeOfDelay >= 3 ? 2 : 1;
    if (category == CAT_ROAD_WORKS)
      return 1;
    // Jam: magnitude 1 minor, 2 moderate, 3 major, 4 undefined.
    return magnitudeOfDelay >= 3 ? 2 : 1;
  }

  @Nullable
  private static double[] parseGeometry(@NonNull JSONObject geom)
  {
    String type = geom.optString("type", "");
    JSONArray coords = geom.optJSONArray("coordinates");
    if (coords == null)
      return null;
    List<Double> out = new ArrayList<>();
    if ("Point".equals(type))
    {
      if (coords.length() < 2)
        return null;
      out.add(coords.optDouble(1, Double.NaN)); // lat
      out.add(coords.optDouble(0, Double.NaN)); // lon
      // A point incident is a valid corridor candidate; return it as-is
      // (nearRoute is vertex-based) instead of dropping it below.
      return checkedLatLons(out, 2);
    }
    else if ("LineString".equals(type))
    {
      for (int i = 0; i < coords.length(); i++)
      {
        JSONArray pt = coords.optJSONArray(i);
        if (pt == null || pt.length() < 2)
          continue;
        out.add(pt.optDouble(1, Double.NaN));
        out.add(pt.optDouble(0, Double.NaN));
      }
    }
    else
    {
      return null;
    }
    return checkedLatLons(out, 4);
  }

  private static double[] checkedLatLons(List<Double> values, int minValues)
  {
    if (values.size() < minValues)
      return null;
    double[] flat = new double[values.size()];
    for (int i = 0; i < values.size(); i++)
    {
      double v = values.get(i);
      if (Double.isNaN(v))
        return null;
      flat[i] = v;
    }
    return flat;
  }

  private static String firstDescription(@NonNull JSONObject props)
  {
    JSONArray events = props.optJSONArray("events");
    if (events != null)
    {
      for (int i = 0; i < events.length(); i++)
      {
        JSONObject e = events.optJSONObject(i);
        if (e != null)
        {
          String d = e.optString("description", "");
          if (!d.isEmpty())
            return d;
        }
      }
    }
    return "";
  }

  /// Cumulative along-route metres at every route vertex.
  private static double[] cumulativeMeters(double[] line)
  {
    int pairs = line.length / 2;
    double[] cumulative = new double[pairs];
    for (int i = 1; i < pairs; i++)
      cumulative[i] =
          cumulative[i - 1] + distanceMeters(line[(i - 1) * 2], line[(i - 1) * 2 + 1], line[i * 2], line[i * 2 + 1]);
    return cumulative;
  }

  /// Nearest route vertex to any of the given points, as
  /// {vertexIndex, distanceMeters} (index -1 when the route is empty).
  /// Coarse-to-fine: a strided scan finds the neighbourhood, then every
  /// vertex in it is checked, so the result is the true nearest vertex
  /// (no quantization error on long routes). Vertex-to-vertex is enough
  /// for a corridor filter at this scale.
  private static double[] nearestOnRoute(double[] line, double[] latLons)
  {
    int bestIdx = -1;
    double best = Double.MAX_VALUE;
    for (int v = 0; v + 1 < latLons.length; v += 2)
    {
      double[] near = nearestVertex(line, latLons[v], latLons[v + 1]);
      if (near[1] < best)
      {
        best = near[1];
        bestIdx = (int) near[0];
      }
    }
    return new double[] {bestIdx, best};
  }

  private static double[] nearestVertex(double[] line, double lat, double lon)
  {
    int pairs = line.length / 2;
    int step = Math.max(1, pairs / 400);
    int bestIdx = -1;
    double best = Double.MAX_VALUE;
    for (int i = 0; i < pairs; i += step)
    {
      double d = distanceMeters(lat, lon, line[i * 2], line[i * 2 + 1]);
      if (d < best)
      {
        best = d;
        bestIdx = i;
      }
    }
    if (bestIdx >= 0)
    {
      int lo = Math.max(0, bestIdx - step);
      int hi = Math.min(pairs - 1, bestIdx + step);
      for (int i = lo; i <= hi; i++)
      {
        double d = distanceMeters(lat, lon, line[i * 2], line[i * 2 + 1]);
        if (d < best)
        {
          best = d;
          bestIdx = i;
        }
      }
    }
    return new double[] {bestIdx, best};
  }

  @Nullable
  private static double[] routeLine()
  {
    try
    {
      double[] line = Framework.nativeGetRouteLine();
      return line != null && line.length >= 4 ? line : null;
    }
    catch (UnsatisfiedLinkError e)
    {
      return null;
    }
  }

  @Nullable
  private static double[] pointAheadOnRoute(double[] line, Location loc, double aheadMeters)
  {
    int nearest = 0;
    double best = Double.MAX_VALUE;
    for (int i = 0; i + 1 < line.length; i += 2)
    {
      double dLat = line[i] - loc.getLatitude();
      double dLon = line[i + 1] - loc.getLongitude();
      double d = dLat * dLat + dLon * dLon;
      if (d < best)
      {
        best = d;
        nearest = i;
      }
    }
    double walked = 0;
    for (int i = nearest; i + 3 < line.length; i += 2)
    {
      walked += distanceMeters(line[i], line[i + 1], line[i + 2], line[i + 3]);
      if (walked >= aheadMeters)
        return new double[] {line[i + 2], line[i + 3]};
    }
    int last = line.length - 2;
    return new double[] {line[last], line[last + 1]};
  }

  private static double distanceMeters(double lat1, double lon1, double lat2, double lon2)
  {
    double dLat = Math.toRadians(lat2 - lat1);
    double dLon = Math.toRadians(lon2 - lon1);
    double a =
        Math.sin(dLat / 2) * Math.sin(dLat / 2)
        + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
    return 6_371_000.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  }

  private static final class ParsedIncident
  {
    final String id;
    final int category;
    final String description;
    final double[] latLons;
    final int level;
    final double lat;
    final double lon;
    final double aheadMeters;
    final int delaySec;

    ParsedIncident(String id, int category, String description, double[] latLons, int level, double lat, double lon,
                   double aheadMeters, int delaySec)
    {
      this.id = id;
      this.category = category;
      this.description = description;
      this.latLons = latLons;
      this.level = level;
      this.lat = lat;
      this.lon = lon;
      this.aheadMeters = aheadMeters;
      this.delaySec = delaySec;
    }
  }
}
