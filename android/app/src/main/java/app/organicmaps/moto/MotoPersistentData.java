package app.organicmaps.moto;

import android.content.Context;
import android.os.Environment;
import androidx.annotation.NonNull;
import app.organicmaps.sdk.settings.StoragePathManager;
import app.organicmaps.sdk.util.log.Logger;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Persistent data that survives app uninstall.
 *
 * When {@link MotoSetup.Feature#PERSISTENT_DATA} is on and granted (MANAGE_EXTERNAL_STORAGE),
 * user data (downloaded maps, bookmarks, recorded trips, trip planner plans) is copied to a
 * public directory on external storage that Android does NOT delete on uninstall.
 *
 * On first launch after a re-install, data is restored from the public directory back to the
 * app-private storage so the app keeps working as before.
 */
public final class MotoPersistentData
{
  private static final String TAG = "MotoPersistentData";

  // Public directory on external storage. Not app-specific, so it survives uninstall.
  private static final String ROOT_DIR_NAME = "OrganicMapsPersistent";

  // App-private data locations that must survive uninstall.
  private static final String PREFS_TRIPS = "moto_trips";
  private static final String PREFS_PLANS = "moto_plans";
  private static final String TRIPS_SUBDIR = "organicmaps_trips";

  private MotoPersistentData() {}

  private static final ExecutorService BACKUP_EXECUTOR = Executors.newSingleThreadExecutor();

  /**
   * Root public directory where persistent data is kept.
   */
  public static File rootDir(@NonNull Context context)
  {
    File root = publicRoot(context);
    if (root == null)
      return null;
    return new File(root, ROOT_DIR_NAME);
  }

  private static File publicRoot(@NonNull Context context)
  {
    // Prefer the public Documents directory. Falls back to the root of external storage.
    File docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);
    if (docs != null && (docs.exists() || docs.mkdirs()))
      return docs;
    File ext = Environment.getExternalStorageDirectory();
    if (ext != null && (ext.exists() || ext.mkdirs()))
      return ext;
    return null;
  }

  /**
   * True if PERSISTENT_DATA is wanted and its permission is granted.
   */
  public static boolean isActive(@NonNull Context context)
  {
    return MotoSetup.isOn(context, MotoSetup.Feature.PERSISTENT_DATA);
  }

  /**
   * True if the public persistent directory exists and is writable.
   */
  public static boolean isAvailable(@NonNull Context context)
  {
    File dir = rootDir(context);
    return dir != null && (dir.isDirectory() || dir.mkdirs());
  }

  /**
   * Copy all user data from app-private storage to the public persistent directory.
   * Called when the user turns PERSISTENT_DATA on, and periodically while it stays on.
   */
  public static void backup(@NonNull Context context)
  {
    if (!isActive(context) || !isAvailable(context))
      return;

    Context appCtx = context.getApplicationContext();
    BACKUP_EXECUTOR.execute(() -> backupNow(appCtx));
  }

  private static void backupNow(@NonNull Context context)
  {
    File dest = rootDir(context);
    if (dest == null)
      return;

    Logger.i(TAG, "Backing up persistent data to " + dest.getAbsolutePath());

    backupMaps(context, dest);
    backupBookmarks(context, dest);
    backupTrips(context, dest);
    backupPlans(context, dest);
  }

  /**
   * Restore user data from the public persistent directory to app-private storage.
   * Called on first launch after re-install, when internal data is missing or empty.
   */
  public static void restore(@NonNull Context context)
  {
    if (!isActive(context) || !isAvailable(context))
      return;

    File src = rootDir(context);
    if (src == null || !src.isDirectory())
      return;

    Logger.i(TAG, "Restoring persistent data from " + src.getAbsolutePath());

    restoreMaps(context, src);
    restoreBookmarks(context, src);
    restoreTrips(context, src);
    restorePlans(context, src);
  }

  // ------------------------------------------------------------------ maps

  private static void backupMaps(@NonNull Context context, File dest)
  {
    String storagePath = StoragePathManager.findMapsStorage(context);
    if (storagePath == null || storagePath.isEmpty())
      return;

    File srcDir = new File(storagePath);
    if (!srcDir.exists() || !srcDir.isDirectory())
      return;

    File mapsDest = new File(dest, "maps");
    copyDirectory(srcDir, mapsDest, StoragePathManager.MOVABLE_FILES_FILTER, true);
  }

  private static void restoreMaps(@NonNull Context context, File src)
  {
    File mapsSrc = new File(src, "maps");
    if (!mapsSrc.exists() || !mapsSrc.isDirectory())
      return;

    String storagePath = StoragePathManager.findMapsStorage(context);
    if (storagePath == null || storagePath.isEmpty())
      return;

    File dstDir = new File(storagePath);
    // Only restore if the app-private maps dir is empty (fresh install).
    File[] existing = dstDir.listFiles();
    if (dstDir.exists() && existing != null && existing.length > 0)
      return;

    copyDirectory(mapsSrc, dstDir, StoragePathManager.MOVABLE_FILES_FILTER, false);
  }

  // ------------------------------------------------------------- bookmarks

  private static void backupBookmarks(@NonNull Context context, File dest)
  {
    File filesDir = context.getFilesDir();
    if (filesDir == null || !filesDir.isDirectory())
      return;

    File bookmarksSrc = new File(filesDir, "bookmarks");
    if (!bookmarksSrc.exists() || !bookmarksSrc.isDirectory())
      return;

    File bookmarksDest = new File(dest, "bookmarks");
    copyDirectory(bookmarksSrc, bookmarksDest, null, true);
  }

  private static void restoreBookmarks(@NonNull Context context, File src)
  {
    File bookmarksSrc = new File(src, "bookmarks");
    if (!bookmarksSrc.exists() || !bookmarksSrc.isDirectory())
      return;

    File filesDir = context.getFilesDir();
    if (filesDir == null)
      return;

    File bookmarksDst = new File(filesDir, "bookmarks");
    // Only restore if bookmarks dir is empty (fresh install).
    File[] existing = bookmarksDst.listFiles();
    if (bookmarksDst.exists() && existing != null && existing.length > 0)
      return;

    copyDirectory(bookmarksSrc, bookmarksDst, null, false);
  }

  // ------------------------------------------------------------------ trips

  private static void backupTrips(@NonNull Context context, File dest)
  {
    // SharedPreferences file for trips.
    copyPrefsFile(context, PREFS_TRIPS, new File(dest, "trips"), true);

    // Trip sample/track files in external files dir.
    File extDir = context.getApplicationContext().getExternalFilesDir(null);
    if (extDir != null)
    {
      File tripsDir = new File(extDir, TRIPS_SUBDIR);
      if (tripsDir.exists() && tripsDir.isDirectory())
        copyDirectory(tripsDir, new File(dest, "trips_files"), null, true);
    }
  }

  private static void restoreTrips(@NonNull Context context, File src)
  {
    File tripsPrefsSrc = new File(src, "trips");
    if (tripsPrefsSrc.exists() && tripsPrefsSrc.isFile())
    {
      File tripsPrefsDst = prefsFile(context, PREFS_TRIPS);
      if (!tripsPrefsDst.exists())
        copyFile(tripsPrefsSrc, tripsPrefsDst, false);
    }

    File tripsFilesSrc = new File(src, "trips_files");
    if (tripsFilesSrc.exists() && tripsFilesSrc.isDirectory())
    {
      File extDir = context.getApplicationContext().getExternalFilesDir(null);
      if (extDir != null)
      {
        File tripsDir = new File(extDir, TRIPS_SUBDIR);
        copyDirectory(tripsFilesSrc, tripsDir, null, false);
      }
    }
  }

  // ------------------------------------------------------------ trip plans

  private static void backupPlans(@NonNull Context context, File dest)
  {
    copyPrefsFile(context, PREFS_PLANS, new File(dest, "plans"), true);
  }

  private static void restorePlans(@NonNull Context context, File src)
  {
    File plansPrefsSrc = new File(src, "plans");
    if (plansPrefsSrc.exists() && plansPrefsSrc.isFile())
    {
      File plansPrefsDst = prefsFile(context, PREFS_PLANS);
      if (!plansPrefsDst.exists())
        copyFile(plansPrefsSrc, plansPrefsDst, false);
    }
  }

  // -------------------------------------------------------------- helpers

  private static File prefsFile(@NonNull Context context, @NonNull String name)
  {
    File appDir = context.getFilesDir().getParentFile();
    return new File(new File(appDir, "shared_prefs"), name + ".xml");
  }

  private static void copyPrefsFile(@NonNull Context context, @NonNull String name, File dest,
                                    boolean overwrite)
  {
    File src = prefsFile(context, name);
    if (!src.exists() || !src.isFile())
      return;
    copyFile(src, dest, overwrite);
  }

  /**
   * Copy all files (optionally filtered) from srcDir to dstDir.
   * @param overwrite if true, overwrite existing files in dstDir (used for backup);
   *                  if false, never overwrite (used for restore).
   */
  private static void copyDirectory(@NonNull File srcDir, @NonNull File dstDir,
                                    java.io.FilenameFilter filter, boolean overwrite)
  {
    if (!srcDir.isDirectory())
      return;
    if (!dstDir.exists() && !dstDir.mkdirs())
      return;

    File[] files = srcDir.listFiles(filter);
    if (files == null)
      return;

    for (File srcFile : files)
    {
      if (srcFile.isDirectory())
      {
        copyDirectory(srcFile, new File(dstDir, srcFile.getName()), filter, overwrite);
        continue;
      }
      copyFile(srcFile, new File(dstDir, srcFile.getName()), overwrite);
    }
  }

  private static void copyFile(@NonNull File src, @NonNull File dst, boolean overwrite)
  {
    if (!src.exists() || !src.isFile())
      return;
    if (dst.exists() && !overwrite)
      return; // never overwrite an existing restored file

    File parent = dst.getParentFile();
    if (parent != null && !parent.exists() && !parent.mkdirs())
      return;

    try (FileInputStream fis = new FileInputStream(src);
         FileOutputStream fos = new FileOutputStream(dst);
         FileChannel in = fis.getChannel();
         FileChannel out = fos.getChannel())
    {
      in.transferTo(0, in.size(), out);
    }
    catch (IOException e)
    {
      Logger.w(TAG, "Failed to copy " + src.getAbsolutePath() + " to " + dst.getAbsolutePath(), e);
    }
  }
}