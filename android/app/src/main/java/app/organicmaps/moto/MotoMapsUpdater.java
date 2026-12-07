package app.organicmaps.moto;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import app.organicmaps.BuildConfig;
import app.organicmaps.sdk.Framework;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/// Maps-only releases (tools/moto/maps/moto_maps.py release --maps-only): maps/latest.json names the newest
/// one; its countries.json, once applied, makes the rebuilt Indonesia mwms show as updates and points their
/// downloads at that release. The mwms themselves are downloaded by the user as before.
final class MotoMapsUpdater
{
  private static final String TAG = "MotoMapsUpdater";
  private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

  private MotoMapsUpdater() {}

  /// Main thread only.
  static void check()
  {
    long current = Framework.nativeGetMotoMapsVersion();
    String baseUrl = Framework.nativeGetMotoMapsUrl();
    Handler main = new Handler(Looper.getMainLooper());
    EXECUTOR.execute(() -> {
      try
      {
        JSONObject latest = new JSONObject(fetch(BuildConfig.MOTO_MAPS_LATEST));
        long version = latest.getLong("version");
        if (!isUsable(version, latest.optString("min_app", ""), current, MotoUpdater.currentVersion()))
          return;
        String tag = latest.getString("tag");
        String json = fetch(baseUrl + tag + "/countries.json");
        if (!sha256(json).equals(latest.getString("countries_sha256").toLowerCase(Locale.ROOT)))
        {
          Log.w(TAG, "countries.json of " + tag + " doesn't match latest.json");
          return;
        }
        main.post(() -> {
          boolean applied = Framework.nativeApplyMotoCountries(json);
          Log.i(TAG, "Maps " + tag + (applied ? " applied" : " skipped"));
        });
      }
      catch (Exception e)
      {
        Log.w(TAG, "Maps check failed", e);
      }
    });
  }

  static boolean isUsable(long version, @NonNull String minApp, long current, @NonNull String appVersion)
  {
    return version > current && MotoUpdater.Release.compare(appVersion, minApp) >= 0;
  }

  @NonNull
  private static String fetch(@NonNull String url) throws Exception
  {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setConnectTimeout(10_000);
    c.setReadTimeout(15_000);
    c.setRequestProperty("User-Agent", "MotoNav/" + MotoUpdater.currentVersion());
    try (InputStream in = c.getInputStream())
    {
      return new String(MotoUpdater.readAll(in), StandardCharsets.UTF_8);
    }
    finally
    {
      c.disconnect();
    }
  }

  @NonNull
  private static String sha256(@NonNull String text) throws Exception
  {
    StringBuilder sb = new StringBuilder();
    for (byte b : MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)))
      sb.append(String.format(Locale.ROOT, "%02x", b));
    return sb.toString();
  }
}
