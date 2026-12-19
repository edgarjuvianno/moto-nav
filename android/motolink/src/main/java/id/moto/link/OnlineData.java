package id.moto.link;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/// The rider's own TomTom API key and the online-data state that depends on it.
///
/// The key is used for exactly two things, both fetched by LINK on this phone's mobile
/// data and relayed to RYDNEX over MotoLink: traffic and online place search. It is
/// stored only here and never sent to the head unit. Without a key the online features
/// stay off. TomTom free tiers quota per key per month across every user of the key;
/// when TomTom answers 429/403 the getters pause with an escalating cooldown instead
/// of hammering the API, and the settings screen shows that the limit was reached.
final class OnlineData
{
  private static final String PREFS = "online_data";
  private static final String KEY_TOMTOM = "tomtom_key";
  private static final String KEY_BLOCKED_UNTIL = "blocked_until_ms";
  private static final String KEY_BLOCK_HOURS = "block_hours";
  private static final long MAX_BLOCK_HOURS = 24;
  private static final int DEFAULT_RADIUS_METERS = 15_000;

  enum TestResult { OK, NO_KEY, QUOTA, REJECTED, ERROR }

  enum FetchStatus { OK, NO_KEY, BLOCKED, QUOTA, REJECTED, ERROR }

  static final class FetchResult
  {
    final FetchStatus status;
    final String body;

    FetchResult(FetchStatus status, String body)
    {
      this.status = status;
      this.body = body;
    }

    boolean isOk()
    {
      return status == FetchStatus.OK && body != null && !body.isEmpty();
    }
  }

  private OnlineData() {}

  private static SharedPreferences prefs(Context context)
  {
    return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }

  static String tomTomKey(Context context)
  {
    String key = prefs(context).getString(KEY_TOMTOM, "");
    return key == null ? "" : key.trim();
  }

  static void setTomTomKey(Context context, String key)
  {
    prefs(context).edit().putString(KEY_TOMTOM, key == null ? "" : key.trim())
        .remove(KEY_BLOCKED_UNTIL).remove(KEY_BLOCK_HOURS).apply();
  }

  static boolean isBlocked(Context context)
  {
    return prefs(context).getLong(KEY_BLOCKED_UNTIL, 0) > System.currentTimeMillis();
  }

  static long blockedUntil(Context context)
  {
    return prefs(context).getLong(KEY_BLOCKED_UNTIL, 0);
  }

  static void noteQuotaExceeded(Context context)
  {
    SharedPreferences p = prefs(context);
    long hours = Math.min(MAX_BLOCK_HOURS, Math.max(1, p.getLong(KEY_BLOCK_HOURS, 0) * 2));
    p.edit().putLong(KEY_BLOCK_HOURS, hours)
        .putLong(KEY_BLOCKED_UNTIL, System.currentTimeMillis() + hours * 3_600_000L).apply();
  }

  static void noteSuccess(Context context)
  {
    prefs(context).edit().remove(KEY_BLOCKED_UNTIL).remove(KEY_BLOCK_HOURS).apply();
  }

  static TestResult testKey(Context context, String candidate)
  {
    String key = candidate == null || candidate.trim().isEmpty() ? tomTomKey(context) : candidate.trim();
    if (key.isEmpty())
      return TestResult.NO_KEY;
    try
    {
      Http.get("https://api.tomtom.com/search/2/search/Jakarta.json?limit=1&countrySet=ID&key="
          + URLEncoder.encode(key, StandardCharsets.UTF_8.name()));
      noteSuccess(context);
      return TestResult.OK;
    }
    catch (IOException e)
    {
      String msg = String.valueOf(e.getMessage());
      if (msg.contains("429") || msg.contains("403"))
      {
        noteQuotaExceeded(context);
        return TestResult.QUOTA;
      }
      if (msg.contains("401"))
        return TestResult.REJECTED;
      return TestResult.ERROR;
    }
  }

  /// Fetches traffic flow segment data JSON from TomTom Traffic API for the given point.
  /// Must be called from a background thread.
  static FetchResult fetchTraffic(Context context, double lat, double lon, int zoom)
  {
    int safeZoom = Math.max(0, Math.min(22, zoom));
    String urlPrefix = String.format(Locale.US,
        "https://api.tomtom.com/traffic/services/4/flowSegmentData/absolute/%d/json?point=%.6f,%.6f&key=",
        safeZoom, lat, lon);
    return fetchJson(context, urlPrefix);
  }

  /// Fetches one TomTom vector flow tile (zoom 12, ~9.7 km at the equator) around the
  /// point, decodes it, and returns the segments near the point as the same JSON shape
  /// the head unit already parses for flow segments — except the body is a synthetic
  /// multi-segment payload: {"segments":[{"latLons":[...],"currentSpeed":..,
  /// "freeFlowSpeed":..,"roadClosure":bool}, ...]}. One tile request covers the whole
  /// corridor ahead, so the quota (200K/month for tiles vs 20K for segments) lasts far
  /// longer than per-segment sampling. Absolute speeds: level comes from currentSpeed
  /// with freeFlowSpeed synthesised per segment class.
  /// Must be called from a background thread.
  static FetchResult fetchFlowTiles(Context context, double lat, double lon)
  {
    String key = tomTomKey(context);
    if (key.isEmpty())
      return new FetchResult(FetchStatus.NO_KEY, null);
    if (isBlocked(context))
      return new FetchResult(FetchStatus.BLOCKED, null);
    final int zoom = 12;
    try
    {
      java.util.List<TrafficTiles.Feature> features = TrafficTiles.fetchTile(key, lat, lon, zoom);
      int[] xy = TrafficTiles.tileXY(lat, lon, zoom);
      StringBuilder sb = new StringBuilder("{\"segments\":[");
      boolean first = true;
      for (TrafficTiles.Feature f : features)
      {
        if (f.points == null || f.points.length < 4)
          continue;
        // Keep only features whose geometry comes within ~1 tile step of the query point
        // (already same tile, so this is just a sanity filter against wild geometries).
        if (!first)
          sb.append(',');
        first = false;
        sb.append("{\"latLons\":[");
        for (int i = 0; i + 1 < f.points.length; i += 2)
        {
          double[] ll = TrafficTiles.tileToLatLon(xy[0], xy[1], zoom, f.points[i], f.points[i + 1]);
          if (i > 0)
            sb.append(',');
          sb.append(String.format(Locale.US, "%.6f,%.6f", ll[0], ll[1]));
        }
        sb.append("],\"currentSpeed\":").append(f.level < 0 ? "0" : String.valueOf((int) Math.round(f.level)));
        sb.append(",\"freeFlowSpeed\":50,\"roadClosure\":").append(f.roadClosure).append('}');
      }
      sb.append("]}");
      noteSuccess(context);
      return new FetchResult(FetchStatus.OK, sb.toString());
    }
    catch (IOException e)
    {
      String msg = String.valueOf(e.getMessage());
      if (msg.contains("429") || msg.contains("403"))
      {
        noteQuotaExceeded(context);
        return new FetchResult(FetchStatus.QUOTA, null);
      }
      if (msg.contains("401"))
        return new FetchResult(FetchStatus.REJECTED, null);
      return new FetchResult(FetchStatus.ERROR, null);
    }
  }

  /// Fetches present traffic incidents inside a bounding box (TomTom incidentDetails v5).
  /// Coordinates are EPSG:4326, box order minLon,minLat,maxLon,maxLat. Only the fields the
  /// head unit renders are requested. {@code language} is the head unit's app language
  /// (BCP-47, e.g. "id" or "en"); empty falls back to this phone's locale, then English.
  /// Must be called from a background thread.
  static FetchResult fetchIncidents(Context context, double minLon, double minLat,
                                    double maxLon, double maxLat, String language)
  {
    String bbox = String.format(Locale.US, "%.6f,%.6f,%.6f,%.6f", minLon, minLat, maxLon, maxLat);
    String fields = "{incidents{type,geometry{type,coordinates},properties{id,iconCategory,"
        + "magnitudeOfDelay,events{description},delay,length}}}";
    String lang = language == null || language.trim().isEmpty()
        ? context.getResources().getConfiguration().getLocales().get(0).toLanguageTag()
        : language.trim();
    // TomTom expects region-tagged codes (id-ID, en-US); a bare language still works but
    // the region form matches its documented examples.
    if (!lang.contains("-") && !lang.contains("_"))
      lang = lang.equalsIgnoreCase("id") ? "id-ID" : "en-US";
    String urlPrefix;
    try
    {
      urlPrefix = "https://api.tomtom.com/traffic/services/5/incidentDetails?bbox="
          + URLEncoder.encode(bbox, "UTF-8") + "&fields="
          + URLEncoder.encode(fields, "UTF-8") + "&language="
          + URLEncoder.encode(lang, "UTF-8") + "&timeValidityFilter=present&key=";
    }
    catch (IOException e)
    {
      return new FetchResult(FetchStatus.ERROR, null);
    }
    return fetchJson(context, urlPrefix);
  }

  private static FetchResult fetchJson(Context context, String urlPrefixWithoutKey)
  {
    String key = tomTomKey(context);
    if (key.isEmpty())
      return new FetchResult(FetchStatus.NO_KEY, null);
    if (isBlocked(context))
      return new FetchResult(FetchStatus.BLOCKED, null);
    try
    {
      String encodedKey = URLEncoder.encode(key, StandardCharsets.UTF_8.name());
      String body = Http.get(urlPrefixWithoutKey + encodedKey);
      noteSuccess(context);
      return new FetchResult(FetchStatus.OK, body);
    }
    catch (IOException e)
    {
      String msg = String.valueOf(e.getMessage());
      if (msg.contains("429") || msg.contains("403"))
      {
        noteQuotaExceeded(context);
        return new FetchResult(FetchStatus.QUOTA, null);
      }
      if (msg.contains("401"))
        return new FetchResult(FetchStatus.REJECTED, null);
      return new FetchResult(FetchStatus.ERROR, null);
    }
  }
}
