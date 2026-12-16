package app.organicmaps.moto;

import android.Manifest;
import app.organicmaps.MwmApplication;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattServer;
import android.bluetooth.BluetoothGattServerCallback;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import app.organicmaps.BuildConfig;
import id.moto.link.protocol.Framer;
import id.moto.link.protocol.Message;
import id.moto.link.protocol.Messages;
import id.moto.link.protocol.Protocol;
import id.moto.link.protocol.Rides;
import id.moto.link.protocol.ProtocolException;
import id.moto.link.protocol.Reassembler;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONException;
import org.json.JSONObject;

/// Moto Link GATT server: the head unit side of the link to the RYDNEX LINK phone app.
/// All state lives on the main thread; binder callbacks are copied and posted there.
@SuppressLint("MissingPermission")
public final class MotoLinkServer
{
  public interface Listener
  {
    void onPhoneLinkChanged();
  }

  /// What the phone forwards: notifications, calls, and icons as they arrive. Separate from {@link Listener} so the
  /// home screen and the Settings card can both listen.
  public interface PhoneListener extends Listener
  {
    void onPhoneNotification(@NonNull Messages.Notif notif);

    void onPhoneNotificationRemoved(@NonNull String id);

    void onPhoneCall(@NonNull Messages.Call call);

    /// An icon requested by {@link #getIcon} arrived.
    void onPhoneIcon(@NonNull String hash);

    /// A place shared on the phone; already acknowledged, so it arrives once.
    void onPhonePlace(@NonNull Messages.Place place);

    /// A trip sent from RYDNEX LINK, once per trip id; already saved as {@code plan}.
    void onPhoneTrip(@NonNull id.moto.link.protocol.Gpx.Trip trip, @NonNull MotoTripPlans.Plan plan);

    /// A forecast for the phone's position.
    void onPhoneWeather(@NonNull Messages.Weather weather);

    /// The phone stopped ringing: found it there, or it timed out.
    void onPhoneFindStopped();
  }

  private static final String TAG = "MotoLink";
  private static final String PREFS = "moto_link";
  // The phone in use: the only one that may connect outside pairing.
  private static final String KEY_ADDRESS = "phone_address";
  private static final long BIKE_POS_MS = 60_000;
  // Every paired phone, as {address: {name, alias, app, seen}}.
  private static final String KEY_PHONES = "phones";
  // One-phone keys from before M7, moved into KEY_PHONES once.
  private static final String KEY_NAME = "phone_name";
  private static final String KEY_ALIAS = "phone_alias";
  private static final String KEY_APP = "phone_app";
  private static final String KEY_LAST_SEEN = "phone_last_seen";
  private static final String KEY_WEATHER = "weather";

  private static final int PIN_TRIES = 3;
  private static final long PAIRING_SCAN_MS = 45_000L;
  /// Bluetooth's pairing protocol gives up after about 30 s without an answer.
  private static final long BOND_PROMPT_MS = 30_000L;
  private static final long PAIRING_WINDOW_MS = 120_000L;
  private static final long NOTIFY_TIMEOUT_MS = 30_000L;
  private static final long NOTIFY_RETRY_MS = 100L;
  private static final int NOTIFY_RETRIES = 5;
  private static final long ADAPTER_SETTLE_MS = 1500L;
  private static final String HEAD_UNIT_NAME = "RYDNEX";

  private static MotoLinkServer sInstance;

  /// One connected central. Only the paired phone (or, while pairing, a newly bonded one) gets past the checks.
  private static final class Peer
  {
    final BluetoothDevice device;
    int mtu = Protocol.DEFAULT_MTU;
    boolean subscribed;
    final Reassembler in = new Reassembler();
    final Framer out = new Framer();

    Peer(BluetoothDevice device)
    {
      this.device = device;
    }
  }

  private static final class Packet
  {
    final Peer peer;
    final byte[] value;
    int retries;

    Packet(Peer peer, byte[] value)
    {
      this.peer = peer;
      this.value = value;
    }
  }

  private final Context mContext;
  private final MotoHidLink mHidLink;
  private final SharedPreferences mPrefs;
  private long mSeenSaved;
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  @Nullable
  private Listener mListener;
  @Nullable
  private PhoneListener mPhoneListener;
  private final MotoLinkIcons mIcons;
  /// A place that arrived while nobody listened; handed over by {@link #setPhoneListener}.
  @Nullable
  private Messages.Place mPendingPlace;
  @Nullable
  private id.moto.link.protocol.Gpx.Trip mPendingTrip;
  @Nullable
  private MotoTripPlans.Plan mPendingPlan;
  /// Recently received place ids: an ack lost with the link makes the phone send the place again.
  private final ArrayDeque<String> mPlaceIds = new ArrayDeque<>();
  /// Icon hashes asked for on the current link, so each is requested once.
  private final Set<String> mRequestedIcons = new HashSet<>();
  private boolean mStarted;

  @Nullable
  private BluetoothGattServer mServer;
  @Nullable
  private BluetoothGattCharacteristic mToPhone;
  private final ArrayDeque<BluetoothGattService> mPendingServices = new ArrayDeque<>();
  private boolean mReady;

  @Nullable
  private BluetoothLeAdvertiser mAdvertiser;
  private boolean mAdvertising;
  private boolean mAdvertisingFast;
  private boolean mAdvertiseName = true;

  private final Map<String, Peer> mPeers = new HashMap<>();
  /// The paired phone after its hello; null while it is not linked.
  @Nullable
  private Peer mPhone;
  private long mLinkedSince;
  private int mPhoneBattery = -1;
  private boolean mPhoneCharging;
  private int mPhoneSignal = -1;
  private String mPhoneNet = "";
  private boolean mVersionMismatch;
  private int mPhoneVersion;

  /// The phone was asked to ring and hasn't reported back yet.
  private boolean mFinding;
  private long mFindStart;
  private boolean mFindRefused;

  private long mPairingUntil;
  /// Shown on the head unit while pairing is open; a new phone must send it in its hello.
  private String mPairingPin = "";
  private int mWrongPins;
  @Nullable
  private String mWrongPinPhone;
  private boolean mClosedByWrongPins;
  @Nullable
  private String mOldLinkPhone;
  /// A phone Android is bonding with while pairing is open, and since when (elapsedRealtime).
  @Nullable
  private String mBondingPhone;
  private long mBondingSince;
  /// Android shows its pairing prompt as a dialog in front only if a Bluetooth scan ran in the last minute,
  /// otherwise as a notification that times out unseen. Keep a scan fresh while pairing is open.
  private final Runnable mPairingScan = new Runnable() {
    @Override
    public void run()
    {
      BluetoothAdapter adapter = adapter();
      if (adapter != null && canScan())
        adapter.startDiscovery();
      mHandler.postDelayed(this, PAIRING_SCAN_MS);
    }
  };
  private final Runnable mPairingTimeout = this::closePairing;

  private final ArrayDeque<Packet> mQueue = new ArrayDeque<>();
  @Nullable
  private Packet mInFlight;
  private final Runnable mNotifyTimeout = this::onNotifyTimeout;

  private int mBatteryLevel = -1;
  private boolean mBatteryCharging;
  private final java.util.concurrent.ExecutorService mRidesExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
  private volatile long mCancelledRide;
  // Ignition went off: stop sending positions until the head unit is powered again.
  private boolean mBikeParked;
  private final Runnable mBikePosTick = new Runnable() {
    @Override
    public void run()
    {
      sendBikePos(false);
      mHandler.postDelayed(this, BIKE_POS_MS);
    }
  };
  private int mSentBatteryLevel = -1;
  private boolean mSentBatteryCharging;
  private final AdvertiseCallback mAdvertiseCallback = new AdvertiseCallback() {
    @Override
    public void onStartSuccess(AdvertiseSettings settingsInEffect)
    {
      Log.i(TAG, "Advertising" + (mAdvertisingFast ? " (pairing)" : ""));
    }

    @Override
    public void onStartFailure(int errorCode)
    {
      mHandler.post(() -> {
        Log.w(TAG, "Advertising failed: " + errorCode);
        mAdvertising = false;
        // A long Bluetooth name doesn't fit the scan response; the service UUID alone is enough for the phone.
        if (errorCode == ADVERTISE_FAILED_DATA_TOO_LARGE && mAdvertiseName)
        {
          mAdvertiseName = false;
          updateAdvertising();
        }
      });
    }
  };

  private final BroadcastReceiver mAdapterReceiver = new BroadcastReceiver() {
    @Override
    public void onReceive(Context context, Intent intent)
    {
      int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
      if (state == BluetoothAdapter.STATE_ON)
        mHandler.postDelayed(MotoLinkServer.this::open, ADAPTER_SETTLE_MS);
      else if (state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF)
        close();
    }
  };

  private final BroadcastReceiver mBondReceiver = new BroadcastReceiver() {
    @Override
    public void onReceive(Context context, Intent intent)
    {
      BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
      int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE);
      if (device == null || !isPairing())
        return;
      if (state == BluetoothDevice.BOND_BONDING)
      {
        String name = device.getName();
        mBondingPhone = name == null || name.isEmpty() ? "A phone" : name;
        mBondingSince = SystemClock.elapsedRealtime();
      }
      else
        mBondingPhone = null;
      changed();
    }
  };

  private final BroadcastReceiver mBatteryReceiver = new BroadcastReceiver() {
    @Override
    public void onReceive(Context context, Intent intent)
    {
      int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
      int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
      int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
      if (level < 0 || scale <= 0)
        return;
      mBatteryLevel = level * 100 / scale;
      boolean wasCharging = mBatteryCharging;
      mBatteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
      if (mBatteryCharging && !wasCharging)
        mBikeParked = false;
      sendBatteryIfChanged();
    }
  };

  private final BluetoothGattServerCallback mCallback = new BluetoothGattServerCallback() {
    @Override
    public void onServiceAdded(int status, BluetoothGattService service)
    {
      mHandler.post(() -> onServiceAddedMain(status, service));
    }

    @Override
    public void onConnectionStateChange(BluetoothDevice device, int status, int newState)
    {
      mHandler.post(() -> {
        if (newState == BluetoothProfile.STATE_CONNECTED)
          onConnected(device);
        else if (newState == BluetoothProfile.STATE_DISCONNECTED)
          onDisconnected(device, status);
      });
    }

    @Override
    public void onMtuChanged(BluetoothDevice device, int mtu)
    {
      mHandler.post(() -> {
        Peer peer = mPeers.get(key(device));
        if (peer != null)
          peer.mtu = mtu;
        Log.i(TAG, "MTU " + mtu);
      });
    }

    @Override
    public void onCharacteristicWriteRequest(BluetoothDevice device, int requestId,
                                             BluetoothGattCharacteristic characteristic, boolean preparedWrite,
                                             boolean responseNeeded, int offset, byte[] value)
    {
      byte[] copy = value == null ? new byte[0] : Arrays.copyOf(value, value.length);
      mHandler.post(() -> onWrite(device, requestId, characteristic, preparedWrite, responseNeeded, offset, copy));
    }

    @Override
    public void onDescriptorWriteRequest(BluetoothDevice device, int requestId, BluetoothGattDescriptor descriptor,
                                         boolean preparedWrite, boolean responseNeeded, int offset, byte[] value)
    {
      byte[] copy = value == null ? new byte[0] : Arrays.copyOf(value, value.length);
      mHandler.post(() -> onDescriptorWrite(device, requestId, descriptor, preparedWrite, responseNeeded, offset, copy));
    }

    @Override
    public void onDescriptorReadRequest(BluetoothDevice device, int requestId, int offset,
                                        BluetoothGattDescriptor descriptor)
    {
      mHandler.post(() -> {
        Peer peer = mPeers.get(key(device));
        byte[] value = peer != null && peer.subscribed ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                                                       : BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE;
        if (offset > value.length)
          respond(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null);
        else
          respond(device, requestId, BluetoothGatt.GATT_SUCCESS, offset,
                  Arrays.copyOfRange(value, offset, value.length));
      });
    }

    @Override
    public void onCharacteristicReadRequest(BluetoothDevice device, int requestId, int offset,
                                            BluetoothGattCharacteristic characteristic)
    {
      mHandler.post(() -> respond(device, requestId, BluetoothGatt.GATT_READ_NOT_PERMITTED, offset, null));
    }

    @Override
    public void onExecuteWrite(BluetoothDevice device, int requestId, boolean execute)
    {
      mHandler.post(() -> respond(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, 0, null));
    }

    @Override
    public void onNotificationSent(BluetoothDevice device, int status)
    {
      mHandler.post(() -> onSent(device, status));
    }
  };

  private MotoLinkServer(@NonNull Context context)
  {
    mContext = context.getApplicationContext();
    mHidLink = new MotoHidLink(mContext, this::pairedAddress);
    mPrefs = mContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    mIcons = new MotoLinkIcons(mContext);
    migratePhone();
  }

  /// A phone RYDNEX was paired with.
  public static final class Phone
  {
    @NonNull
    public final String address;
    @NonNull
    public final String name;
    @NonNull
    public final String app;
    public final long lastSeen;

    Phone(@NonNull String address, @NonNull JSONObject o)
    {
      this.address = address;
      String n = o.optString("alias", "");
      if (n.isEmpty())
        n = o.optString("name", "");
      name = n.isEmpty() ? "Phone" : n;
      app = o.optString("app", "");
      lastSeen = o.optLong("seen", 0);
    }
  }

  @NonNull
  private JSONObject phones()
  {
    try
    {
      return new JSONObject(mPrefs.getString(KEY_PHONES, "{}"));
    }
    catch (JSONException e)
    {
      return new JSONObject();
    }
  }

  @NonNull
  private JSONObject phone(@NonNull JSONObject all, @NonNull String address)
  {
    JSONObject o = all.optJSONObject(address);
    if (o == null)
    {
      o = new JSONObject();
      try
      {
        all.put(address, o);
      }
      catch (JSONException ignored)
      {
      }
    }
    return o;
  }

  /// Sets one field of a stored phone; an empty string removes it.
  private void putPhone(@NonNull String address, @NonNull String field, @Nullable Object value)
  {
    JSONObject all = phones();
    try
    {
      JSONObject o = phone(all, address);
      if (value == null || "".equals(value))
        o.remove(field);
      else
        o.put(field, value);
    }
    catch (JSONException ignored)
    {
    }
    mPrefs.edit().putString(KEY_PHONES, all.toString()).apply();
  }

  private void migratePhone()
  {
    String address = pairedAddress();
    if (address == null || mPrefs.contains(KEY_PHONES))
      return;
    JSONObject all = new JSONObject();
    try
    {
      all.put(address, new JSONObject()
                           .put("name", mPrefs.getString(KEY_NAME, ""))
                           .put("alias", mPrefs.getString(KEY_ALIAS, ""))
                           .put("app", mPrefs.getString(KEY_APP, ""))
                           .put("seen", mPrefs.getLong(KEY_LAST_SEEN, 0)));
    }
    catch (JSONException ignored)
    {
    }
    mPrefs.edit()
        .putString(KEY_PHONES, all.toString())
        .remove(KEY_NAME)
        .remove(KEY_ALIAS)
        .remove(KEY_APP)
        .remove(KEY_LAST_SEEN)
        .apply();
  }

  /// Paired phones, the one in use first, then the most recently seen.
  @NonNull
  public List<Phone> getPhones()
  {
    JSONObject all = phones();
    List<Phone> list = new ArrayList<>();
    for (Iterator<String> it = all.keys(); it.hasNext();)
    {
      String address = it.next();
      JSONObject o = all.optJSONObject(address);
      if (o != null)
        list.add(new Phone(address, o));
    }
    String inUse = pairedAddress();
    list.sort((a, b) -> {
      boolean ua = a.address.equals(inUse);
      boolean ub = b.address.equals(inUse);
      if (ua != ub)
        return ua ? -1 : 1;
      return Long.compare(b.lastSeen, a.lastSeen);
    });
    return list;
  }

  @Nullable
  public Phone getPhone(@NonNull String address)
  {
    JSONObject o = phones().optJSONObject(address);
    return o == null ? null : new Phone(address, o);
  }

  @Nullable
  public String getPhoneInUse()
  {
    return pairedAddress();
  }

  /// Switches to another paired phone: drops the current link and waits for that phone only.
  public void usePhone(@NonNull String address)
  {
    if (address.equals(pairedAddress()) || getPhone(address) == null)
      return;
    dropPhoneInUse();
    mPrefs.edit().putString(KEY_ADDRESS, address).apply();
    Log.i(TAG, "Switched phone");
    updateAdvertising();
    changed();
  }

  private void dropPhoneInUse()
  {
    String address = pairedAddress();
    if (address != null)
    {
      Peer peer = mPeers.get(address);
      if (peer != null)
        disconnect(peer);
    }
    mPhone = null;
    mPhoneBattery = -1;
    mPhoneSignal = -1;
    mPhoneNet = "";
    mSeenSaved = 0;
  }

  @NonNull
  public static synchronized MotoLinkServer get(@NonNull Context context)
  {
    if (sInstance == null)
      sInstance = new MotoLinkServer(context);
    return sInstance;
  }

  public void setListener(@Nullable Listener listener)
  {
    mListener = listener;
  }

  /// The last ring stopped right away because Find phone is off in RYDNEX LINK.
  public boolean wasFindRefused()
  {
    return mFindRefused;
  }

  public boolean isFinding()
  {
    return mFinding;
  }

  /// Asks the phone to dismiss these forwarded notifications (Clear all).
  public void clearPhoneNotifs(@NonNull java.util.List<String> ids)
  {
    Peer phone = mPhone;
    if (phone != null && !mVersionMismatch && !ids.isEmpty())
      send(phone, Messages.notifClear(ids));
  }

  /// Starts or stops ringing the phone; false when it isn't linked.
  public boolean setFindPhone(boolean ring)
  {
    Peer phone = mPhone;
    if (phone == null || mVersionMismatch)
    {
      mFinding = false;
      return !ring;
    }
    mFinding = ring;
    if (ring)
      mFindStart = android.os.SystemClock.elapsedRealtime();
    send(phone, Messages.find(ring));
    changed();
    return true;
  }

  /// Keeps the newer of this and the stored forecast; the phone and the head unit itself both fetch one.
  public void putWeather(@NonNull Messages.Weather weather)
  {
    Messages.Weather stored = getWeather();
    if (stored != null && stored.time > weather.time)
      return;
    mPrefs.edit().putString(KEY_WEATHER, Messages.weather(weather).text()).apply();
    if (mPhoneListener != null)
      mPhoneListener.onPhoneWeather(weather);
  }

  /// The newest forecast, from the phone or the head unit, kept across restarts; null when there is none. Callers
  /// judge its age.
  @Nullable
  public Messages.Weather getWeather()
  {
    String json = mPrefs.getString(KEY_WEATHER, null);
    if (json == null)
      return null;
    try
    {
      return Messages.parseWeather(json);
    }
    catch (ProtocolException e)
    {
      return null;
    }
  }

  public void setPhoneListener(@Nullable PhoneListener listener)
  {
    mPhoneListener = listener;
    Messages.Place place = mPendingPlace;
    if (listener != null && place != null)
    {
      mPendingPlace = null;
      listener.onPhonePlace(place);
    }
    id.moto.link.protocol.Gpx.Trip trip = mPendingTrip;
    MotoTripPlans.Plan plan = mPendingPlan;
    if (listener != null && trip != null && plan != null)
    {
      mPendingTrip = null;
      mPendingPlan = null;
      listener.onPhoneTrip(trip, plan);
    }
  }

  /// The cached app icon, or null; a missing one is requested from the phone and announced via
  /// {@link PhoneListener#onPhoneIcon}.
  @Nullable
  public Bitmap getIcon(@NonNull String hash)
  {
    if (hash.isEmpty())
      return null;
    Bitmap b = mIcons.get(hash);
    Peer phone = mPhone;
    if (b == null && phone != null && !mVersionMismatch && Messages.isIconHash(hash) && mRequestedIcons.add(hash))
      send(phone, Messages.iconRequest(hash));
    return b;
  }

  public void start()
  {
    if (mStarted)
      return;
    if (!hasPermissions())
    {
      Log.w(TAG, "Missing Bluetooth permissions");
      return;
    }
    mStarted = true;
    mHidLink.start();
    mHandler.postDelayed(mBikePosTick, BIKE_POS_MS);
    ContextCompat.registerReceiver(mContext, mAdapterReceiver,
                                   new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                                   ContextCompat.RECEIVER_NOT_EXPORTED);
    Intent battery = ContextCompat.registerReceiver(mContext, mBatteryReceiver,
                                                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                                                    ContextCompat.RECEIVER_NOT_EXPORTED);
    if (battery != null)
      mBatteryReceiver.onReceive(mContext, battery);
    ContextCompat.registerReceiver(mContext, mBondReceiver, new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
                                   ContextCompat.RECEIVER_NOT_EXPORTED);
    open();
  }

  /// Phone link turned off in Settings.
  public void stop()
  {
    if (!mStarted)
      return;
    mStarted = false;
    mContext.unregisterReceiver(mAdapterReceiver);
    mContext.unregisterReceiver(mBatteryReceiver);
    mContext.unregisterReceiver(mBondReceiver);
    mHidLink.stop();
    mHandler.removeCallbacks(mBikePosTick);
    close();
  }

  public boolean isStarted()
  {
    return mStarted;
  }

  // ---- State for the Settings card ----

  public boolean isPaired()
  {
    return pairedAddress() != null;
  }

  public boolean isLinked()
  {
    return mPhone != null;
  }

  @Nullable
  private Phone phoneInUse()
  {
    String address = pairedAddress();
    return address == null ? null : getPhone(address);
  }

  @NonNull
  public String getPhoneName()
  {
    Phone p = phoneInUse();
    return p == null ? "Phone" : p.name;
  }

  /// A name the rider gives a phone on RYDNEX only; an empty alias goes back to the phone's own name.
  public void setPhoneAlias(@NonNull String address, @NonNull String alias)
  {
    if (getPhone(address) == null)
      return;
    putPhone(address, "alias", alias.trim());
    changed();
  }

  @NonNull
  public String getPhoneApp()
  {
    Phone p = phoneInUse();
    return p == null ? "" : p.app;
  }

  public int getPhoneBattery()
  {
    return mPhone == null ? -1 : mPhoneBattery;
  }

  public boolean isPhoneCharging()
  {
    return mPhoneCharging;
  }

  /// Mobile signal bars 0..4, or -1 when unknown (not linked, no SIM or an older LINK app).
  public int getPhoneSignal()
  {
    return mPhone == null ? -1 : mPhoneSignal;
  }

  /// "4G", "5G" and so on; empty when unknown.
  @NonNull
  public String getPhoneNet()
  {
    return mPhone == null ? "" : mPhoneNet;
  }

  /// Wall-clock time the current link came up, or 0.
  public long getLinkedSince()
  {
    return mPhone == null ? 0 : mLinkedSince;
  }

  /// Wall-clock time of the last message from the phone in use, or 0.
  public long getLastSeen()
  {
    Phone p = phoneInUse();
    return p == null ? 0 : p.lastSeen;
  }

  public boolean isVersionMismatch()
  {
    return mPhone != null && mVersionMismatch;
  }

  public int getPhoneVersion()
  {
    return mPhoneVersion;
  }

  public boolean isPairing()
  {
    return pairingRemainingMs() > 0;
  }

  public long pairingRemainingMs()
  {
    return Math.max(0, mPairingUntil - SystemClock.elapsedRealtime());
  }

  @NonNull
  public String getPairingPin()
  {
    return mPairingPin;
  }

  /// Name of the last phone that sent a wrong PIN in this pairing window, or null.
  @Nullable
  public String getWrongPinPhone()
  {
    return mWrongPinPhone;
  }

  /// Name of the phone Android is bonding with right now while pairing is open, or null.
  @Nullable
  public String getBondingPhone()
  {
    return mBondingPhone;
  }

  /// Time left to accept Android's pairing prompt before Bluetooth gives up.
  public long bondingRemainingMs()
  {
    return Math.max(0, mBondingSince + BOND_PROMPT_MS - SystemClock.elapsedRealtime());
  }

  @Nullable
  private BluetoothAdapter adapter()
  {
    BluetoothManager manager = (BluetoothManager) mContext.getSystemService(Context.BLUETOOTH_SERVICE);
    return manager == null ? null : manager.getAdapter();
  }

  private boolean canScan()
  {
    return ContextCompat.checkSelfPermission(mContext, Manifest.permission.BLUETOOTH_SCAN)
 == PackageManager.PERMISSION_GRANTED;
  }

  /// Name of a phone that tried to pair with a LINK app too old to send a PIN, or null.
  @Nullable
  public String getOldLinkPhone()
  {
    return mOldLinkPhone;
  }

  public int pinTriesLeft()
  {
    return PIN_TRIES - mWrongPins;
  }

  /// The last pairing window closed after {@link #PIN_TRIES} wrong PINs.
  public boolean wasClosedByWrongPins()
  {
    return mClosedByWrongPins;
  }

  /// Hides the "pairing closed" notice once the rider has left Settings.
  public void clearPairingNotice()
  {
    mClosedByWrongPins = false;
  }

  public boolean isAdvertising()
  {
    return mAdvertising;
  }

  // ---- Pairing ----

  /// Lets one new phone pair during the next two minutes. The first bonded phone that says hello joins the list
  /// and becomes the phone in use.
  public void openPairing()
  {
    start();
    mPairingPin = String.format(Locale.ROOT, "%04d", new SecureRandom().nextInt(10_000));
    mWrongPins = 0;
    mWrongPinPhone = null;
    mOldLinkPhone = null;
    mBondingPhone = null;
    mClosedByWrongPins = false;
    mPairingUntil = SystemClock.elapsedRealtime() + PAIRING_WINDOW_MS;
    mHandler.removeCallbacks(mPairingScan);
    mPairingScan.run();
    mHandler.removeCallbacks(mPairingTimeout);
    mHandler.postDelayed(mPairingTimeout, PAIRING_WINDOW_MS);
    Log.i(TAG, "Pairing window open");
    restartAdvertising();
    changed();
  }

  public void closePairing()
  {
    mClosedByWrongPins = false;
    if (mPairingUntil == 0)
      return;
    mPairingUntil = 0;
    mBondingPhone = null;
    mHandler.removeCallbacks(mPairingTimeout);
    mHandler.removeCallbacks(mPairingScan);
    BluetoothAdapter adapter = adapter();
    if (adapter != null && canScan())
      adapter.cancelDiscovery();
    Log.i(TAG, "Pairing window closed");
    restartAdvertising();
    changed();
  }

  /// Drops a stored phone. Its bond stays in Android, which is harmless: the phone is refused until it pairs again.
  /// Forgetting the phone in use leaves none in use until the rider picks one.
  public void forgetPhone(@NonNull String address)
  {
    JSONObject all = phones();
    all.remove(address);
    SharedPreferences.Editor e = mPrefs.edit().putString(KEY_PHONES, all.toString());
    if (address.equals(pairedAddress()))
    {
      // Our own disconnect doesn't drop the link while the phone holds it, so ask the phone to let go.
      Peer peer = mPeers.get(address);
      if (peer != null)
        send(peer, Messages.forgotten());
      dropPhoneInUse();
      e.remove(KEY_ADDRESS);
    }
    e.apply();
    Log.i(TAG, "Phone forgotten");
    updateAdvertising();
    changed();
  }

  // ---- Server lifecycle ----

  private boolean hasPermissions()
  {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
      return true;
    return ContextCompat.checkSelfPermission(mContext, Manifest.permission.BLUETOOTH_CONNECT)
            == PackageManager.PERMISSION_GRANTED
        && ContextCompat.checkSelfPermission(mContext, Manifest.permission.BLUETOOTH_ADVERTISE)
               == PackageManager.PERMISSION_GRANTED;
  }

  private void open()
  {
    if (mServer != null || !mStarted)
      return;
    BluetoothManager manager = (BluetoothManager) mContext.getSystemService(Context.BLUETOOTH_SERVICE);
    BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
    if (adapter == null || !adapter.isEnabled())
      return;
    try
    {
      mServer = manager.openGattServer(mContext, mCallback);
      if (mServer == null)
        return;
      mAdvertiser = adapter.getBluetoothLeAdvertiser();
      mPendingServices.clear();
      mPendingServices.add(buildService());
      addNextService();
    }
    catch (RuntimeException e)
    {
      Log.w(TAG, "Unable to open GATT server", e);
      close();
    }
  }

  @NonNull
  private BluetoothGattService buildService()
  {
    BluetoothGattService service = new BluetoothGattService(Protocol.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY);
    // MITM-protected encryption: pairing uses numeric comparison, and nothing is readable before bonding.
    mToPhone = new BluetoothGattCharacteristic(Protocol.TO_PHONE, BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                                               BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED_MITM);
    mToPhone.addDescriptor(new BluetoothGattDescriptor(Protocol.CCCD,
                                                       BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED_MITM
                                                           | BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED_MITM));
    BluetoothGattCharacteristic toHead =
        new BluetoothGattCharacteristic(Protocol.TO_HEAD, BluetoothGattCharacteristic.PROPERTY_WRITE,
                                        BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED_MITM);
    service.addCharacteristic(mToPhone);
    service.addCharacteristic(toHead);
    return service;
  }

  // Services go in one at a time: addService fails while the previous one is still being added.
  private void addNextService()
  {
    BluetoothGattServer server = mServer;
    BluetoothGattService next = mPendingServices.peek();
    if (server == null || next == null)
      return;
    if (!server.addService(next))
    {
      Log.w(TAG, "addService refused");
      close();
    }
  }

  private void onServiceAddedMain(int status, @NonNull BluetoothGattService service)
  {
    if (mServer == null)
      return;
    if (status != BluetoothGatt.GATT_SUCCESS)
    {
      Log.w(TAG, "Service " + service.getUuid() + " not added: " + status);
      close();
      return;
    }
    mPendingServices.poll();
    if (!mPendingServices.isEmpty())
    {
      addNextService();
      return;
    }
    mReady = true;
    Log.i(TAG, "GATT server ready");
    updateAdvertising();
  }

  private void close()
  {
    mHandler.removeCallbacksAndMessages(null);
    if (mPairingUntil > 0)
      mHandler.postDelayed(mPairingTimeout, pairingRemainingMs());
    stopAdvertising();
    BluetoothGattServer server = mServer;
    if (server != null)
    {
      try
      {
        for (Peer peer : mPeers.values())
          server.cancelConnection(peer.device);
        server.clearServices();
        server.close();
      }
      catch (RuntimeException e)
      {
        Log.w(TAG, "close failed", e);
      }
    }
    mServer = null;
    mToPhone = null;
    mReady = false;
    mPendingServices.clear();
    mPeers.clear();
    mQueue.clear();
    mInFlight = null;
    boolean wasLinked = mPhone != null;
    mPhone = null;
    if (wasLinked)
      changed();
  }

  // ---- Advertising: only while a phone may connect ----

  private boolean shouldAdvertise()
  {
    if (!mReady || mServer == null)
      return false;
    if (isPairing())
      return true;
    String address = pairedAddress();
    return address != null && !mPeers.containsKey(address);
  }

  private void updateAdvertising()
  {
    if (shouldAdvertise())
      startAdvertising();
    else
      stopAdvertising();
  }

  private void restartAdvertising()
  {
    if (mAdvertising && mAdvertisingFast != isPairing())
      stopAdvertising();
    updateAdvertising();
  }

  private void startAdvertising()
  {
    if (mAdvertising || mAdvertiser == null)
      return;
    mAdvertisingFast = isPairing();
    AdvertiseSettings settings =
        new AdvertiseSettings.Builder()
            .setAdvertiseMode(mAdvertisingFast ? AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY
                                               : AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .build();
    // The 128-bit UUID goes into the advertisement itself so passive scans (CDM presence) see it.
    AdvertiseData data = new AdvertiseData.Builder().addServiceUuid(new ParcelUuid(Protocol.SERVICE)).build();
    AdvertiseData scan = new AdvertiseData.Builder().setIncludeDeviceName(mAdvertiseName).build();
    try
    {
      mAdvertiser.startAdvertising(settings, data, scan, mAdvertiseCallback);
      mAdvertising = true;
    }
    catch (RuntimeException e)
    {
      Log.w(TAG, "startAdvertising failed", e);
    }
  }

  private void stopAdvertising()
  {
    if (!mAdvertising || mAdvertiser == null)
      return;
    try
    {
      mAdvertiser.stopAdvertising(mAdvertiseCallback);
    }
    catch (RuntimeException ignored)
    {
    }
    mAdvertising = false;
  }

  // ---- Connections ----

  @NonNull
  private static String key(@NonNull BluetoothDevice device)
  {
    return device.getAddress().toUpperCase(Locale.ROOT);
  }

  @Nullable
  private String pairedAddress()
  {
    return mPrefs.getString(KEY_ADDRESS, null);
  }

  private boolean isPairedPhone(@NonNull BluetoothDevice device)
  {
    return key(device).equals(pairedAddress());
  }

  /// Moto Link attributes are open to the paired phone, and to any bonded phone while pairing. Other LE links
  /// are ignored rather than dropped: they can be the rider's other accessories, such as an intercom button.
  private boolean isAllowed(@NonNull BluetoothDevice device)
  {
    return isPairedPhone(device) || isPairing();
  }

  private void onConnected(@NonNull BluetoothDevice device)
  {
    String key = key(device);
    if (!mPeers.containsKey(key))
      mPeers.put(key, new Peer(device));
    Log.i(TAG, "Connected " + (isPairedPhone(device) ? "paired phone" : "other device"));
    updateAdvertising();
  }

  private void onDisconnected(@NonNull BluetoothDevice device, int status)
  {
    Peer peer = mPeers.remove(key(device));
    if (peer == null)
      return;
    Log.i(TAG, "Disconnected, status " + status);
    dropPackets(peer);
    if (mPhone == peer)
    {
      mPhone = null;
      mPhoneBattery = -1;
      mPhoneSignal = -1;
      mPhoneNet = "";
      // The phone keeps ringing until it times out; nothing to wait for here.
      if (mFinding)
      {
        mFinding = false;
        if (mPhoneListener != null)
          mPhoneListener.onPhoneFindStopped();
      }
      mSeenSaved = 0;
      markSeen();
      changed();
    }
    updateAdvertising();
  }

  private void disconnect(@NonNull Peer peer)
  {
    BluetoothGattServer server = mServer;
    if (server == null)
      return;
    try
    {
      server.cancelConnection(peer.device);
    }
    catch (RuntimeException e)
    {
      Log.w(TAG, "cancelConnection failed", e);
    }
  }

  private void respond(@NonNull BluetoothDevice device, int requestId, int status, int offset, @Nullable byte[] value)
  {
    BluetoothGattServer server = mServer;
    if (server == null)
      return;
    try
    {
      server.sendResponse(device, requestId, status, offset, value);
    }
    catch (RuntimeException e)
    {
      Log.w(TAG, "sendResponse failed", e);
    }
  }

  private void onWrite(@NonNull BluetoothDevice device, int requestId, @NonNull BluetoothGattCharacteristic c,
                       boolean prepared, boolean responseNeeded, int offset, @NonNull byte[] value)
  {
    Peer peer = mPeers.get(key(device));
    int status = BluetoothGatt.GATT_SUCCESS;
    if (!Protocol.TO_HEAD.equals(c.getUuid()))
      status = BluetoothGatt.GATT_WRITE_NOT_PERMITTED;
    else if (prepared || offset != 0)
      status = BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED;
    else if (peer == null || !isAllowed(device))
      status = BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION;
    if (responseNeeded)
      respond(device, requestId, status, offset, null);
    if (status != BluetoothGatt.GATT_SUCCESS)
    {
      Log.w(TAG, "Write rejected: " + status);
      return;
    }
    Message m = peer.in.feed(value);
    if (m != null)
      onMessage(peer, m);
  }

  private void onDescriptorWrite(@NonNull BluetoothDevice device, int requestId, @NonNull BluetoothGattDescriptor d,
                                 boolean prepared, boolean responseNeeded, int offset, @NonNull byte[] value)
  {
    Peer peer = mPeers.get(key(device));
    int status = BluetoothGatt.GATT_SUCCESS;
    if (!Protocol.CCCD.equals(d.getUuid()))
      status = BluetoothGatt.GATT_WRITE_NOT_PERMITTED;
    else if (prepared || offset != 0 || value.length != 2)
      status = BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED;
    else if (peer == null || !isAllowed(device))
      status = BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION;
    if (responseNeeded)
      respond(device, requestId, status, offset, status == BluetoothGatt.GATT_SUCCESS ? value : null);
    if (status != BluetoothGatt.GATT_SUCCESS)
      return;
    peer.subscribed = (value[0] & 0x01) != 0;
    Log.i(TAG, "Notifications " + (peer.subscribed ? "on" : "off"));
  }

  // ---- Messages ----

  private void onMessage(@NonNull Peer peer, @NonNull Message m)
  {
    try
    {
      if (m.type == Protocol.HELLO)
      {
        onHello(peer, Messages.parseHello(m));
        return;
      }
      if (peer != mPhone || mVersionMismatch)
        return;
      markSeen();
      switch (m.type)
      {
      case Protocol.PING: send(peer, Messages.pong(Messages.parseTime(m))); break;
      case Protocol.PONG: break;
      case Protocol.BATTERY:
        Messages.Battery b = Messages.parseBattery(m);
        mPhoneBattery = b.level;
        mPhoneCharging = b.charging;
        mPhoneSignal = b.signal;
        mPhoneNet = b.net;
        changed();
        break;
      case Protocol.NOTIF:
        Messages.Notif n = Messages.parseNotif(m);
        if (mPhoneListener != null)
          mPhoneListener.onPhoneNotification(n);
        break;
      case Protocol.NOTIF_REMOVED:
        String id = Messages.parseNotifRemoved(m);
        if (mPhoneListener != null)
          mPhoneListener.onPhoneNotificationRemoved(id);
        break;
      case Protocol.CALL:
        Messages.Call call = Messages.parseCall(m);
        if (mPhoneListener != null)
          mPhoneListener.onPhoneCall(call);
        break;
      case Protocol.FIND_STATE:
        if (!Messages.parseRing(m) && mFinding)
        {
          mFinding = false;
          // LINK 1.4+ answers at once when Find phone is switched off there.
          mFindRefused = android.os.SystemClock.elapsedRealtime() - mFindStart < 3000L;
          if (mPhoneListener != null)
            mPhoneListener.onPhoneFindStopped();
          changed();
        }
        break;
      case Protocol.WEATHER:
        putWeather(Messages.parseWeather(m));
        break;
      case Protocol.PLACE:
        Messages.Place place = Messages.parsePlace(m);
        send(peer, Messages.placeAck(place.id));
        if (mPlaceIds.contains(place.id))
          break;
        mPlaceIds.addLast(place.id);
        if (mPlaceIds.size() > 32)
          mPlaceIds.removeFirst();
        if (mPhoneListener != null)
          mPhoneListener.onPhonePlace(place);
        else
          mPendingPlace = place;
        break;
      case Protocol.TRIP:
        Messages.Trip trip = Messages.parseTrip(m);
        send(peer, Messages.tripAck(trip.id));
        // Shares the place id list: an ack lost with the link makes the phone send the trip again.
        if (mPlaceIds.contains(trip.id))
          break;
        mPlaceIds.addLast(trip.id);
        if (mPlaceIds.size() > 32)
          mPlaceIds.removeFirst();
        // Saved now: the phone counts it as delivered, and the home screen may be away (menu, settings) or never
        // come back before the app stops.
        id.moto.link.protocol.Gpx.Trip gpx = MotoGpxImport.fromMessage(trip);
        MotoTripPlans.Plan saved = MotoGpxImport.save(mContext, gpx);
        if (mPhoneListener != null)
          mPhoneListener.onPhoneTrip(gpx, saved);
        else
        {
          mPendingTrip = gpx;
          mPendingPlan = saved;
        }
        break;
      case Protocol.TRIPS_REQ:
        sendRides(peer, Rides.parseTripsReq(m));
        break;
      case Protocol.TRIP_REQ:
        mCancelledRide = 0;
        sendRide(peer, Rides.parseTripReq(m));
        break;
      case Protocol.TRIP_CANCEL:
        mCancelledRide = Rides.parseTripCancel(m);
        break;
      case Protocol.ICON:
        Messages.Icon icon = Messages.parseIcon(m);
        if (mIcons.put(icon.hash, icon.png) && mPhoneListener != null)
          mPhoneListener.onPhoneIcon(icon.hash);
        break;
      default: Log.i(TAG, "Ignoring " + m);
      }
    }
    catch (ProtocolException e)
    {
      Log.w(TAG, "Bad " + m + ": " + e.getMessage());
    }
  }

  /// LINK sends the pairing PIN from 1.6 on.
  static boolean sendsPin(@NonNull String app)
  {
    String[] v = app.split("\\.");
    try
    {
      int major = Integer.parseInt(v[0]);
      return major > 1 || (major == 1 && v.length > 1 && Integer.parseInt(v[1]) >= 6);
    }
    catch (NumberFormatException e)
    {
      return false;
    }
  }

  private void onHello(@NonNull Peer peer, @NonNull Messages.Hello hello)
  {
    BluetoothDevice device = peer.device;
    if (!isPairedPhone(device))
    {
      // Writes need an encrypted (bonded) link and isAllowed() let this one through, so pairing is open.
      if (!isPairing() || device.getBondState() != BluetoothDevice.BOND_BONDED)
      {
        disconnect(peer);
        return;
      }
      if (hello.pin.isEmpty())
      {
        // Not a wrong guess: LINK older than 1.6 can't send a PIN, a newer one is a forgotten phone reconnecting.
        if (!sendsPin(hello.app))
          mOldLinkPhone = hello.name.isEmpty() ? "A phone" : hello.name;
        send(peer, Messages.pairRefused(pinTriesLeft()));
        mHandler.postDelayed(() -> disconnect(peer), 1000);
        changed();
        return;
      }
      if (!hello.pin.equals(mPairingPin))
      {
        onWrongPin(peer, hello.name);
        return;
      }
      dropPhoneInUse();
      mPrefs.edit().putString(KEY_ADDRESS, key(device)).apply();
      Log.i(TAG, "Paired a new phone");
      closePairing();
    }
    putPhone(key(device), "name", hello.name);
    putPhone(key(device), "app", hello.app);
    boolean fresh = mPhone != peer;
    mPhone = peer;
    mPhoneVersion = hello.version;
    mVersionMismatch = !Protocol.isCompatible(hello.version);
    if (fresh)
    {
      mLinkedSince = System.currentTimeMillis();
      mRequestedIcons.clear();
    }
    markSeen();
    Log.i(TAG, "Hello from phone, protocol " + hello.version + ", app " + hello.app);
    send(peer, Messages.hello(BuildConfig.MOTO_VERSION, HEAD_UNIT_NAME));
    if (!mVersionMismatch)
    {
      mSentBatteryLevel = -1;
      sendBatteryIfChanged();
    }
    updateAdvertising();
    changed();
  }

  private void sendBatteryIfChanged()
  {
    Peer phone = mPhone;
    if (phone == null || mVersionMismatch || mBatteryLevel < 0)
      return;
    if (mBatteryLevel == mSentBatteryLevel && mBatteryCharging == mSentBatteryCharging)
      return;
    mSentBatteryLevel = mBatteryLevel;
    mSentBatteryCharging = mBatteryCharging;
    send(phone, Messages.battery(mBatteryLevel, mBatteryCharging));
  }

  private void markSeen()
  {
    // Every message marks the phone seen; a minute's precision is enough for "Last seen".
    long now = System.currentTimeMillis();
    String address = pairedAddress();
    if (address == null || now - mSeenSaved < 60_000L)
      return;
    mSeenSaved = now;
    putPhone(address, "seen", now);
  }

  private void onWrongPin(@NonNull Peer peer, @NonNull String phone)
  {
    ++mWrongPins;
    mWrongPinPhone = phone.isEmpty() ? "A phone" : phone;
    Log.w(TAG, "Wrong pairing PIN, " + pinTriesLeft() + " tries left");
    send(peer, Messages.pairRefused(pinTriesLeft()));
    // Give the refusal time to reach the phone before the link drops.
    mHandler.postDelayed(() -> disconnect(peer), 1000);
    if (pinTriesLeft() <= 0)
    {
      closePairing();
      mClosedByWrongPins = true;
    }
    changed();
  }

  private void changed()
  {
    Listener l = mListener;
    if (l != null)
      l.onPhoneLinkChanged();
    PhoneListener p = mPhoneListener;
    if (p != null)
      p.onPhoneLinkChanged();
  }

  // ---- Notify queue: one notification in flight, gated on onNotificationSent ----

  /// Ride history is read and encoded off the main thread: a ride has thousands of points.
  private void sendRides(@NonNull Peer peer, int limit)
  {
    mRidesExecutor.execute(() -> {
      Message list = MotoRides.list(mContext, limit);
      mHandler.post(() -> {
        if (peer == mPhone)
          send(peer, list);
      });
    });
  }

  private void sendRide(@NonNull Peer peer, long id)
  {
    mRidesExecutor.execute(() -> {
      List<Message> parts = MotoRides.ride(mContext, id);
      mHandler.post(() -> {
        if (peer != mPhone || mCancelledRide == id)
          return;
        if (parts == null)
        {
          send(peer, Rides.tripErr(new Rides.TripErr(id, Rides.ERR_GONE)));
          return;
        }
        for (Message part : parts)
          send(peer, part);
      });
    });
  }

  /// Where the bike is, to the paired phone: every minute while the head unit is powered and has a fresh fix.
  private void sendBikePos(boolean parked)
  {
    Peer phone = mPhone;
    if (phone == null || mVersionMismatch || mBikeParked && !parked)
      return;
    android.location.Location loc = MwmApplication.from(mContext).getLocationHelper().getSavedLocation();
    if (loc == null || !parked && (!mBatteryCharging || System.currentTimeMillis() - loc.getTime() > 120_000))
      return;
    send(phone, Rides.bikePos(new Rides.BikePos(loc.getLatitude(), loc.getLongitude(),
                                                loc.hasAccuracy() ? Math.round(loc.getAccuracy()) : -1, loc.getTime(),
                                                parked)));
  }

  /// Ignition off: the last position before the link goes away.
  public void sendBikeParked()
  {
    sendBikePos(true);
    mBikeParked = true;
  }

  /// Manual parked toggle from the map (no-root build): the user tap is the parked signal,
  /// so no inference from stillness, charging or timers is involved.
  public void setBikeParkedManually(boolean parked)
  {
    if (parked)
      sendBikeParked();
    else
      mBikeParked = false;
  }

  public boolean isBikeParked()
  {
    return mBikeParked;
  }

  private void send(@NonNull Peer peer, @NonNull Message m)
  {
    if (!peer.subscribed)
    {
      Log.w(TAG, "Not subscribed, dropping " + m);
      return;
    }
    for (byte[] p : peer.out.encode(m, Protocol.packetSize(peer.mtu)))
      mQueue.add(new Packet(peer, p));
    pump();
  }

  private void pump()
  {
    if (mInFlight != null)
      return;
    BluetoothGattServer server = mServer;
    BluetoothGattCharacteristic toPhone = mToPhone;
    if (server == null || toPhone == null)
    {
      mQueue.clear();
      return;
    }
    Packet p = mQueue.poll();
    if (p == null)
      return;
    if (mPeers.get(key(p.peer.device)) != p.peer)
    {
      pump();
      return;
    }
    int result;
    try
    {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        result = server.notifyCharacteristicChanged(p.peer.device, toPhone, false, p.value);
      else
      {
        toPhone.setValue(p.value);
        result = server.notifyCharacteristicChanged(p.peer.device, toPhone, false) ? BluetoothGatt.GATT_SUCCESS
                                                                                   : BluetoothGatt.GATT_FAILURE;
      }
    }
    catch (RuntimeException e)
    {
      Log.w(TAG, "notify failed", e);
      result = BluetoothGatt.GATT_FAILURE;
    }
    if (result == BluetoothGatt.GATT_SUCCESS)
    {
      mInFlight = p;
      mHandler.postDelayed(mNotifyTimeout, NOTIFY_TIMEOUT_MS);
      return;
    }
    if (++p.retries <= NOTIFY_RETRIES)
    {
      mQueue.addFirst(p);
      mHandler.postDelayed(this::pump, NOTIFY_RETRY_MS);
      return;
    }
    Log.w(TAG, "notify keeps failing (" + result + "), dropping the link");
    dropPackets(p.peer);
    disconnect(p.peer);
    pump();
  }

  private void onSent(@NonNull BluetoothDevice device, int status)
  {
    Packet p = mInFlight;
    if (p == null || !key(p.peer.device).equals(key(device)))
      return;
    if (status != BluetoothGatt.GATT_SUCCESS)
      Log.w(TAG, "notification sent with status " + status);
    mInFlight = null;
    mHandler.removeCallbacks(mNotifyTimeout);
    pump();
  }

  private void onNotifyTimeout()
  {
    Packet p = mInFlight;
    if (p == null)
      return;
    Log.w(TAG, "No onNotificationSent in 30 s, dropping the link");
    mInFlight = null;
    dropPackets(p.peer);
    disconnect(p.peer);
    pump();
  }

  // onNotificationSent never arrives for a notification that was in flight when the link dropped.
  private void dropPackets(@NonNull Peer peer)
  {
    for (Iterator<Packet> it = mQueue.iterator(); it.hasNext();)
      if (it.next().peer == peer)
        it.remove();
    if (mInFlight != null && mInFlight.peer == peer)
    {
      mInFlight = null;
      mHandler.removeCallbacks(mNotifyTimeout);
      mHandler.post(this::pump);
    }
    peer.in.reset();
  }

  @NonNull
  List<String> debugPeers()
  {
    List<String> out = new ArrayList<>();
    for (Peer p : mPeers.values())
      out.add((isPairedPhone(p.device) ? "phone" : "other") + " mtu " + p.mtu + (p.subscribed ? " subscribed" : ""));
    return out;
  }
}
