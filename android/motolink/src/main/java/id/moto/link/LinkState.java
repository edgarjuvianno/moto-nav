package id.moto.link;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/// What the phone knows about the head unit. Stored values survive restarts; the rest is the live link state.
/// Main thread only.
final class LinkState
{
  enum Status
  {
    NOT_PAIRED,
    /// Paired, link service stopped; CompanionDeviceManager wakes us when Moto Nav shows up.
    WAITING,
    CONNECTING,
    CONNECTED,
    BLUETOOTH_OFF,
    /// The head unit refused us (bond lost on one side, or it paired another phone).
    REPAIR_NEEDED,
    /// Moto Nav speaks another protocol version.
    UPDATE_NEEDED,
  }

  interface Listener
  {
    void onLinkStateChanged();
  }

  private static final String PREFS = "link";
  private static final String KEY_ADDRESS = "address";
  private static final String KEY_ASSOCIATION = "association";
  private static final String KEY_HEAD_NAME = "head_name";
  private static final String KEY_HEAD_APP = "head_app";
  private static final String KEY_LAST_SEEN = "last_seen";
  private static final String KEY_REPAIR = "repair_needed";
  private static final String KEY_WEATHER = "weather";

  private static LinkState sInstance;

  private final SharedPreferences mPrefs;
  private final List<Listener> mListeners = new ArrayList<>();
  private Status mStatus;
  private int mHeadBattery = -1;
  private boolean mHeadCharging;
  private long mConnectedSince;
  private int mHeadVersion;

  private LinkState(Context context)
  {
    mPrefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    mStatus = address() == null ? Status.NOT_PAIRED
            : mPrefs.getBoolean(KEY_REPAIR, false) ? Status.REPAIR_NEEDED
                                                    : Status.WAITING;
  }

  static synchronized LinkState get(Context context)
  {
    if (sInstance == null)
      sInstance = new LinkState(context);
    return sInstance;
  }

  void addListener(Listener l)
  {
    mListeners.add(l);
  }

  void removeListener(Listener l)
  {
    mListeners.remove(l);
  }

  /// For state kept elsewhere (places, notification settings) that the screens also show.
  void notifyChanged()
  {
    changed();
  }

  private void changed()
  {
    for (Listener l : new ArrayList<>(mListeners))
      l.onLinkStateChanged();
  }

  // ---- Pairing ----

  String address()
  {
    return mPrefs.getString(KEY_ADDRESS, null);
  }

  int associationId()
  {
    return mPrefs.getInt(KEY_ASSOCIATION, -1);
  }

  boolean isPaired()
  {
    return address() != null;
  }

  void setAssociation(int id)
  {
    mPrefs.edit().putInt(KEY_ASSOCIATION, id).apply();
  }

  void setPaired(String address)
  {
    mPrefs.edit().putString(KEY_ADDRESS, address).putBoolean(KEY_REPAIR, false).apply();
    setStatus(Status.WAITING);
  }

  void clearPairing()
  {
    mPrefs.edit().clear().apply();
    mHeadBattery = -1;
    setStatus(Status.NOT_PAIRED);
  }

  // ---- Live state ----

  Status status()
  {
    return mStatus;
  }

  void setStatus(Status status)
  {
    if (status == Status.CONNECTED && mStatus != Status.CONNECTED)
      mConnectedSince = System.currentTimeMillis();
    if (status != Status.CONNECTED)
      mHeadBattery = -1;
    if (status == Status.REPAIR_NEEDED || mStatus == Status.REPAIR_NEEDED)
      mPrefs.edit().putBoolean(KEY_REPAIR, status == Status.REPAIR_NEEDED).apply();
    if (status == mStatus)
      return;
    mStatus = status;
    changed();
  }

  void onHello(String name, String app, int version)
  {
    mHeadVersion = version;
    mPrefs.edit().putString(KEY_HEAD_NAME, name).putString(KEY_HEAD_APP, app).apply();
    changed();
  }

  void onHeadBattery(int level, boolean charging)
  {
    mHeadBattery = level;
    mHeadCharging = charging;
    changed();
  }

  /// The last forecast sent to the head unit, as the weather message's JSON.
  void onWeather(String json)
  {
    mPrefs.edit().putString(KEY_WEATHER, json).apply();
    changed();
  }

  String weather()
  {
    return mPrefs.getString(KEY_WEATHER, null);
  }

  void markSeen()
  {
    mPrefs.edit().putLong(KEY_LAST_SEEN, System.currentTimeMillis()).apply();
  }

  String headName()
  {
    String name = mPrefs.getString(KEY_HEAD_NAME, "");
    return name == null || name.isEmpty() ? "RYDNEX" : name;
  }

  String headApp()
  {
    return mPrefs.getString(KEY_HEAD_APP, "");
  }

  int headVersion()
  {
    return mHeadVersion;
  }

  int headBattery()
  {
    return mHeadBattery;
  }

  boolean headCharging()
  {
    return mHeadCharging;
  }

  long connectedSince()
  {
    return mConnectedSince;
  }

  long lastSeen()
  {
    return mPrefs.getLong(KEY_LAST_SEEN, 0);
  }
}
