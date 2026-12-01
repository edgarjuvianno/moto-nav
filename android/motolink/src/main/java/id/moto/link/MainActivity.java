package id.moto.link;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.companion.AssociationInfo;
import android.companion.AssociationRequest;
import android.companion.BluetoothLeDeviceFilter;
import android.companion.CompanionDeviceManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.Parcelable;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import id.moto.link.protocol.Protocol;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/// Status and setup: permissions, pairing with Moto Nav (CompanionDeviceManager + bonding) and the battery
/// exemption.
@SuppressLint("MissingPermission")
public final class MainActivity extends Activity implements LinkState.Listener
{
  private static final String TAG = "MotoLink";
  private static final int REQ_NEARBY = 1;
  private static final int REQ_NOTIFICATIONS = 2;
  private static final int REQ_ASSOCIATE = 3;
  private static final long BOND_TIMEOUT_MS = 60_000L;

  private final Handler mHandler = new Handler(Looper.getMainLooper());
  private LinkState mState;
  private CompanionDeviceManager mCdm;

  private boolean mDark;
  private int mBg, mCard, mText, mDim, mAccent, mOk;

  private TextView mStatusLabel;
  private TextView mStatusTitle;
  private TextView mStatusDetail;
  private TextView mConnectNow;
  private TextView mNotifsDetail;
  private LinearLayout mSteps;
  /// Progress or error of the pairing flow, shown under the Pair step; null when idle.
  private String mPairingNote;

  private AssociationInfo mNewAssociation;
  private BluetoothDevice mBonding;
  private final Runnable mBondTimeout = () -> pairingFailed("Pairing timed out. Is RYDNEX in pairing mode?");
  private final Runnable mTick = new Runnable() {
    @Override
    public void run()
    {
      render();
      mHandler.postDelayed(this, 30_000L);
    }
  };

  private final BroadcastReceiver mBondReceiver = new BroadcastReceiver() {
    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context context, Intent intent)
    {
      BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
      BluetoothDevice bonding = mBonding;
      if (device == null || bonding == null || !device.getAddress().equalsIgnoreCase(bonding.getAddress()))
        return;
      int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
      int previous = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR);
      if (state == BluetoothDevice.BOND_BONDED)
        onBonded(bonding);
      else if (state == BluetoothDevice.BOND_NONE && previous == BluetoothDevice.BOND_BONDING)
        pairingFailed("Pairing was cancelled or the codes didn't match. Try again.");
    }
  };

  private int dp(int v)
  {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
  }

  @Override
  protected void onCreate(Bundle savedInstanceState)
  {
    super.onCreate(savedInstanceState);
    mState = LinkState.get(this);
    mCdm = getSystemService(CompanionDeviceManager.class);
    mDark = getResources().getConfiguration().isNightModeActive();
    mBg = mDark ? 0xFF12161B : 0xFFEFF2F5;
    mCard = mDark ? 0xFF151A21 : 0xFFFFFFFF;
    mText = mDark ? 0xFFF2F4F7 : 0xFF0B0D10;
    mDim = mDark ? 0xFFB4BCC8 : 0xFF4A515B;
    mAccent = mDark ? 0xFFF01826 : 0xFFD8101C;
    mOk = mDark ? 0xFF3DDC84 : 0xFF00702A;

    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(mBg);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(16), dp(8), dp(16), dp(24));
    scroll.addView(root);
    scroll.setOnApplyWindowInsetsListener((v, insets) -> {
      Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
      v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
      return WindowInsets.CONSUMED;
    });

    TextView title = text("RYDNEX LINK", 30, true, mText);
    title.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    title.setPadding(dp(4), dp(8), 0, dp(8));
    root.addView(title);

    LinearLayout status = card();
    mStatusLabel = text("", 12, true, mAccent);
    mStatusLabel.setAllCaps(true);
    mStatusLabel.setLetterSpacing(0.08f);
    status.addView(mStatusLabel);
    mStatusTitle = text("", 24, true, mText);
    status.addView(mStatusTitle);
    mStatusDetail = text("", 14, false, mDim);
    status.addView(mStatusDetail);
    mConnectNow = button("Connect now", true, v -> LinkService.start(this, "manual"));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                                                 ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.topMargin = dp(10);
    status.addView(mConnectNow, lp);
    root.addView(status);

    LinearLayout notifs = card();
    LinearLayout notifsHead = new LinearLayout(this);
    notifsHead.setOrientation(LinearLayout.HORIZONTAL);
    notifsHead.setGravity(Gravity.CENTER_VERTICAL);
    TextView notifsLabel = text("Notifications", 12, true, mAccent);
    notifsLabel.setAllCaps(true);
    notifsLabel.setLetterSpacing(0.08f);
    notifsHead.addView(notifsLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    notifsHead.addView(text("›", 20, false, mDim));
    notifs.addView(notifsHead);
    mNotifsDetail = text("", 15, false, mText);
    notifs.addView(mNotifsDetail);
    notifs.setOnClickListener(v -> startActivity(new Intent(this, NotificationsActivity.class)));
    root.addView(notifs);

    TextView setup = text("Setup", 12, true, mAccent);
    setup.setAllCaps(true);
    setup.setLetterSpacing(0.08f);
    setup.setPadding(dp(4), dp(12), 0, dp(4));
    root.addView(setup);
    mSteps = card();
    root.addView(mSteps);
    TextView hint = text("Pairing starts on the bike: on RYDNEX open Settings → Phone link → Pair phone, then tap "
                             + "Pair here within two minutes.",
                         13, false, mDim);
    hint.setPadding(dp(4), dp(8), dp(4), 0);
    root.addView(hint);

    setContentView(scroll);
  }

  @Override
  protected void onResume()
  {
    super.onResume();
    mState.addListener(this);
    mHandler.post(mTick);
    if (mState.isPaired())
      LinkService.start(this, "app");
  }

  @Override
  protected void onPause()
  {
    super.onPause();
    mState.removeListener(this);
    mHandler.removeCallbacks(mTick);
  }

  @Override
  protected void onDestroy()
  {
    stopBonding();
    super.onDestroy();
  }

  @Override
  public void onLinkStateChanged()
  {
    render();
  }

  // ---- Rendering ----

  private void render()
  {
    SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
    String label;
    String title = mState.headName();
    StringBuilder detail = new StringBuilder();
    int labelColor = mAccent;
    switch (mState.status())
    {
    case NOT_PAIRED:
      label = "Not paired";
      title = "No head unit";
      detail.append("Finish the setup below.");
      break;
    case CONNECTED:
      label = "Connected";
      labelColor = mOk;
      int battery = mState.headBattery();
      if (battery >= 0)
        detail.append("Head unit ").append(battery).append('%').append(mState.headCharging() ? " charging" : "")
            .append(" · ");
      detail.append("since ").append(hm.format(new Date(mState.connectedSince())));
      if (!mState.headApp().isEmpty())
        detail.append("\nRYDNEX ").append(mState.headApp());
      break;
    case CONNECTING:
      label = "Connecting";
      detail.append(lastSeen(hm));
      break;
    case BLUETOOTH_OFF:
      label = "Bluetooth is off";
      detail.append("Turn Bluetooth on to link with RYDNEX.");
      break;
    case REPAIR_NEEDED:
      label = "Pair again";
      detail.append("RYDNEX doesn't accept this phone any more. Open pairing mode on RYDNEX, then tap Pair below.");
      break;
    case UPDATE_NEEDED:
      label = "Update needed";
      detail.append("RYDNEX speaks protocol v").append(mState.headVersion()).append(", this app v")
          .append(Protocol.VERSION).append(". Update the older one.");
      break;
    default:
      label = "Waiting";
      detail.append(lastSeen(hm)).append("\nConnects by itself when the bike is on.");
    }
    mStatusLabel.setText(label);
    mStatusLabel.setTextColor(labelColor);
    mStatusTitle.setText(title);
    mStatusDetail.setText(detail);
    LinkState.Status s = mState.status();
    mConnectNow.setVisibility(
        mState.isPaired() && (s == LinkState.Status.WAITING || s == LinkState.Status.BLUETOOTH_OFF) ? View.VISIBLE
                                                                                                     : View.GONE);
    NotifPrefs prefs = new NotifPrefs(this);
    int allowed = prefs.allowedCount();
    if (!NotifListener.isEnabled(this))
      mNotifsDetail.setText("Off · allow notification access below");
    else if (!prefs.enabled())
      mNotifsDetail.setText("Off");
    else if (allowed == 0)
      mNotifsDetail.setText("No apps switched on yet");
    else
    {
      SpannableStringBuilder sb = new SpannableStringBuilder();
      sb.append(String.valueOf(prefs.sentToday()), new StyleSpan(Typeface.BOLD), 0);
      int dimFrom = sb.length();
      sb.append(" sent today");
      sb.append(" · ").append(String.valueOf(allowed)).append(allowed == 1 ? " app on" : " apps on");
      sb.setSpan(new ForegroundColorSpan(mDim), dimFrom, sb.length(), 0);
      mNotifsDetail.setText(sb);
    }
    renderSteps();
  }

  private String lastSeen(SimpleDateFormat hm)
  {
    long seen = mState.lastSeen();
    if (seen == 0)
      return "Not seen yet.";
    long min = (System.currentTimeMillis() - seen) / 60_000L;
    String ago = min < 1 ? "just now" : min < 60 ? min + " min ago" : min < 2880 ? min / 60 + " h ago" : min / 1440 + " days ago";
    return "Last seen " + hm.format(new Date(seen)) + ", " + ago + ".";
  }

  private void renderSteps()
  {
    mSteps.removeAllViews();
    boolean nearby = LinkService.hasPermission(this);
    step(1, "Nearby devices", nearby ? "Allowed" : "To connect to RYDNEX", nearby, "Allow",
         v -> requestPermissions(new String[] {Manifest.permission.BLUETOOTH_CONNECT}, REQ_NEARBY));
    boolean paired = mState.isPaired() && mState.status() != LinkState.Status.REPAIR_NEEDED;
    String pairDesc = mPairingNote != null ? mPairingNote
                    : paired               ? "Paired with " + mState.headName()
                                           : "Confirm the same code on both screens";
    if (paired && mPairingNote == null)
      step(2, "Pair with RYDNEX", pairDesc, true, "Unpair", v -> unpair());
    else
      step(2, "Pair with RYDNEX", pairDesc, false, mBonding != null ? null : "Pair", v -> pair());
    boolean access = NotifListener.isEnabled(this);
    step(3, "Notification access",
         access ? "Allowed"
                : "To forward notifications and calls. If the switch is greyed out, open App info → ⋮ → Allow "
                      + "restricted settings first.",
         access, "Allow", v -> openListenerSettings());
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
    {
      boolean posted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
      step(4, "Notifications", posted ? "Allowed" : "Shows the link status while connected", posted, "Allow",
           v -> requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS));
    }
    PowerManager pm = getSystemService(PowerManager.class);
    boolean unrestricted = pm.isIgnoringBatteryOptimizations(getPackageName());
    step(5, "Run in background", unrestricted ? "Unrestricted" : "Keeps the link up with the screen off", unrestricted,
         "Allow", v -> requestBatteryExemption());
  }

  private void step(int n, String title, String desc, boolean done, String action, View.OnClickListener onClick)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(0, dp(8), 0, dp(8));
    TextView num = text(done ? "✓" : String.valueOf(n), 13, true, done ? 0xFFFFFFFF : mDim);
    num.setGravity(Gravity.CENTER);
    num.setBackground(rounded(done ? mOk : (mDark ? 0xFF1F252D : 0xFFDDE2E8), dp(13)));
    row.addView(num, new LinearLayout.LayoutParams(dp(26), dp(26)));
    LinearLayout texts = new LinearLayout(this);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.setPadding(dp(12), 0, dp(8), 0);
    texts.addView(text(title, 16, true, mText));
    TextView d = text(desc, 13, false, mDim);
    texts.addView(d);
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    if (action != null && (!done || action.equals("Unpair")))
      row.addView(button(action, !done, onClick));
    mSteps.addView(row);
  }

  // ---- Permissions ----

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults)
  {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
    if (!granted && !shouldShowRequestPermissionRationale(permissions.length > 0 ? permissions[0] : ""))
      startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    if (granted && requestCode == REQ_NEARBY && mState.isPaired())
      LinkService.start(this, "permission");
    render();
  }

  @SuppressLint("BatteryLife")
  private void openListenerSettings()
  {
    Intent detail = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                  new ComponentName(this, NotifListener.class).flattenToString());
    try
    {
      startActivity(detail);
    }
    catch (ActivityNotFoundException e)
    {
      startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }
  }

  private void requestBatteryExemption()
  {
    try
    {
      startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                               Uri.parse("package:" + getPackageName())));
    }
    catch (RuntimeException e)
    {
      startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }
  }

  // ---- Pairing: CompanionDeviceManager association, then bonding ----

  private BluetoothAdapter adapter()
  {
    BluetoothManager bm = getSystemService(BluetoothManager.class);
    return bm == null ? null : bm.getAdapter();
  }

  private void pair()
  {
    if (!LinkService.hasPermission(this))
    {
      requestPermissions(new String[] {Manifest.permission.BLUETOOTH_CONNECT}, REQ_NEARBY);
      return;
    }
    BluetoothAdapter adapter = adapter();
    if (adapter == null || !adapter.isEnabled())
    {
      setPairingNote("Turn Bluetooth on first.");
      startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
      return;
    }
    // Start from scratch so the chooser shows up again and no stale bond gets in the way.
    forget();
    setPairingNote("Looking for RYDNEX…");
    // Filter by our service UUID, not by address: the head unit's Bluetooth address rotates.
    ScanFilter scan = new ScanFilter.Builder().setServiceUuid(new ParcelUuid(Protocol.SERVICE)).build();
    AssociationRequest request = new AssociationRequest.Builder()
                                     .addDeviceFilter(new BluetoothLeDeviceFilter.Builder().setScanFilter(scan).build())
                                     .setSingleDevice(true)
                                     .build();
    CompanionDeviceManager.Callback callback = new CompanionDeviceManager.Callback() {
      @Override
      @SuppressWarnings("deprecation")
      public void onDeviceFound(IntentSender chooser)
      {
        launchChooser(chooser);
      }

      @Override
      public void onAssociationPending(IntentSender chooser)
      {
        launchChooser(chooser);
      }

      @Override
      public void onAssociationCreated(AssociationInfo info)
      {
        mNewAssociation = info;
        mState.setAssociation(info.getId());
      }

      @Override
      public void onFailure(CharSequence error)
      {
        pairingFailed("RYDNEX not found. Is it in pairing mode and nearby?" + (error == null ? "" : " (" + error + ")"));
      }
    };
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
      mCdm.associate(request, getMainExecutor(), callback);
    else
      associateLegacy(request, callback);
  }

  @SuppressWarnings("deprecation")
  private void associateLegacy(AssociationRequest request, CompanionDeviceManager.Callback callback)
  {
    mCdm.associate(request, callback, mHandler);
  }

  private void launchChooser(IntentSender chooser)
  {
    try
    {
      startIntentSenderForResult(chooser, REQ_ASSOCIATE, null, 0, 0, 0);
    }
    catch (IntentSender.SendIntentException e)
    {
      pairingFailed("Couldn't open the pairing dialog.");
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data)
  {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode != REQ_ASSOCIATE)
      return;
    if (resultCode != RESULT_OK)
    {
      pairingFailed("Pairing cancelled.");
      return;
    }
    BluetoothDevice device = associatedDevice(data);
    if (device == null)
    {
      pairingFailed("Couldn't read the selected device.");
      return;
    }
    bond(device);
  }

  @SuppressWarnings("deprecation")
  private BluetoothDevice associatedDevice(Intent data)
  {
    Parcelable p = data == null ? null : data.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE);
    if (p instanceof ScanResult)
      return ((ScanResult) p).getDevice();
    if (p instanceof BluetoothDevice)
      return (BluetoothDevice) p;
    AssociationInfo info = mNewAssociation;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    {
      if (data != null)
      {
        AssociationInfo extra = data.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo.class);
        if (extra != null)
          info = extra;
      }
      if (info != null && info.getAssociatedDevice() != null && info.getAssociatedDevice().getBleDevice() != null)
        return info.getAssociatedDevice().getBleDevice().getDevice();
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && info != null && info.getDeviceMacAddress() != null)
    {
      BluetoothAdapter adapter = adapter();
      if (adapter != null)
        return adapter.getRemoteLeDevice(info.getDeviceMacAddress().toString().toUpperCase(Locale.ROOT),
                                         BluetoothDevice.ADDRESS_TYPE_RANDOM);
    }
    return null;
  }

  private void bond(BluetoothDevice device)
  {
    stopBonding();
    mBonding = device;
    if (device.getBondState() == BluetoothDevice.BOND_BONDED)
    {
      onBonded(device);
      return;
    }
    registerReceiver(mBondReceiver, new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
                     Context.RECEIVER_NOT_EXPORTED);
    mHandler.postDelayed(mBondTimeout, BOND_TIMEOUT_MS);
    setPairingNote("Confirm the same code on both screens…");
    if (!device.createBond())
    {
      int state = device.getBondState();
      if (state == BluetoothDevice.BOND_BONDED)
        onBonded(device);
      else if (state != BluetoothDevice.BOND_BONDING)
        pairingFailed("Bluetooth refused to pair. Try again.");
    }
  }

  @SuppressWarnings("deprecation")
  private void onBonded(BluetoothDevice device)
  {
    stopBonding();
    String address = device.getAddress();
    Log.i(TAG, "Bonded with the head unit");
    mState.setPaired(address);
    try
    {
      mCdm.startObservingDevicePresence(address);
    }
    catch (RuntimeException e)
    {
      Log.w(TAG, "startObservingDevicePresence failed", e);
    }
    mPairingNote = null;
    LinkService.start(this, "pairing");
    render();
  }

  private void pairingFailed(String why)
  {
    Log.w(TAG, "Pairing failed: " + why);
    BluetoothDevice device = mBonding;
    stopBonding();
    // Keep a half-made association only if the bond is there; otherwise the next Pair starts clean anyway.
    if (device == null || device.getBondState() != BluetoothDevice.BOND_BONDED)
      setPairingNote(why);
  }

  private void stopBonding()
  {
    mHandler.removeCallbacks(mBondTimeout);
    if (mBonding != null)
    {
      try
      {
        unregisterReceiver(mBondReceiver);
      }
      catch (IllegalArgumentException ignored)
      {
      }
    }
    mBonding = null;
  }

  private void setPairingNote(String note)
  {
    mPairingNote = note;
    render();
  }

  private void unpair()
  {
    forget();
    mPairingNote = null;
    render();
  }

  /// Drops our association, presence observation and bond, and the stored head unit.
  @SuppressWarnings("deprecation")
  private void forget()
  {
    LinkService.stop(this);
    String address = mState.address();
    int id = mState.associationId();
    if (address != null)
    {
      try
      {
        mCdm.stopObservingDevicePresence(address);
      }
      catch (RuntimeException ignored)
      {
      }
      removeBond(address, id);
    }
    try
    {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        for (AssociationInfo a : mCdm.getMyAssociations())
          mCdm.disassociate(a.getId());
      else
        for (String mac : mCdm.getAssociations())
          mCdm.disassociate(mac);
    }
    catch (RuntimeException e)
    {
      Log.w(TAG, "disassociate failed", e);
    }
    mNewAssociation = null;
    mState.clearPairing();
  }

  private void removeBond(String address, int associationId)
  {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && associationId >= 0)
    {
      try
      {
        if (mCdm.removeBond(associationId))
          return;
      }
      catch (RuntimeException e)
      {
        Log.w(TAG, "CDM removeBond failed", e);
      }
    }
    BluetoothAdapter adapter = adapter();
    if (adapter == null)
      return;
    for (BluetoothDevice d : adapter.getBondedDevices())
    {
      if (!d.getAddress().equalsIgnoreCase(address))
        continue;
      try
      {
        // Hidden API, but the only way below Android 16.
        d.getClass().getMethod("removeBond").invoke(d);
      }
      catch (ReflectiveOperationException | RuntimeException e)
      {
        Log.w(TAG, "removeBond failed", e);
      }
    }
  }

  // ---- Views ----

  private LinearLayout card()
  {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setPadding(dp(16), dp(14), dp(16), dp(14));
    c.setBackground(rounded(mCard, dp(18)));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                 ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.bottomMargin = dp(8);
    c.setLayoutParams(lp);
    return c;
  }

  private TextView button(String label, boolean primary, View.OnClickListener onClick)
  {
    TextView b = text(label, 14, true, primary ? 0xFFFFFFFF : mText);
    b.setGravity(Gravity.CENTER);
    b.setPadding(dp(16), dp(9), dp(16), dp(9));
    b.setBackground(rounded(primary ? mAccent : (mDark ? 0xFF1F252D : 0xFFDDE2E8), dp(20)));
    b.setOnClickListener(onClick);
    return b;
  }

  private static GradientDrawable rounded(int color, int radius)
  {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(radius);
    return d;
  }

  private TextView text(String s, int sp, boolean bold, int color)
  {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTextColor(color);
    if (bold)
      t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    return t;
  }
}
