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
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Traffic flow tiles from TomTom over the BLE relay, drawn over whatever the map shows.
 *
 * Viewport-driven (not navigation-driven): a Handler tick every
 * {@link #SAMPLE_INTERVAL_MS} fetches one zoom-12 vector tile around the centre of the
 * currently visible rect and hands its segments to the native overlay, so traffic is
 * visible around the route while navigating and across the visible map when not.
 * Sampling is quota-friendly (one tile request covers ~9.7 km; tile quota is
 * 200K/month) and backs off to {@link #BACKOFF_INTERVAL_MS} after a failed answer.
 * Road closures found in the tile are reported through {@link ClosureListener} only
 * while vehicle navigation is active — the banner is a riding warning, the colours
 * are always drawn.
 */
public final class MotoTrafficOverlay
{
  private static final String TAG = "MotoTrafficOverlay";

  public static final int LEVEL_FREE   = 0; // lancar (hijau)
  public static final int LEVEL_SLOW   = 1; // padat / melambat (kuning/oranye)
  public static final int LEVEL_JAM    = 2; // macet berat (merah)
  public static final int LEVEL_CLOSED = 3; // jalan ditutup (hitam/merah tua)

  private static final long SAMPLE_INTERVAL_MS = 15_000L;
  private static final long BACKOFF_INTERVAL_MS = 60_000L;
  // Sent in the traffic request for protocol compatibility; LINK fetches one zoom-12
  // vector tile around the requested point regardless (see OnlineData.fetchFlowTiles).
  private static final int FLOW_ZOOM = 12;

  private final Context mContext;
  private final Handler mMainHandler = new Handler(Looper.getMainLooper());
  private final ExecutorService mParseExecutor = Executors.newSingleThreadExecutor();

  private final Runnable mTick = new Runnable() {
    @Override
    public void run()
    {
      if (!mSampling)
        return;
      fetchVisible();
      mMainHandler.postDelayed(this, mNextIntervalMs);
    }
  };

  /// Notified on the main thread when a sampled segment reports a road closure, so the
  /// UI can warn the rider once per closure (deduped by segment id + position).
  /// Only fired while vehicle navigation is active.
  public interface ClosureListener
  {
    void onRoadClosed(@NonNull String segmentId, double lat, double lon);
  }

  @Nullable
  private ClosureListener mClosureListener;

  private boolean mSampling;
  private boolean mFetchInFlight;
  private long mNextIntervalMs = SAMPLE_INTERVAL_MS;
  private long mLastFetchMs;

  public void setClosureListener(@Nullable ClosureListener listener)
  {
    mClosureListener = listener;
  }

  public MotoTrafficOverlay(@NonNull Context context)
  {
    mContext = context.getApplicationContext();
  }

  /// Starts (or stops) the periodic viewport sampling. Tiles are drawn whenever the
  /// map is up; there is no navigation gate on fetching or drawing.
  public void setSampling(boolean sampling)
  {
    if (mSampling == sampling)
      return;
    mSampling = sampling;
    if (mSampling)
    {
      mNextIntervalMs = SAMPLE_INTERVAL_MS;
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

  /// Starts sampling immediately. Call once after construction.
  public void attach()
  {
    setSampling(true);
  }

  public void detach()
  {
    setSampling(false);
  }

  /// Fetches one vector flow tile around the centre of the visible rect. Never per
  /// location change: callers are the sampling tick only. Still gated by
  /// {@link #isSampling()}. Falls back to the saved GPS position when the viewport
  /// rect is unavailable (engine not created yet).
  private void fetchVisible()
  {
    if (!mSampling || mFetchInFlight)
      return;

    double[] center = viewportCenter();
    if (center == null)
    {
      android.location.Location loc =
          app.organicmaps.MwmApplication.from(mContext).getLocationHelper().getSavedLocation();
      if (loc == null)
        return;
      center = new double[] {loc.getLatitude(), loc.getLongitude()};
    }

    mFetchInFlight = true;
    final long fetchStartedAt = SystemClock.elapsedRealtime();
    final List<ParsedSegment> collected = Collections.synchronizedList(new ArrayList<>());
    final int[] done = {0};
    MotoOnlineRelay.get(mContext).traffic(center[0], center[1], FLOW_ZOOM, (status, data) -> {
      boolean ok = MotoOnlineRelay.STATUS_OK.equalsIgnoreCase(status) && data != null;
      if (ok)
      {
        final JSONObject root = data;
        mParseExecutor.execute(() -> {
          collected.addAll(parseTomTomFlowSegments(root));
          finishTick(collected, done, 1, fetchStartedAt);
        });
      }
      else
      {
        finishTick(collected, done, 1, fetchStartedAt);
      }
    });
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

  private void finishTick(List<ParsedSegment> collected, int[] done, int total, long fetchStartedAt)
  {
    synchronized (done)
    {
      if (++done[0] < total)
        return;
    }
    mFetchInFlight = false;
    mLastFetchMs = fetchStartedAt;
    mNextIntervalMs = collected.isEmpty() ? BACKOFF_INTERVAL_MS : SAMPLE_INTERVAL_MS;
    if (collected.isEmpty())
    {
      Log.w(TAG, "No traffic segments parsed from tile response");
      return;
    }
    mMainHandler.post(() -> {
      if (!mSampling)
        return;
      // Closure banners are riding warnings: only while vehicle navigation is on.
      // The colours below are always drawn.
      ClosureListener listener = mClosureListener;
      boolean navigating = RoutingController.get().isNavigating()
          && RoutingController.get().isVehicleRouterType();
      if (listener != null && navigating)
      {
        for (ParsedSegment seg : collected)
        {
          if (seg.level == LEVEL_CLOSED && seg.latLons.length >= 2)
            listener.onRoadClosed(seg.id, seg.latLons[0], seg.latLons[1]);
        }
      }
      // Explicit framing: [validCount, level0, pairs0, lat0, lon0, ..., level1, pairs1, ...]
      int validCount = 0;
      int totalLen = 1;
      for (ParsedSegment seg : collected)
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
      for (ParsedSegment seg : collected)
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
      }
      catch (UnsatisfiedLinkError e)
      {
        Log.w(TAG, "JNI traffic belum terpasang di Framework: " + e.getMessage());
      }
    });
  }

  public void clear()
  {
    mMainHandler.post(() -> {
      try
      {
        Framework.nativeClearTrafficSegments();
      }
      catch (UnsatisfiedLinkError ignored)
      {
      }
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
  ///   "currentSpeed":N,"freeFlowSpeed":N,"roadClosure":bool}, ...]}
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
          int level = computeLevel(s.optDouble("currentSpeed", -1), s.optDouble("freeFlowSpeed", -1), closure);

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

  private static int computeLevel(double currentSpeed, double freeFlowSpeed, boolean roadClosure)
  {
    if (roadClosure)
      return LEVEL_CLOSED;
    if (currentSpeed < 0 || freeFlowSpeed <= 0)
      return LEVEL_FREE;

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
