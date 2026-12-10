package id.moto.link;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/// Updates RYDNEX LINK from the same GitHub releases as RYDNEX: the newest release that carries a
/// RYDNEX-LINK-vX.Y.Z.apk asset. Its version comes from the file name, since release tags follow RYDNEX.
final class LinkUpdater
{
  static final class Release
  {
    final String version;
    final String apkUrl;
    final long size;
    final String sha256;

    Release(String version, String apkUrl, long size, String sha256)
    {
      this.version = version;
      this.apkUrl = apkUrl;
      this.size = size;
      this.sha256 = sha256;
    }

    boolean isNewer()
    {
      return compare(version, BuildConfig.VERSION_NAME) > 0;
    }
  }

  interface CheckCallback
  {
    /// @param release null with an error, or when no release carries the app.
    void onResult(Release release, String error);
  }

  interface InstallCallback
  {
    void onProgress(int percent);

    void onStatus(String message, boolean finished);
  }

  private static final String TAG = "MotoLink";
  private static final String API = "https://api.github.com/repos/edgarjuvianno/moto-nav/releases?per_page=10";
  private static final String ACTION_INSTALL_STATUS = "id.moto.link.UPDATE_STATUS";
  private static final Pattern ASSET = Pattern.compile("(?i)^rydnex-link-v?(\\d+(?:\\.\\d+)*)\\.apk$");
  private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static volatile boolean sBusy;

  private LinkUpdater() {}

  static boolean isBusy()
  {
    return sBusy;
  }

  static void check(CheckCallback callback)
  {
    EXECUTOR.execute(() -> {
      try
      {
        Release r = fetchLatest();
        MAIN.post(() -> callback.onResult(r, null));
      }
      catch (Exception e)
      {
        Log.w(TAG, "Update check failed", e);
        MAIN.post(() -> callback.onResult(null, I18n.t("Couldn't check. Are you online?")));
      }
    });
  }

  private static Release fetchLatest() throws Exception
  {
    HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
    c.setConnectTimeout(10_000);
    c.setReadTimeout(15_000);
    c.setRequestProperty(I18n.t("Accept"), "application/vnd.github+json");
    c.setRequestProperty("User-Agent", "RYDNEX-LINK/" + BuildConfig.VERSION_NAME);
    String body;
    try (InputStream in = c.getInputStream())
    {
      body = new String(readAll(in), StandardCharsets.UTF_8);
    }
    finally
    {
      c.disconnect();
    }
    // Newest first; drafts and pre-releases are skipped.
    JSONArray releases = new JSONArray(body);
    for (int r = 0; r < releases.length(); r++)
    {
      JSONObject json = releases.getJSONObject(r);
      if (json.optBoolean("draft") || json.optBoolean("prerelease"))
        continue;
      JSONArray assets = json.optJSONArray("assets");
      for (int i = 0; assets != null && i < assets.length(); i++)
      {
        JSONObject a = assets.getJSONObject(i);
        Matcher m = ASSET.matcher(a.optString("name", ""));
        if (!m.matches())
          continue;
        String digest = a.optString("digest", "");
        String sha = digest.startsWith("sha256:") ? digest.substring(7).toLowerCase(Locale.ROOT) : null;
        return new Release(m.group(1), a.getString("browser_download_url"), a.optLong("size", 0), sha);
      }
    }
    return null;
  }

  static void downloadAndInstall(Context context, Release release, InstallCallback callback)
  {
    if (sBusy)
      return;
    sBusy = true;
    Context app = context.getApplicationContext();
    EXECUTOR.execute(() -> {
      File dir = new File(app.getCacheDir(), "update");
      File apk = new File(dir, "RYDNEX-LINK-" + release.version + ".apk");
      try
      {
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null)
          for (File f : old)
            if (!f.equals(apk))
              f.delete();
        download(release, apk, callback);
        if (release.sha256 != null && !release.sha256.equals(sha256(apk)))
          throw new IllegalStateException(I18n.t("Checksum mismatch"));
        post(callback, I18n.t("Installing…"), false);
        install(app, apk);
        post(callback, I18n.t("Confirm the update to finish installing"), false);
      }
      catch (Exception e)
      {
        Log.w(TAG, "Update failed", e);
        sBusy = false;
        post(callback, I18n.t("Update failed: ") + (e.getMessage() == null ? "error" : e.getMessage()), true);
      }
      finally
      {
        apk.delete();
      }
    });
  }

  private static void download(Release release, File out, InstallCallback callback) throws Exception
  {
    HttpURLConnection c = (HttpURLConnection) new URL(release.apkUrl).openConnection();
    c.setConnectTimeout(15_000);
    c.setReadTimeout(30_000);
    c.setInstanceFollowRedirects(true);
    c.setRequestProperty("User-Agent", "RYDNEX-LINK/" + BuildConfig.VERSION_NAME);
    long total = c.getContentLengthLong() > 0 ? c.getContentLengthLong() : release.size;
    try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(out))
    {
      byte[] buf = new byte[64 * 1024];
      long done = 0;
      int last = -1;
      int n;
      while ((n = in.read(buf)) > 0)
      {
        os.write(buf, 0, n);
        done += n;
        int pct = total > 0 ? (int) (done * 100 / total) : 0;
        if (pct != last)
        {
          last = pct;
          MAIN.post(() -> callback.onProgress(pct));
        }
      }
    }
    finally
    {
      c.disconnect();
    }
  }

  private static void install(Context context, File apk) throws Exception
  {
    PackageInstaller installer = context.getPackageManager().getPackageInstaller();
    PackageInstaller.SessionParams params =
        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    params.setAppPackageName(context.getPackageName());
    params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
    int id = installer.createSession(params);
    try (PackageInstaller.Session session = installer.openSession(id))
    {
      try (InputStream in = new FileInputStream(apk); OutputStream out = session.openWrite("base.apk", 0, apk.length()))
      {
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) > 0)
          out.write(buf, 0, n);
        session.fsync(out);
      }
      Intent status = new Intent(ACTION_INSTALL_STATUS).setClass(context, StatusReceiver.class);
      session.commit(PendingIntent.getBroadcast(context, id, status,
                                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE)
                         .getIntentSender());
    }
  }

  /// Shows Android's confirmation when it is needed and reports a failed install.
  public static final class StatusReceiver extends BroadcastReceiver
  {
    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context context, Intent intent)
    {
      int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
      if (status == PackageInstaller.STATUS_PENDING_USER_ACTION)
      {
        Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
        if (confirm != null)
          context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return;
      }
      sBusy = false;
      if (status != PackageInstaller.STATUS_SUCCESS)
      {
        String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        Toast.makeText(context, I18n.t("Update not installed") + (msg == null ? "" : ": " + msg), Toast.LENGTH_LONG).show();
      }
    }
  }

  private static void post(InstallCallback callback, String message, boolean finished)
  {
    MAIN.post(() -> callback.onStatus(message, finished));
  }

  private static byte[] readAll(InputStream in) throws Exception
  {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[16 * 1024];
    int n;
    while ((n = in.read(buf)) > 0)
      out.write(buf, 0, n);
    return out.toByteArray();
  }

  private static String sha256(File f) throws Exception
  {
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    try (InputStream in = new FileInputStream(f))
    {
      byte[] buf = new byte[64 * 1024];
      int n;
      while ((n = in.read(buf)) > 0)
        md.update(buf, 0, n);
    }
    StringBuilder sb = new StringBuilder();
    for (byte b : md.digest())
      sb.append(String.format(Locale.ROOT, "%02x", b));
    return sb.toString();
  }

  static int compare(String a, String b)
  {
    String[] x = a.split("\\.");
    String[] y = b.split("\\.");
    for (int i = 0; i < Math.max(x.length, y.length); i++)
    {
      int p = i < x.length ? parse(x[i]) : 0;
      int q = i < y.length ? parse(y[i]) : 0;
      if (p != q)
        return Integer.compare(p, q);
    }
    return 0;
  }

  private static int parse(String s)
  {
    try
    {
      return Integer.parseInt(s.replaceAll("\\D", ""));
    }
    catch (NumberFormatException e)
    {
      return 0;
    }
  }
}
