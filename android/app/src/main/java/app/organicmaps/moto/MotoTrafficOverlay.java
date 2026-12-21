package app.organicmaps.moto;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import app.organicmaps.sdk.Framework;
import app.organicmaps.sdk.routing.RoutingController;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Traffic flow tiles from TomTom over the BLE relay, drawn over whatever the map shows.
 *
 * Always-on sampling (no navigation gate): fetches zoom-12 flow tiles whenever
 * sampling is attached and not zoomed far out. A cheap 1-second poll watches
 * which zoom-12 tile the visible centre sits in; the network is touched only when
 * (a) that tile changed and then stayed put for {@link #TILE_STABLE_MS} — so a pan,
 * fling or zoom animation that crosses several tiles in seconds causes one request
 * for the tile the user settles on, not one per crossed tile — or (b) the same tile
 * has not been refreshed for {@link #REFRESH_INTERVAL_MS}. A minimum gap between
 * requests ({@link #MIN_REQUEST_INTERVAL_MS}) guards tile-border oscillation, and a
 * failed/empty answer retries after {@link #BACKOFF_INTERVAL_MS}.
 * When vehicle navigation is active, segments are corridor-filtered near the route
 * and road closures are reported through {@link ClosureListener}. When not
 * navigating, all parsed segments in the tile are drawn (or set DRAW_WHEN_IDLE = false
 * to only warm-fetch without drawing).
 */
public final class MotoTrafficOverlay
{
  private static final String TAG = "MotoTrafficOverlay";

  public static final int LEVEL_FREE = 0; // lancar (hijau)
  public static final int LEVEL_SLOW = 1; // padat / melambat (kuning/oranye)
  public static final int LEVEL_JAM = 2; // macet berat (merah)
  public static final int LEVEL_CLOSED = 3; // jalan ditutup (hitam/merah tua)

  // Set to false if you only want background/idle tile fetching without
  // rendering full-tile traffic worms when vehicle navigation is off.
  private static final boolean DRAW_WHEN_IDLE = true;

  // Cheap local poll: reads the viewport rect only, never the network.
  private static final long VIEWPORT_POLL_MS = 1_000L;
  // A changed tile must hold still this long before we fetch it. Pan/zoom
  // animations and follow-mode wobble keep resetting the candidate, so only
  // the tile the user actually settles on gets requested.
  private static final long TILE_STABLE_MS = 3_000L;
  // Same tile as last fetch: refresh speeds at most this often.
  private static final long REFRESH_INTERVAL_MS = 5 * 60_000L;
  // No successful fetch for this long (LINK down, phone unreachable): the
  // drawn colours are fiction, clear them instead of leaving them up.
  private static final long TRAFFIC_STALE_MS = 15 * 60_000L;
  // Hard floor between any two requests, whatever triggered them.
  private static final long MIN_REQUEST_INTERVAL_MS = 15_000L;
  // Guarantee bound: staying outside the fetched tile this long forces a fetch
  // of the current tile even if the candidate keeps flipping across a tile
  // border (riding along the border line) and never holds still for TILE_STABLE_MS.
  private static final long OUTSIDE_TILE_MAX_MS = 30_000L;
  // Zoomed out beyond ~2 tiles across (~19 km on screen), tile traffic is
  // sub-pixel clutter (thick coloured worms over hairline roads) and every
  // settled pan would burn quota for nothing: skip fetching and clear any
  // drawn overlay until the user zooms back in.
  private static final double MAX_VIEWPORT_SPAN_DEG = 2.0 * 360.0 / 4096.0;
  // Only segments within this distance of the active route are drawn/bannered
  // while navigating.
  private static final double CORRIDOR_TOLERANCE_M = 200.0;
  private static final double CORRIDOR_CELL_DEG = 0.002; // ~220 m grid for the filter
  private static final long BACKOFF_INTERVAL_MS = 60_000L;
  private static final long NO_TILE = Long.MIN_VALUE;
  // Sent in the traffic request for protocol compatibility; LINK fetches one zoom-12
  // vector tile around the requested point regardless (see OnlineData.fetchFlowTiles).
  private static final int FLOW_ZOOM = 12;

  private final Context mContext;
  private final Handler mMainHandler = new Handler(Looper.getMainLooper());
  private ExecutorService mParseExecutor = Executors.newSingleThreadExecutor();

  private final Runnable mTick = new Runnable() {
    @Override
    public void run()
    {
      if (!mSampling)
        return;
      checkViewport();
      mMainHandler.postDelayed(this, VIEWPORT_POLL_MS);
    }
  };

  /// Notified on the main thread when a sampled segment reports a road closure.
  /// Fired on every sampling tick for the same closure; deduping the banner is
  /// the listener's job (MotoBar keeps a warned-set for the ride).
  /// Only fired while vehicle navigation is active.
  public interface ClosureListener
  {
    void onRoadClosed(@NonNull String segmentId, double lat, double lon);
  }

  @Nullable
  private ClosureListener mClosureListener;

  private boolean mSampling;
  // Written by finishTick (parse thread or relay callback), read by the poll tick.
  private volatile boolean mFetchInFlight;
  // Tile (packed x/y at FLOW_ZOOM) of the last successful fetch, and the tile
  // currently being watched for stability after a viewport move.
  private volatile long mFetchedTile = NO_TILE;
  private long mPendingTile = NO_TILE;
  private long mPendingSinceMs;
  private long mOutsideTileSinceMs;
  private volatile long mLastSuccessMs;
  private volatile boolean mStaleCleared;
  private long mLastRequestMs;
  private volatile long mNextRetryMs;
  private boolean mZoomCleared;
  private boolean mScreenCleared;

  public void setClosureListener(@Nullable ClosureListener listener)
  {
    mClosureListener = listener;
  }

  public MotoTrafficOverlay(@NonNull Context context)
  {
    mContext = context.getApplicationContext();
  }

  /// Starts (or stops) the periodic viewport sampling regardless of navigation state.
  public void setSampling(boolean sampling)
  {
    if (mSampling == sampling)
      return;
    mSampling = sampling;
    if (mSampling)
    {
      if (mParseExecutor.isShutdown() || mParseExecutor.isTerminated())
        mParseExecutor = Executors.newSingleThreadExecutor();
      mFetchedTile = NO_TILE;
      mPendingTile = NO_TILE;
      mOutsideTileSinceMs = 0;
      mZoomCleared = false;
      mScreenCleared = false;
      mLastSuccessMs = 0;
      mStaleCleared = false;
      mLastRequestMs = 0;
      mNextRetryMs = 0;
      mMainHandler.post(mTick);
    }
    else
    {
      mMainHandler.removeCallbacks(mTick);
      clear();
    }
  }

  public boolean isSampling()
  {
    return mSampling;
  }

  /// Starts sampling. Call when the map becomes visible (activity start);
  /// {@link #detach()} stops it again so nothing polls in the background.
  public void attach()
  {
    setSampling(true);
  }

  public void detach()
  {
    setSampling(false);
  }

  /// One poll of the visible rect: decides whether a tile fetch is due, without
  /// fetching on every poll. A fetch fires when the centre's tile changed and then
  /// held still for {@link #TILE_STABLE_MS}, or when the fetched tile is
  /// {@link #REFRESH_INTERVAL_MS} old. {@link #MIN_REQUEST_INTERVAL_MS} caps the
  /// request rate in all cases.
  private void checkViewport()
  {
    if (!mSampling || mFetchInFlight)
      return;

    if (MotoBar.isMenuScreenOpen())
    {
      mPendingTile = NO_TILE;
      mOutsideTileSinceMs = 0;
      if (!mScreenCleared)
      {
        mScreenCleared = true;
        clear();
      }
      return;
    }
    if (mScreenCleared)
    {
      mScreenCleared = false;
      mFetchedTile = NO_TILE;
    }

    double[] center = viewportCenter();
    if (center == null)
    {
      android.location.Location loc =
          app.organicmaps.MwmApplication.from(mContext).getLocationHelper().getSavedLocation();
      if (loc == null)
        return;
      center = new double[] {loc.getLatitude(), loc.getLongitude()};
    }

    if (isZoomedFarOut())
    {
      mPendingTile = NO_TILE;
      mOutsideTileSinceMs = 0;
      if (!mZoomCleared)
      {
        mZoomCleared = true;
        clear();
      }
      return;
    }
    mZoomCleared = false;

    long now = SystemClock.elapsedRealtime();
    // Stale-data guard runs before the retry/min-interval gates so a dead
    // LINK clears the overlay promptly instead of leaving old colours up.
    if (!mStaleCleared && mLastSuccessMs > 0 && now - mLastSuccessMs > TRAFFIC_STALE_MS)
    {
      mStaleCleared = true;
      Log.i(TAG, "Traffic data stale, clearing overlay");
      clear();
    }
    if (now < mNextRetryMs || now - mLastRequestMs < MIN_REQUEST_INTERVAL_MS)
      return;

    long tile = tileKey(center[0], center[1]);
    if (tile == mFetchedTile)
    {
      mPendingTile = NO_TILE;
      mOutsideTileSinceMs = 0;
      if (now - mLastSuccessMs >= REFRESH_INTERVAL_MS)
        fetchTile(center, tile);
      return;
    }

    // Outside the fetched tile: the stable-candidate path below is the fast
    // route, this bound is the guarantee when the candidate keeps flipping.
    if (mOutsideTileSinceMs == 0)
      mOutsideTileSinceMs = now;
    else if (now - mOutsideTileSinceMs >= OUTSIDE_TILE_MAX_MS)
    {
      fetchTile(center, tile);
      return;
    }

    if (tile != mPendingTile)
    {
      mPendingTile = tile;
      mPendingSinceMs = now;
      return;
    }
    if (now - mPendingSinceMs >= TILE_STABLE_MS)
      fetchTile(center, tile);
  }

  /// Fetches the one vector flow tile containing {@code center} over the relay.
  private void fetchTile(double[] center, long tile)
  {
    mFetchInFlight = true;
    mPendingTile = NO_TILE;
    mOutsideTileSinceMs = 0;
    mLastRequestMs = SystemClock.elapsedRealtime();
    final long fetchStartedAt = mLastRequestMs;
    final List<ParsedSegment> collected = Collections.synchronizedList(new ArrayList<>());
    final int[] done = {0};
    MotoOnlineRelay.get(mContext).traffic(center[0], center[1], FLOW_ZOOM, (status, data) -> {
      boolean ok = MotoOnlineRelay.STATUS_OK.equalsIgnoreCase(status) && data != null;
      if (ok)
      {
        final JSONObject root = data;
        try
        {
          mParseExecutor.execute(() -> {
            collected.addAll(parseTomTomFlowSegments(root));
            finishTick(collected, done, 1, fetchStartedAt, tile, true);
          });
        }
        catch (java.util.concurrent.RejectedExecutionException e)
        {
          finishTick(collected, done, 1, fetchStartedAt, tile, false);
        }
      }
      else
      {
        finishTick(collected, done, 1, fetchStartedAt, tile, false);
      }
    });
  }

  /// Zoom-{@link #FLOW_ZOOM} tile containing a lat/lon, packed as (x << 32) | y.
  /// Mirrors TrafficTiles.tileXY on the phone side; only equality matters here.
  private static long tileKey(double lat, double lon)
  {
    int n = 1 << FLOW_ZOOM;
    long x = (long) Math.floor((lon + 180.0) / 360.0 * n);
    double latR = Math.toRadians(Math.max(-85.0, Math.min(85.0, lat)));
    double y = (1.0 - Math.log(Math.tan(latR) + 1.0 / Math.cos(latR)) / Math.PI) / 2.0 * n;
    long yi = (long) Math.floor(y);
    x = Math.max(0, Math.min(n - 1, x));
    yi = Math.max(0, Math.min(n - 1, yi));
    return (x << 32) | (yi & 0xFFFFFFFFL);
  }

  /// True when the visible rect spans more than ~2 flow tiles: traffic drawn
  /// from one tile would be invisible clutter at that zoom. False when the
  /// rect is unavailable (the GPS fallback in checkViewport still applies).
  private static boolean isZoomedFarOut()
  {
    try
    {
      double[] rect = Framework.nativeGetViewportRect();
      if (rect == null || rect.length < 4)
        return false;
      // [minLat, minLon, maxLat, maxLon]
      return rect[3] - rect[1] > MAX_VIEWPORT_SPAN_DEG || rect[2] - rect[0] > MAX_VIEWPORT_SPAN_DEG;
    }
    catch (UnsatisfiedLinkError e)
    {
      return false;
    }
  }

  @Nullable
  private static double[] viewportCenter()
  {
    try
    {
      double[] rect = Framework.nativeGetViewportRect();
      if (rect == null || rect.length < 4)
      {
        double[] c = Framework.nativeGetScreenRectCenter();
        return c != null && c.length >= 2 ? c : null;
      }
      // [minLat, minLon, maxLat, maxLon]
      return new double[] {(rect[0] + rect[2]) / 2.0, (rect[1] + rect[3]) / 2.0};
    }
    catch (UnsatisfiedLinkError e)
    {
      return null;
    }
  }

  private void finishTick(List<ParsedSegment> collected, int[] done, int total, long fetchStartedAt, long tile,
                          boolean okStatus)
  {
    synchronized (done)
    {
      if (++done[0] < total)
        return;
    }
    mFetchInFlight = false;
    if (!okStatus)
    {
      // No usable answer: retry the same tile after the backoff, not after 5 min.
      mNextRetryMs = SystemClock.elapsedRealtime() + BACKOFF_INTERVAL_MS;
    }
    else
    {
      mFetchedTile = tile;
      mLastSuccessMs = fetchStartedAt;
      mStaleCleared = false;
      mNextRetryMs = 0;
    }
    if (collected.isEmpty())
    {
      if (okStatus)
      {
        Log.i(TAG, "Tile answered with no traffic segments");
        clear(); // Do not leave stale colours from the previous tile on screen.
      }
      else
      {
        Log.w(TAG, "No traffic segments parsed from tile response");
      }
      return;
    }
    mMainHandler.post(() -> {
      if (!mSampling)
        return;
      if (MotoBar.isMenuScreenOpen())
      {
        mFetchedTile = NO_TILE;
        mScreenCleared = true;
        clear();
        return;
      }
      if (isZoomedFarOut())
      {
        // Zoomed out while this fetch was in flight: do not draw, and forget
        // the tile so zooming back in re-fetches instead of staying blank.
        mFetchedTile = NO_TILE;
        clear();
        return;
      }

      boolean navigating = isVehicleNavigating();
      List<ParsedSegment> drawing;
      double[] route = null;
      if (navigating)
      {
        // Corridor limit: only stretches near the active route are drawn or
        // bannered. A missing route line (rebuild in progress) keeps the
        // previous overlay and re-fetches soon instead of clearing to blank.
        route = routeLine();
        if (route == null || route.length < 4)
        {
          mFetchedTile = NO_TILE;
          return;
        }
        drawing = filterNearRoute(collected, route);
      }
      else
      {
        if (!DRAW_WHEN_IDLE)
        {
          clear();
          return;
        }
        drawing = collected;
      }

      if (drawing.isEmpty())
      {
        clear();
        return;
      }

      ClosureListener listener = mClosureListener;
      if (listener != null && navigating)
      {
        // "Ahead" only: a closure behind the rider (same tile, already
        // passed) must not banner as if it were coming up.
        double riderAt = Double.NaN;
        double[] cumulative = null;
        android.location.Location loc =
            app.organicmaps.MwmApplication.from(mContext).getLocationHelper().getSavedLocation();
        if (route != null && loc != null)
        {
          cumulative = cumulativeMeters(route);
          int riderIdx = nearestRouteIndex(route, loc.getLatitude(), loc.getLongitude());
          if (riderIdx >= 0)
            riderAt = cumulative[riderIdx];
        }
        for (ParsedSegment seg : drawing)
        {
          if (seg.level != LEVEL_CLOSED || seg.latLons.length < 2)
            continue;
          if (!Double.isNaN(riderAt) && cumulative != null && route != null)
          {
            int segIdx = nearestRouteIndex(route, seg.latLons[0], seg.latLons[1]);
            if (segIdx >= 0 && cumulative[segIdx] < riderAt - 100.0)
              continue; // Behind the rider.
          }
          listener.onRoadClosed(seg.id, seg.latLons[0], seg.latLons[1]);
        }
      }

      // Explicit framing: [validCount, level0, pairs0, lat0, lon0, ..., level1, pairs1, ...]
      int validCount = 0;
      int totalLen = 1;
      for (ParsedSegment seg : drawing)
      {
        int pairs = seg.latLons.length / 2;
        if (pairs < 2)
          continue;
        validCount++;
        totalLen += 2 + pairs * 2;
      }
      if (validCount == 0)
        return;

      double[] payload = new double[totalLen];
      int n = 0;
      payload[n++] = validCount;
      for (ParsedSegment seg : drawing)
      {
        int pairs = seg.latLons.length / 2;
        if (pairs < 2)
          continue;
        payload[n++] = seg.level;
        payload[n++] = pairs;
        System.arraycopy(seg.latLons, 0, payload, n, pairs * 2);
        n += pairs * 2;
      }
      try
      {
        Log.i(TAG, "Applying traffic segments: count=" + validCount + " doubles=" + payload.length);
        Framework.nativeApplyTrafficSegments(payload);
        mZoomCleared = false; // A later zoom-out must clear this fresh overlay again.
      }
      catch (UnsatisfiedLinkError e)
      {
        Log.w(TAG, "JNI traffic belum terpasang di Framework: " + e.getMessage());
      }
    });
  }

  private static boolean isVehicleNavigating()
  {
    RoutingController routing = RoutingController.get();
    return routing != null && routing.isNavigating() && routing.isVehicleRouterType();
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

  /// Cumulative along-route metres at every route vertex.
  private static double[] cumulativeMeters(double[] route)
  {
    int pairs = route.length / 2;
    double[] cumulative = new double[pairs];
    for (int i = 1; i < pairs; i++)
      cumulative[i] = cumulative[i - 1]
                    + distanceMeters(route[(i - 1) * 2], route[(i - 1) * 2 + 1], route[i * 2], route[i * 2 + 1]);
    return cumulative;
  }

  /// Index of the route vertex nearest a point (-1 when the route is empty).
  /// Coarse-to-fine so long routes stay exact without a full scan each call.
  private static int nearestRouteIndex(double[] route, double lat, double lon)
  {
    int pairs = route.length / 2;
    int step = Math.max(1, pairs / 400);
    int bestIdx = -1;
    double best = Double.MAX_VALUE;
    for (int i = 0; i < pairs; i += step)
    {
      double d = distanceMeters(lat, lon, route[i * 2], route[i * 2 + 1]);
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
        double d = distanceMeters(lat, lon, route[i * 2], route[i * 2 + 1]);
        if (d < best)
        {
          best = d;
          bestIdx = i;
        }
      }
    }
    return bestIdx;
  }

  /// Keeps only segments with a vertex within {@link #CORRIDOR_TOLERANCE_M} of
  /// the route. Route points are grid-indexed (~220 m cells) so the filter is
  /// a hash lookup per segment vertex, not an O(segments x route) scan.
  private static List<ParsedSegment> filterNearRoute(List<ParsedSegment> segments, double[] route)
  {
    Map<Long, List<double[]>> grid = new HashMap<>();
    // Thin by distance (~50 m spacing), not by index fraction of the whole
    // route: index-based striding spaces samples kilometres apart on long
    // routes and the corridor filter would drop on-route segments.
    double lastLat = Double.NaN;
    double lastLon = Double.NaN;
    for (int i = 0; i + 1 < route.length; i += 2)
    {
      double lat = route[i];
      double lon = route[i + 1];
      if (!Double.isNaN(lastLat) && distanceMeters(lastLat, lastLon, lat, lon) < 50.0)
        continue;
      lastLat = lat;
      lastLon = lon;
      double[] pt = {lat, lon};
      grid.computeIfAbsent(cellKey(pt[0], pt[1]), k -> new ArrayList<>()).add(pt);
    }
    List<ParsedSegment> out = new ArrayList<>();
    for (ParsedSegment seg : segments)
    {
      if (nearRoute(seg.latLons, grid))
        out.add(seg);
    }
    return out;
  }

  private static long cellKey(double lat, double lon)
  {
    return cellKey((long) Math.floor(lat / CORRIDOR_CELL_DEG), (long) Math.floor(lon / CORRIDOR_CELL_DEG));
  }

  private static long cellKey(long cellLat, long cellLon)
  {
    return (cellLat << 32) | (cellLon & 0xFFFFFFFFL);
  }

  private static boolean nearRoute(double[] latLons, Map<Long, List<double[]>> grid)
  {
    for (int i = 0; i + 1 < latLons.length; i += 2)
    {
      double lat = latLons[i];
      double lon = latLons[i + 1];
      long cx = (long) Math.floor(lat / CORRIDOR_CELL_DEG);
      long cy = (long) Math.floor(lon / CORRIDOR_CELL_DEG);
      for (long dx = -1; dx <= 1; dx++)
      {
        for (long dy = -1; dy <= 1; dy++)
        {
          List<double[]> pts = grid.get(cellKey(cx + dx, cy + dy));
          if (pts == null)
            continue;
          for (double[] pt : pts)
          {
            if (distanceMeters(lat, lon, pt[0], pt[1]) <= CORRIDOR_TOLERANCE_M)
              return true;
          }
        }
      }
    }
    return false;
  }

  private static double distanceMeters(double lat1, double lon1, double lat2, double lon2)
  {
    double dLat = Math.toRadians(lat2 - lat1);
    double dLon = Math.toRadians(lon2 - lon1);
    double a =
        Math.sin(dLat / 2) * Math.sin(dLat / 2)
        + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
    return 6_371_000.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1 - a)));
  }

  public void clear()
  {
    mMainHandler.post(() -> {
      try
      {
        Framework.nativeClearTrafficSegments();
      }
      catch (UnsatisfiedLinkError ignored)
      {}
    });
  }

  public void shutdown()
  {
    detach();
    clear();
    mParseExecutor.shutdownNow();
  }

  /// Parses both payload shapes LINK can return for traffic:
  /// - tile batches: {"segments":[{"latLons":[lat,lon,...] or "lat,lon,...",
  ///   "level":0..3,"currentSpeed":N,"roadClosure":bool}, ...]} ("level" from LINK
  ///   wins; the current/free-flow ratio is the fallback for older payloads)
  /// - legacy single segment: {"flowSegmentData":{...}} (kept for safety).
  private static List<ParsedSegment> parseTomTomFlowSegments(@NonNull JSONObject root)
  {
    List<ParsedSegment> out = new ArrayList<>();
    try
    {
      JSONArray segs = root.optJSONArray("segments");
      if (segs != null)
      {
        for (int i = 0; i < segs.length(); i++)
        {
          JSONObject s = segs.optJSONObject(i);
          if (s == null)
            continue;
          boolean closure = s.optBoolean("roadClosure", false);
          int level = s.has("level")
                        ? clampLevel(s.optInt("level", 0), closure)
                        : computeLevel(s.optDouble("currentSpeed", -1), s.optDouble("freeFlowSpeed", -1), closure);
          if (level < 0)
            continue; // Unknown speed: no colour to draw, skip rather than invent one.

          double[] flat = parseLatLons(s.opt("latLons"));
          if (flat == null || flat.length < 4)
            continue;
          String id = "tile_" + flat[0] + "_" + flat[1];
          out.add(new ParsedSegment(id, flat, level));
        }
        Log.i(TAG, "Parsed segments=" + out.size() + "/" + segs.length());
        return out;
      }

      JSONObject data = root.optJSONObject("flowSegmentData");
      if (data == null)
        return out;
      boolean roadClosure = data.optBoolean("roadClosure", false);
      int level = computeLevel(data.optDouble("currentSpeed", -1), data.optDouble("freeFlowSpeed", -1), roadClosure);
      if (level < 0)
        return out;
      JSONObject coordsObj = data.optJSONObject("coordinates");
      if (coordsObj == null)
        return out;
      JSONArray coords = coordsObj.optJSONArray("coordinate");
      if (coords == null || coords.length() < 2)
        return out;
      double[] flatLatLons = new double[coords.length() * 2];
      for (int i = 0; i < coords.length(); i++)
      {
        JSONObject p = coords.optJSONObject(i);
        if (p == null)
          return out;
        flatLatLons[i * 2] = p.getDouble("latitude");
        flatLatLons[i * 2 + 1] = p.getDouble("longitude");
      }
      String frc = data.optString("frc", "seg");
      out.add(new ParsedSegment(frc + "_" + flatLatLons[0] + "_" + flatLatLons[1], flatLatLons, level));
    }
    catch (Exception e)
    {
      Log.e(TAG, "Gagal parse JSON TomTom flowSegmentData", e);
    }
    return out;
  }

  @Nullable
  private static double[] parseLatLons(@Nullable Object raw)
  {
    if (raw instanceof JSONArray)
    {
      JSONArray arr = (JSONArray) raw;
      if (arr.length() < 4)
        return null;
      double[] flat = new double[arr.length()];
      for (int i = 0; i < arr.length(); i++)
      {
        double v = arr.optDouble(i, Double.NaN);
        if (Double.isNaN(v))
          return null;
        flat[i] = v;
      }
      return flat;
    }
    if (raw instanceof String)
    {
      String latLonsStr = ((String) raw).trim();
      if (latLonsStr.isEmpty())
        return null;
      String[] parts = latLonsStr.split(",");
      if (parts.length < 4)
        return null;
      double[] flat = new double[parts.length];
      for (int i = 0; i < parts.length; i++)
      {
        try
        {
          flat[i] = Double.parseDouble(parts[i].trim());
        }
        catch (NumberFormatException nfe)
        {
          return null;
        }
      }
      return flat;
    }
    return null;
  }

  private static int clampLevel(int level, boolean roadClosure)
  {
    if (roadClosure)
      return LEVEL_CLOSED;
    return Math.max(LEVEL_FREE, Math.min(LEVEL_CLOSED, level));
  }

  /// Ratio-based level for the legacy single-segment shape. Returns -1 when the
  /// speeds are unknown and the road is not closed, so callers skip the segment.
  private static int computeLevel(double currentSpeed, double freeFlowSpeed, boolean roadClosure)
  {
    if (roadClosure)
      return LEVEL_CLOSED;
    if (currentSpeed < 0 || freeFlowSpeed <= 0)
      return -1;

    double ratio = currentSpeed / freeFlowSpeed;
    if (ratio < 0.35)
      return LEVEL_JAM;
    if (ratio < 0.70)
      return LEVEL_SLOW;
    return LEVEL_FREE;
  }

  private static final class ParsedSegment
  {
    final String id;
    final double[] latLons;
    final int level;

    ParsedSegment(String id, double[] latLons, int level)
    {
      this.id = id;
      this.latLons = latLons;
      this.level = level;
    }
  }
}
