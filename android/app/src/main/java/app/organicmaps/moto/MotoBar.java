package app.organicmaps.moto;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import app.organicmaps.MwmActivity;
import app.organicmaps.MwmApplication;
import app.organicmaps.R;
import app.organicmaps.sdk.Framework;
import app.organicmaps.sdk.bookmarks.data.MapObject;
import app.organicmaps.sdk.routing.RouteMarkData;
import app.organicmaps.sdk.routing.RouteMarkType;
import app.organicmaps.sdk.routing.RoutingController;
import app.organicmaps.sdk.sound.TtsPlayer;
import app.organicmaps.sdk.util.Config;
import app.organicmaps.util.ThemeSwitcher;
import app.organicmaps.util.Utils;
import id.moto.link.protocol.Forecast;
import id.moto.link.protocol.Messages;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

@SuppressLint("ViewConstructor")
public final class MotoBar extends LinearLayout
    implements DefaultLifecycleObserver, MotoMedia.Listener, MotoLinkServer.PhoneListener, MotoMediaListener.Listener
{
  private static final String FUTO_PACKAGE = "org.futo.voiceinput";
  private static final Locale INDONESIA = Locale.ENGLISH;

  private final MwmActivity mActivity;
  private final MotoMedia mMedia;
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  private final LocationManager mLocationManager;
  private final ActivityResultLauncher<Intent> mVoiceLauncher;
  private MotoColors mColors;

  private final TextView mClock;
  private final TextView mDate;
  private final ImageView mBatteryIcon;
  private final TextView mBatteryText;
  private final ImageView mPhoneIcon;
  private final TextView mPhoneText;
  private final MotoSignalDrawable mSignal = new MotoSignalDrawable();
  private final ImageView mSignalIcon;
  private final TextView mSignalText;
  private boolean mPhoneLowWarned;
  private String mRainWarnedKey = "";
  private final TextView mSpeed;
  private final ImageView mGpsIcon;
  private final TextView mSpeedUnit;
  private final TextView mGpsText;
  private int mSatsUsed;
  private int mSatsSeen;
  private boolean mGnssRegistered;

  private final GnssStatus.Callback mGnssCallback = new GnssStatus.Callback() {
    @Override
    public void onSatelliteStatusChanged(@NonNull GnssStatus status)
    {
      int used = 0;
      for (int i = 0; i < status.getSatelliteCount(); i++)
        if (status.usedInFix(i))
          used++;
      mSatsUsed = used;
      mSatsSeen = status.getSatelliteCount();
    }

    @Override
    public void onStopped()
    {
      mSatsUsed = 0;
      mSatsSeen = 0;
    }
  };
  private final LinearLayout mMediaBox;
  // Music card: album art behind a scrim, then title, artist, progress and controls.
  private final android.widget.FrameLayout mMediaCard;
  private final View mArtScrim;
  private final View mProgressTrack;
  private final View mProgressFill;
  @Nullable
  private Bitmap mArtBitmap;
  private final Runnable mProgressTick = this::tickProgress;
  private final LinearLayout mSide;
  private final LinearLayout mStatus;
  @Nullable
  private RelativeLayout.LayoutParams mSearchLp;
  @Nullable
  private RelativeLayout.LayoutParams mFuelLp;
  private final MotoCornerMask mMapMask;
  @Nullable
  private View mRoot;
  private final LinearLayout mLoader;
  /// "No GPS" in the bottom-left map corner on the home screen.
  private final TextView mGpsPill;
  private boolean mGpsLost;
  private final android.widget.ProgressBar mLoaderSpinner;
  private final TextView mLoaderText;
  private final TextView mLoaderCancel;

  private final Runnable mLoaderPoll = new Runnable() {
    @Override
    public void run()
    {
      updateLoader();
      mHandler.postDelayed(this, 250L);
    }
  };
  private android.widget.FrameLayout mMapCard;
  private static MotoBar sBar;
  private boolean mFocus;
  private MotoPanels mPanels;
  private android.widget.LinearLayout mPlacesList;
  private int mInsetRight;
  private final LinearLayout mDock;
  private final ImageView mArt;
  private final android.widget.FrameLayout mInfoCard;
  private final LinearLayout mIdleBox;
  private final View mDivider;
  private View mVDivider;
  @Nullable
  private Boolean mBarsNavMode;
  private final TextView mNavSpeed;
  private final TextView mNavSpeedUnit;
  private final TextView mEtaTime;
  private final TextView mEndNav;
  private final android.widget.FrameLayout mListen;
  private final View mListenRing;
  private final TextView mListenTitle;
  private final TextView mListenSub;
  private final LinearLayout mHeat;
  private final TextView mHeatText;
  private static boolean sSetupReminded;
  private boolean mHeatDismissed;
  private long mLastHeatCheck;
  @Nullable
  private View mWakeSplash;
  private final BroadcastReceiver mScreenReceiver = new BroadcastReceiver() {
    @Override
    public void onReceive(Context context, Intent intent)
    {
      String action = intent.getAction();
      if (Intent.ACTION_SCREEN_OFF.equals(action))
      {
        if (!mActivity.getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
          MotoRoot.run("am start -n " + mActivity.getPackageName() + "/app.organicmaps.MwmActivity");
      }
      else if (Intent.ACTION_SCREEN_ON.equals(action))
      {
        KeyguardManager km = (KeyguardManager) mActivity.getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isKeyguardLocked())
          showWakeSplash();
      }
      else if (Intent.ACTION_USER_PRESENT.equals(action))
        showWakeSplash();
    }
  };
  private final LinearLayout mBanner;
  private final TextView mBannerApp;
  private final ImageView mBannerIcon;
  /// Icon hash the banner waits for, so a late icon can still show up.
  @NonNull
  private String mBannerIconHash = "";
  private final TextView mBannerTitle;
  private final TextView mBannerText;
  private final TextView mBannerAction;
  // A grey "Later" next to the action; only some banners show it.
  private final TextView mBannerLater;
  @Nullable
  private Runnable mBannerActionRun;
  private boolean mBannerCall;
  private final Runnable mHideBanner = this::hideBanner;

  private void hideBanner()
  {
    mBannerCall = false;
    mBannerIconHash = "";
    mBannerActionRun = null;
    mBanner.animate()
        .alpha(0f)
        .translationY(-dp(40))
        .setDuration(220L)
        .withEndAction(() -> mBanner.setVisibility(GONE))
        .start();
  }
  private final ImageView mFuel;
  private final TextView mSaveDest;
  private final LinearLayout mNavBox;
  private final ImageView mTurnIcon;
  private final TextView mTurnDist;
  private final TextView mNextStreet;
  // "Next stop: SPBU · 2.1 km" with the stop type icon, while a stop is ahead.
  private final LinearLayout mNextStop;
  private final ImageView mNextStopIcon;
  private final TextView mNextStopText;
  private final TextView mEta;
  private final TextView mArrive;
  private final android.widget.FrameLayout mTurnTile;
  // While a panel covers the left column during navigation, the next turn floats on the map.
  private final LinearLayout mFloatNav;
  private final ImageView mFloatTurn;
  private final TextView mFloatDist;
  private final TextView mFloatStreet;
  private final ImageView mStatusMic;
  private final TextView mRecentre;
  private android.widget.FrameLayout mEndBox;
  private int mPositionMode = -1;
  private final ImageView mPrev;
  private final MotoPager mPager;
  private final LinearLayout mDots;
  /// Top-right card while not navigating: the phone's forecast, or speed when there is none or it is stale.
  private final MotoWeatherCard mWxBox;
  /// The same forecast as a side pager page, only while navigating (the top-right card shows the route then).
  private final MotoWeatherCard mWxNav;
  private final View mWxNavPage;
  @Nullable
  private Messages.Weather mWeather;
  private final LinearLayout mNotifList;
  private final android.widget.ScrollView mNotifScroll;
  /// One row of the Notifications page; newest first.
  private static final class Notif
  {
    /// Phone notification key, or null for call rows.
    @Nullable
    final String id;
    final String app;
    final String title;
    final String text;
    final String time;
    /// Icon hash, {@link #LOCAL_ICON} + package for the head unit's own notifications, empty when there is none.
    final String icon;

    Notif(@Nullable String id, String app, String title, String text, String time, String icon)
    {
      this.id = id;
      this.app = app;
      this.title = title;
      this.text = text;
      this.time = time;
      this.icon = icon;
    }
  }

  private final List<Notif> mNotifs = new ArrayList<>();
  private static final String LOCAL_ICON = "pkg:";
  private Typeface mCondensed;
  private static final long PAGER_RETURN_MS = 15_000L;
  private final Runnable mPagerReturn = this::returnPager;

  private void returnPager()
  {
    if (mPager.getPage() != 0)
      mPager.setPage(0, true);
  }
  private final TextView mTitle;
  private final TextView mArtist;
  private final ImageView mPlay;
  private final ImageView mNext;
  private final List<ImageView> mShortcutViews = new ArrayList<>();
  private final List<ImageView> mActionViews = new ArrayList<>();
  private List<String> mDockItems = new ArrayList<>();
  private final ImageView mApps;
  private final ImageView mMic;
  private final LinearLayout mSearchBox;
  private final ImageView mSearchIcon;
  private final TextView mSearchHint;

  private static final float DARK_LUX = 15f;
  private static final float LIGHT_LUX = 60f;
  private static final long THEME_DELAY_MS = 6000L;

  @Nullable
  private final SensorManager mSensorManager;
  @Nullable
  private final Sensor mLightSensor;
  @Nullable
  private Boolean mLightDark;
  @Nullable
  private Boolean mPendingDark;
  private float mLastLux = Float.NaN;
  private static final String KEY_LIGHT_SENSOR_OK = "light_sensor_ok";
  private static final long SUN_CHECK_MS = 60_000L;
  // Until the light sensor has seen daylight once, it may be broken or covered, so the theme and the
  // brightness follow sunrise and sunset instead.
  private boolean mLightSensorOk;
  private long mLastSunCheck;
  private final Runnable mApplyPendingTheme = () ->
  {
    if (mPendingDark != null)
      applyLightTheme(mPendingDark);
  };

  private final SensorEventListener mLightListener = new SensorEventListener() {
    @Override
    public void onSensorChanged(SensorEvent event)
    {
      onLux(event.values[0]);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy)
    {}
  };

  @Nullable
  private Location mLocation;
  private long mFixTime;
  private boolean mProviderEnabled = true;
  private boolean mLocationRunning;
  private int mBatteryPercent = -1;
  private long mLastMapTouch;
  private long mLastRecenter;
  private boolean mPlugged;
  private boolean mCharging;
  private boolean mMediaAccess;
  private boolean mPlaying;

  private final Runnable mTicker = new Runnable() {
    @Override
    public void run()
    {
      updateClock();
      updateSpeed();
      updateNav();
      enforceBars();
      autoRecenter();
      MotoTrips.get(mActivity).tick();
      checkMapUpdate();
      checkHeat();
      applyKeepScreenOn();
      updateSunTheme();
      MotoWeather.maybeUpdate(mActivity, mWeather, mLocation, MotoLinkServer.get(mActivity)::putWeather);
      // Framework::OnSize resets the visible rect to the whole surface; a no-op while it is unchanged.
      applyVisibleRect();
      mHandler.postDelayed(this, 1000L - System.currentTimeMillis() % 1000L);
    }
  };

  // The screen stays on while charging (on the bike). MwmActivity also sets the flag on start and when
  // navigation stops, ignoring the charger, so the 1 s ticker restores it.
  private void applyKeepScreenOn()
  {
    boolean on = mPlugged || Config.isKeepScreenOnEnabled() || RoutingController.get().isNavigating();
    boolean isOn = (mActivity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0;
    if (on != isOn)
      Utils.keepScreenOn(on, mActivity.getWindow());
  }

  private final BroadcastReceiver mBatteryReceiver = new BroadcastReceiver() {
    @Override
    public void onReceive(Context context, Intent intent)
    {
      int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
      int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
      int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
      mPlugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
      mCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
      mBatteryPercent = level >= 0 && scale > 0 ? level * 100 / scale : -1;
      applyKeepScreenOn();
      updateBattery();
    }
  };

  private final LocationListener mLocationListener = new LocationListener() {
    @Override
    public void onLocationChanged(@NonNull Location location)
    {
      mLocation = location;
      mFixTime = SystemClock.elapsedRealtime();
      mProviderEnabled = true;
      MotoTrips trips = MotoTrips.get(mActivity);
      trips.onLocation(location);
      // A location service may only be started while the app is visible.
      if (trips.isRecording() && mActivity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED))
        MotoTripService.ensureRunning(mActivity);
      updateSpeed();
      mActivity.onMotoLocation();
    }

    @Override
    public void onProviderEnabled(@NonNull String provider)
    {
      mProviderEnabled = true;
      updateSpeed();
    }

    @Override
    public void onProviderDisabled(@NonNull String provider)
    {
      mProviderEnabled = false;
      updateSpeed();
    }
  };

  public static void install(@NonNull MwmActivity activity)
  {
    disableOverlayLayers();
    setupVoiceGuidance(activity);
    MotoIgnitionService.start(activity);
    MotoUpdater.cleanup(activity);
    MotoUpdater.watchConnectivity(activity);
    ViewGroup content = activity.findViewById(android.R.id.content);
    View coordinator = activity.findViewById(R.id.coordinator);
    if (content == null || coordinator == null)
      return;
    content.removeView(coordinator);
    LinearLayout column = new LinearLayout(activity);
    column.setOrientation(VERTICAL);
    MotoBar bar = new MotoBar(activity);
    android.widget.FrameLayout row = new android.widget.FrameLayout(activity);
    android.widget.FrameLayout mapCard = new android.widget.FrameLayout(activity) {
      @Override
      public boolean dispatchTouchEvent(android.view.MotionEvent ev)
      {
        bar.mLastMapTouch = SystemClock.elapsedRealtime();
        return super.dispatchTouchEvent(ev);
      }
    };
    mapCard.addView(coordinator, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                             ViewGroup.LayoutParams.MATCH_PARENT));
    bar.mPanels = new MotoPanels(activity, bar.panelHost());
    mapCard.addView(bar.mPanels.mRoot, new android.widget.FrameLayout.LayoutParams(
                                           bar.dp(300), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
    mapCard.addView(bar.mMapMask, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                              ViewGroup.LayoutParams.MATCH_PARENT));
    android.widget.FrameLayout.LayoutParams popupLp = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    mapCard.addView(bar.mPanels.mPopup, popupLp);
    // Navigation: ＋ Stop top left, End top right, Re-centre bottom right; the next turn floats top left while
    // a panel covers the left column.
    int edge = bar.dp(12);
    bar.mSaveDest.setPadding(bar.dp(18), 0, bar.dp(18), 0);
    bar.mSaveDest.setElevation(bar.dp(8));
    android.widget.FrameLayout.LayoutParams stopLp = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, bar.dp(46), Gravity.TOP | Gravity.START);
    stopLp.topMargin = edge;
    mapCard.addView(bar.mSaveDest, stopLp);
    bar.mPills = bar.mSaveDest;
    bar.mEndNav.setElevation(bar.dp(8));
    bar.mEndBox = new android.widget.FrameLayout(activity);
    bar.mEndBox.setClipToPadding(false);
    bar.mEndBox.setPadding(0, edge, edge, 0);
    bar.mEndBox.addView(bar.mEndNav, new android.widget.FrameLayout.LayoutParams(bar.dp(46), bar.dp(46)));
    mapCard.addView(bar.mEndBox, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                                                             ViewGroup.LayoutParams.WRAP_CONTENT,
                                                                             Gravity.TOP | Gravity.END));
    android.widget.FrameLayout.LayoutParams recentreLp = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, bar.dp(44), Gravity.BOTTOM | Gravity.END);
    recentreLp.rightMargin = edge;
    recentreLp.bottomMargin = edge;
    mapCard.addView(bar.mRecentre, recentreLp);
    android.widget.FrameLayout.LayoutParams floatLp = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
    floatLp.topMargin = edge;
    mapCard.addView(bar.mFloatNav, floatLp);
    new androidx.lifecycle.ViewModelProvider(activity)
        .get(app.organicmaps.maplayer.MapButtonsViewModel.class)
        .getMyPositionMode()
        .observe(activity, mode -> {
          bar.mPositionMode = mode == null ? -1 : mode;
          // After the core's own button update for the same mode.
          bar.mHandler.post(bar::updateRecentre);
        });
    mapCard.addView(bar.mListen, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                             ViewGroup.LayoutParams.MATCH_PARENT));
    android.widget.FrameLayout.LayoutParams loaderLp = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    // Below the search box, which sits over the top-left of the map.
    loaderLp.topMargin = bar.dp(12 + 54 + 12);
    mapCard.addView(bar.mLoader, loaderLp);
    android.widget.FrameLayout.LayoutParams gpsLp = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, bar.dp(34), Gravity.BOTTOM | Gravity.START);
    gpsLp.leftMargin = bar.dp(12);
    gpsLp.bottomMargin = bar.dp(12);
    mapCard.addView(bar.mGpsPill, gpsLp);
    bar.mMapCard = mapCard;
    bar.mRoot = column;
    sBar = bar;
    new androidx.lifecycle.ViewModelProvider(activity)
        .get(app.organicmaps.search.SearchPageViewModel.class)
        .getSearchEnabled()
        .observe(activity, enabled -> {
          if (Boolean.TRUE.equals(enabled))
          {
            String q = app.organicmaps.sdk.search.SearchEngine.INSTANCE.getQuery();
            activity.forceCloseSearchFragment();
            bar.mPanels.openSearch(q);
          }
        });
    new androidx.lifecycle.ViewModelProvider(activity)
        .get(app.organicmaps.widget.placepage.PlacePageViewModel.class)
        .getMapObject()
        .observe(activity, obj -> bar.mPanels.setPlace(obj != null && !obj.isTrackRecording() ? obj : null));
    coordinator.getViewTreeObserver().addOnGlobalLayoutListener(bar::stylePanels);
    row.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
      if (r - l != or - ol || b - t != ob - ot)
        bar.mHandler.post(bar::applyStage);
    });
    column.setBackgroundColor(bar.mColors.screen);
    row.addView(mapCard, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                     ViewGroup.LayoutParams.MATCH_PARENT));
    row.addView(bar.mSide, new android.widget.FrameLayout.LayoutParams(bar.dp(300), ViewGroup.LayoutParams.MATCH_PARENT,
                                                                       Gravity.START));
    bar.mPanels.mHeader.setPadding(bar.dp(12), bar.dp(10), bar.dp(12), bar.dp(10));
    column.addView(bar.mPanels.mHeader,
                   new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    // The rail lies over the map's right side instead of beside it: showing or hiding it must not resize the map
    // surface, which crashes the Vulkan driver mid-frame (e.g. adding a stop ends navigation and brings it back).
    android.widget.FrameLayout body = new android.widget.FrameLayout(activity);
    body.addView(row, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                  ViewGroup.LayoutParams.MATCH_PARENT));
    body.addView(bar, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                                                  ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));
    bar.addOnLayoutChangeListener((v, l, t, rr, b, ol, ot, or, ob) -> {
      if (rr - l != or - ol)
        bar.mHandler.post(bar::applyStage);
    });
    column.addView(body, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    content.addView(
        column, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    android.widget.FrameLayout.LayoutParams bannerLp = new android.widget.FrameLayout.LayoutParams(
        bar.dp(520), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    bannerLp.topMargin = bar.dp(12);
    content.addView(bar.mBanner, bannerLp);
    android.widget.FrameLayout.LayoutParams heatLp = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
    heatLp.topMargin = bar.dp(12);
    content.addView(bar.mHeat, content.indexOfChild(bar.mBanner), heatLp);
    ViewCompat.setOnApplyWindowInsetsListener(column, (v, insets) -> {
      Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
      Insets nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
      bar.setInsets(bars.top, bars.right, bars.bottom);
      bar.mInsetRight = bars.right;
      int g = bar.gap();
      for (View box : new View[] {bar.mMapCard, bar.mSide})
      {
        ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) box.getLayoutParams();
        mlp.leftMargin = g + bars.left;
        mlp.topMargin = g + bars.top;
        mlp.bottomMargin = g + bars.bottom;
        if (box == bar.mMapCard)
          mlp.rightMargin = g;
        box.setLayoutParams(mlp);
      }
      bar.mHandler.post(bar::applyStage);
      WindowInsetsCompat child = new WindowInsetsCompat.Builder(insets)
                                     .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 0, 0, 0))
                                     .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 0))
                                     .build();
      ViewCompat.dispatchApplyWindowInsets(coordinator, child);
      return WindowInsetsCompat.CONSUMED;
    });
    activity.getLifecycle().addObserver(bar);
    IntentFilter screenFilter = new IntentFilter();
    screenFilter.addAction(Intent.ACTION_SCREEN_ON);
    screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
    screenFilter.addAction(Intent.ACTION_USER_PRESENT);
    ContextCompat.registerReceiver(activity, bar.mScreenReceiver, screenFilter, ContextCompat.RECEIVER_NOT_EXPORTED);
    column.getViewTreeObserver().addOnWindowFocusChangeListener(hasFocus -> {
      if (hasFocus)
        bar.hideStatusBar();
    });
    bar.attachSearchBox(activity.findViewById(R.id.map_container));
  }

  // The search box also takes the slot of the removed star button; saved places now live in the menu.
  private static final int SEARCH_WIDTH_DP = 380 + 54 + 10;

  private void attachSearchBox(@Nullable ViewGroup mapContainer)
  {
    if (!(mapContainer instanceof RelativeLayout))
      return;
    // Left margins and width follow the side column, see applyStage().
    RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(dp(SEARCH_WIDTH_DP), dp(54));
    lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
    lp.addRule(RelativeLayout.ALIGN_PARENT_START);
    lp.topMargin = dp(12);
    mapContainer.addView(mSearchBox, lp);
    RelativeLayout.LayoutParams fuelLp = new RelativeLayout.LayoutParams(dp(54), dp(54));
    fuelLp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
    fuelLp.addRule(RelativeLayout.ALIGN_PARENT_START);
    fuelLp.topMargin = dp(12);
    mapContainer.addView(mFuel, fuelLp);
    mSearchLp = lp;
    mFuelLp = fuelLp;
    applyStage();
  }

  private static boolean sVoiceListener;

  private static void setupVoiceGuidance(@NonNull Context context)
  {
    app.organicmaps.sdk.util.Config.TTS.setLanguage("en");
    app.organicmaps.sdk.util.Config.TTS.setEnabled(isVoiceWanted());
    TtsPlayer.State st = TtsPlayer.getState();
    if (st == TtsPlayer.State.READY_ON || st == TtsPlayer.State.READY_OFF || st == TtsPlayer.State.NEEDS_LANGUAGE)
      TtsPlayer.INSTANCE.refreshLanguages();
    if (!sVoiceListener)
    {
      sVoiceListener = true;
      TtsPlayer.addStateChangedListener(() -> {
        if (TtsPlayer.getState() == TtsPlayer.State.READY_OFF && isVoiceWanted())
          TtsPlayer.setEnabled(true);
      });
    }
  }

  private static boolean isVoiceWanted()
  {
    return true;
  }

  private long mLastUpdateCheck = SystemClock.elapsedRealtime() - 29 * 60_000L;

  private void checkMapUpdate()
  {
    long now = SystemClock.elapsedRealtime();
    if (now - mLastUpdateCheck < 30 * 60_000L)
      return;
    mLastUpdateCheck = now;
    if (RoutingController.get().isNavigating() || mRiding || !isUnmeteredWifi())
      return;
    // RYDNEX updates are checked by MotoUpdater.watchConnectivity() whenever the head unit gets internet.
    try
    {
      if (app.organicmaps.sdk.downloader.MapManager.nativeIsDownloading())
        return;
      String root = app.organicmaps.sdk.downloader.MapManager.nativeGetRoot();
      app.organicmaps.sdk.downloader.UpdateInfo info =
          app.organicmaps.sdk.downloader.MapManager.nativeGetUpdateInfo(root);
      if (info == null || info.filesCount <= 0)
        return;
      if (!app.organicmaps.sdk.downloader.MapManager.nativeHasSpaceToUpdate(root))
      {
        toast("Map update available, but storage is full");
        return;
      }
      app.organicmaps.sdk.downloader.MapManager.startUpdate(root);
      toast("Updating offline maps · " + Math.max(1, info.totalSize / (1024 * 1024)) + " MB over Wi-Fi");
    }
    catch (RuntimeException ignored)
    {}
  }

  private boolean isUnmeteredWifi()
  {
    android.net.ConnectivityManager cm =
        (android.net.ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
    if (cm == null)
      return false;
    android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
    return caps != null && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
 && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
 && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
  }

  private static final float RIDING_ON_KMH = 15f;
  private static final float RIDING_OFF_KMH = 5f;
  private static final long RIDING_OFF_MS = 20_000L;
  private boolean mRiding;
  private static volatile boolean sRiding;

  public static boolean isRiding()
  {
    return sRiding;
  }
  private long mSlowSince;

  private void updateRiding(boolean fresh, float kmh)
  {
    long now = SystemClock.elapsedRealtime();
    if (!mRiding)
    {
      if (fresh && kmh >= RIDING_ON_KMH)
      {
        mRiding = true;
        mSlowSince = 0;
        applyRiding();
      }
      return;
    }
    if (fresh && kmh >= RIDING_OFF_KMH)
    {
      mSlowSince = 0;
      return;
    }
    if (mSlowSince == 0)
      mSlowSince = now;
    else if (now - mSlowSince > RIDING_OFF_MS)
    {
      mRiding = false;
      applyRiding();
    }
  }

  private void applyRiding()
  {
    sRiding = mRiding;
    if (mRiding && mPanels != null && mPanels.mode() == MotoPanels.Mode.SAVED)
      mPanels.close();
    updateFocus();
    updatePending();
    mApps.setAlpha(mRiding ? 0.35f : 1f);
    View zoom = mActivity.findViewById(R.id.zoom_buttons_container);
    if (zoom != null)
      zoom.setVisibility(mRiding || RoutingController.get().isNavigating() ? GONE : VISIBLE);
  }

  private void searchFuel()
  {
    runUnlocked(() -> mActivity.showSearch("Gas station ", "en", false));
  }

  private static void disableOverlayLayers()
  {
    if (app.organicmaps.sdk.Framework.nativeIsTransitSchemeEnabled())
    {
      app.organicmaps.sdk.Framework.nativeSaveSettingSchemeEnabled(false);
      app.organicmaps.sdk.Framework.nativeSetTransitSchemeEnabled(false);
    }
    if (app.organicmaps.sdk.Framework.nativeIsIsolinesLayerEnabled())
      app.organicmaps.sdk.Framework.nativeSetIsolinesLayerEnabled(false);
    if (app.organicmaps.sdk.Framework.nativeIsOutdoorsLayerEnabled())
      app.organicmaps.sdk.Framework.nativeSetOutdoorsLayerEnabled(false);
  }

  private MotoBar(@NonNull MwmActivity activity)
  {
    super(activity);
    mActivity = activity;
    mMedia = new MotoMedia(activity);
    mLocationManager = activity.getSystemService(LocationManager.class);
    mSensorManager = activity.getSystemService(SensorManager.class);
    mLightSensor = mSensorManager == null ? null : mSensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
    mLightSensorOk = mLightSensor != null
                  && activity.getSharedPreferences("moto", Context.MODE_PRIVATE).getBoolean(KEY_LIGHT_SENSOR_OK, false);
    mVoiceLauncher =
        activity.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
          ArrayList<String> heard = result.getData() == null
                                      ? null
                                      : result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
          if (result.getResultCode() == Activity.RESULT_OK && heard != null && !heard.isEmpty())
            handleVoice(heard);
        });
    mColors = MotoColors.of(activity);
    String forced = activity.getSharedPreferences("moto", Context.MODE_PRIVATE).getString("forced_theme", "auto");
    sForcedDark = "dark".equals(forced) ? Boolean.TRUE : "light".equals(forced) ? Boolean.FALSE : null;

    // The bar is the rail on the right: shortcuts on top, mic and the app drawer at the bottom.
    setOrientation(VERTICAL);
    setGravity(Gravity.CENTER_HORIZONTAL);
    mMapMask = new MotoCornerMask(activity, dp(24));
    // A compact pill on top of the map, so the route being built stays visible underneath.
    mLoader = new LinearLayout(activity);
    mLoader.setOrientation(HORIZONTAL);
    mLoader.setGravity(Gravity.CENTER_VERTICAL);
    mLoader.setPadding(dp(16), dp(8), dp(8), dp(8));
    mLoader.setElevation(dp(8));
    mLoader.setVisibility(GONE);
    mLoaderSpinner = new android.widget.ProgressBar(activity);
    mLoaderSpinner.setIndeterminate(true);
    mLoader.addView(mLoaderSpinner, new LayoutParams(dp(28), dp(28)));
    mLoaderText = text(17, true);
    mLoaderText.setSingleLine(true);
    mLoaderText.setEllipsize(TextUtils.TruncateAt.END);
    mLoaderText.setPadding(dp(12), 0, dp(16), 0);
    // Keeps Cancel inside the pill on a narrow map.
    mLoaderText.setMaxWidth(dp(240));
    mLoader.addView(mLoaderText,
                    new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mLoaderCancel = text(15, true);
    mLoaderCancel.setText("Cancel");
    mLoaderCancel.setGravity(Gravity.CENTER);
    mLoaderCancel.setPadding(dp(16), 0, dp(16), 0);
    mLoaderCancel.setOnClickListener(v -> endNavigation());
    mLoader.addView(mLoaderCancel, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));

    mGpsPill = text(15, true);
    mGpsPill.setGravity(Gravity.CENTER_VERTICAL);
    mGpsPill.setCompoundDrawablePadding(dp(6));
    mGpsPill.setPadding(dp(12), 0, dp(14), 0);
    mGpsPill.setElevation(dp(6));
    mGpsPill.setVisibility(GONE);

    mListen = new android.widget.FrameLayout(activity);
    mListen.setVisibility(GONE);
    mListen.setClickable(true);
    mListen.setBackgroundColor(0xB3000000);
    LinearLayout listenBox = new LinearLayout(activity);
    listenBox.setOrientation(VERTICAL);
    listenBox.setGravity(Gravity.CENTER_HORIZONTAL);
    android.widget.FrameLayout micStack = new android.widget.FrameLayout(activity);
    mListenRing = new View(activity);
    mListenRing.setBackground(MotoColors.oval(0x55F01826));
    micStack.setClipChildren(false);
    micStack.addView(mListenRing, new android.widget.FrameLayout.LayoutParams(dp(96), dp(96), Gravity.CENTER));
    ImageView micBig = new ImageView(activity);
    micBig.setImageResource(R.drawable.ic_moto_mic);
    micBig.setColorFilter(0xFFFFFFFF);
    micBig.setPadding(dp(22), dp(22), dp(22), dp(22));
    micBig.setBackground(MotoColors.oval(0xFFF01826));
    micStack.addView(micBig, new android.widget.FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER));
    listenBox.setClipChildren(false);
    listenBox.addView(micStack, new LayoutParams(dp(180), dp(180)));
    mListenTitle = text(22, true);
    mListenTitle.setTextColor(0xFFFFFFFF);
    mListenTitle.setGravity(Gravity.CENTER);
    listenBox.addView(mListenTitle,
                      new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mListenSub = text(16, false);
    mListenSub.setTextColor(0xCCFFFFFF);
    mListenSub.setGravity(Gravity.CENTER);
    mListenSub.setPadding(dp(24), dp(4), dp(24), 0);
    listenBox.addView(mListenSub,
                      new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    TextView listenCancel = text(16, true);
    listenCancel.setText("Cancel");
    listenCancel.setTextColor(0xFFFFFFFF);
    listenCancel.setGravity(Gravity.CENTER);
    listenCancel.setBackground(MotoColors.rounded(0x33FFFFFF, dp(24)));
    listenCancel.setOnClickListener(v -> {
      MotoAsr.cancel();
      hideListen();
    });
    LayoutParams lcLp = new LayoutParams(dp(140), dp(48));
    lcLp.topMargin = dp(18);
    listenBox.addView(listenCancel, lcLp);
    mListen.setClipChildren(false);
    mListen.addView(listenBox,
                    new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

    mMic = roundButton(R.drawable.ic_moto_mic, 46);
    mMic.setContentDescription("Voice command");
    mMic.setOnClickListener(v -> runUnlocked(this::startVoice));
    // Time left, date over the batteries right: one line at the bottom of the side column.
    mStatus = new LinearLayout(activity);
    mStatus.setOrientation(HORIZONTAL);
    mStatus.setGravity(Gravity.CENTER_VERTICAL);
    mStatus.setPadding(dp(4), 0, dp(4), 0);
    mStatusMic = roundButton(R.drawable.ic_moto_mic, 42);
    mStatusMic.setOnClickListener(v -> runUnlocked(this::startVoice));
    mStatusMic.setVisibility(GONE);
    LayoutParams statusMicLp = new LayoutParams(dp(42), dp(42));
    statusMicLp.rightMargin = dp(10);
    mStatus.addView(mStatusMic, statusMicLp);
    mClock = text(34, true);
    mClock.setSingleLine(true);
    mStatus.addView(mClock, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    LinearLayout dateCol = new LinearLayout(activity);
    dateCol.setOrientation(VERTICAL);
    dateCol.setGravity(Gravity.END);
    mDate = text(15, false);
    mDate.setSingleLine(true);
    dateCol.addView(mDate, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    LinearLayout battRow = new LinearLayout(activity);
    battRow.setOrientation(HORIZONTAL);
    battRow.setGravity(Gravity.CENTER_VERTICAL);
    battRow.setPadding(0, dp(3), 0, 0);
    mBatteryIcon = icon(R.drawable.ic_moto_battery);
    battRow.addView(mBatteryIcon, new LayoutParams(dp(19), dp(19)));
    mBatteryText = text(16, true);
    mBatteryText.setSingleLine(true);
    battRow.addView(mBatteryText);
    mPhoneIcon = icon(R.drawable.ic_moto_phone);
    LayoutParams phoneLp = new LayoutParams(dp(19), dp(19));
    phoneLp.leftMargin = dp(10);
    battRow.addView(mPhoneIcon, phoneLp);
    mPhoneText = text(16, true);
    mPhoneText.setSingleLine(true);
    battRow.addView(mPhoneText);
    mSignalIcon = new ImageView(activity);
    mSignalIcon.setImageDrawable(mSignal);
    LayoutParams signalLp = new LayoutParams(dp(19), dp(16));
    signalLp.leftMargin = dp(10);
    signalLp.rightMargin = dp(4);
    battRow.addView(mSignalIcon, signalLp);
    mSignalText = text(16, true);
    mSignalText.setSingleLine(true);
    battRow.addView(mSignalText);
    dateCol.addView(battRow,
                    new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mStatus.addView(dateCol,
                    new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    mSide = new LinearLayout(activity);
    mSide.setOrientation(VERTICAL);

    mInfoCard = new android.widget.FrameLayout(activity);
    mInfoCard.setPadding(dp(16), dp(12), dp(16), dp(12));
    // The weather illustration fills the card up to its rounded edge.
    mInfoCard.setClipToOutline(true);

    mIdleBox = new LinearLayout(activity);
    mIdleBox.setOrientation(VERTICAL);
    mIdleBox.setGravity(Gravity.CENTER);
    mSpeed = text(70, true);
    mSpeed.setGravity(Gravity.CENTER);
    mIdleBox.addView(mSpeed,
                     new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    LinearLayout unitRow = new LinearLayout(activity);
    unitRow.setOrientation(HORIZONTAL);
    unitRow.setGravity(Gravity.CENTER_VERTICAL);
    mGpsIcon = icon(R.drawable.ic_moto_gps);
    unitRow.addView(mGpsIcon, new LayoutParams(dp(16), dp(16)));
    mSpeedUnit = text(16, true);
    mSpeedUnit.setText("km/h");
    mSpeedUnit.setPadding(dp(6), 0, 0, 0);
    unitRow.addView(mSpeedUnit,
                    new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mIdleBox.addView(unitRow,
                     new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mGpsText = text(13, false);
    mGpsText.setPadding(0, dp(6), 0, 0);
    mIdleBox.addView(mGpsText,
                     new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mInfoCard.addView(new MotoFit(activity, mIdleBox),
                      new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                  ViewGroup.LayoutParams.MATCH_PARENT));

    mWxBox = new MotoWeatherCard(activity);
    mWxBox.setVisibility(GONE);
    mWxBox.setOnClickListener(v -> {
      if (mWeather != null && mPanels != null)
        mPanels.openWeather(mWeather);
    });
    mWxNav = new MotoWeatherCard(activity, true);
    mWxNav.setOnClickListener(v -> {
      if (mWeather != null && mPanels != null)
        mPanels.openWeather(mWeather);
    });
    mWxNavPage = mWxNav;
    mInfoCard.addView(new MotoFit(activity, mWxBox),
                      new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                  ViewGroup.LayoutParams.MATCH_PARENT));

    mNavBox = new LinearLayout(activity);
    mNavBox.setOrientation(VERTICAL);
    // Spec: turn tile 58 + distance 30 + next street 16, then speed / time left / arrival.
    LinearLayout turnRow = new LinearLayout(activity);
    turnRow.setOrientation(HORIZONTAL);
    turnRow.setGravity(Gravity.CENTER_VERTICAL);
    mTurnTile = new android.widget.FrameLayout(activity);
    mTurnTile.setBackground(MotoColors.rounded(kTurnTile, dp(18)));
    mTurnIcon = new ImageView(activity);
    mTurnIcon.setColorFilter(0xFFFFFFFF);
    mTurnTile.addView(mTurnIcon, new android.widget.FrameLayout.LayoutParams(dp(62), dp(62), Gravity.CENTER));
    turnRow.addView(mTurnTile, new LayoutParams(dp(80), dp(80)));
    LinearLayout turnText = new LinearLayout(activity);
    turnText.setOrientation(VERTICAL);
    mTurnDist = text(30, true);
    mTurnDist.setSingleLine(true);
    turnText.addView(mTurnDist);
    mNextStreet = text(16, true);
    mNextStreet.setSingleLine(true);
    mNextStreet.setEllipsize(TextUtils.TruncateAt.END);
    mNextStreet.setPadding(0, dp(2), 0, 0);
    turnText.addView(mNextStreet);
    LayoutParams turnTextLp = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    turnTextLp.leftMargin = dp(14);
    turnRow.addView(turnText, turnTextLp);
    // The turn row sits centred in the space above the divider, so a taller card doesn't leave a gap under it.
    mNavBox.addView(turnRow, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    mNextStop = new LinearLayout(activity);
    mNextStop.setOrientation(HORIZONTAL);
    mNextStop.setGravity(Gravity.CENTER_VERTICAL);
    mNextStopIcon = new ImageView(activity);
    LayoutParams nsIconLp = new LayoutParams(dp(20), dp(20));
    nsIconLp.rightMargin = dp(8);
    mNextStop.addView(mNextStopIcon, nsIconLp);
    mNextStopText = text(14, false);
    mNextStopText.setSingleLine(true);
    mNextStopText.setEllipsize(TextUtils.TruncateAt.END);
    mNextStop.addView(mNextStopText, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    mNextStop.setVisibility(GONE);
    LayoutParams nsLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    nsLp.topMargin = dp(8);
    mNavBox.addView(mNextStop, nsLp);
    mDivider = new View(activity);
    LayoutParams divLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
    divLp.topMargin = dp(8);
    divLp.bottomMargin = dp(8);
    mNavBox.addView(mDivider, divLp);
    LinearLayout bottomRow = new LinearLayout(activity);
    bottomRow.setOrientation(HORIZONTAL);
    bottomRow.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout speedCol = navColumn(Gravity.START);
    mNavSpeed = text(20, true);
    speedCol.addView(mNavSpeed);
    mNavSpeedUnit = text(12, false);
    mNavSpeedUnit.setText("km/h");
    speedCol.addView(mNavSpeedUnit);
    bottomRow.addView(speedCol, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    mVDivider = new View(activity);
    LinearLayout etaCol = navColumn(Gravity.CENTER_HORIZONTAL);
    mEtaTime = text(20, true);
    mEtaTime.setSingleLine(true);
    etaCol.addView(mEtaTime);
    mEta = text(12, false);
    mEta.setSingleLine(true);
    etaCol.addView(mEta);
    bottomRow.addView(etaCol, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    LinearLayout arriveCol = navColumn(Gravity.END);
    mArrive = text(20, true);
    mArrive.setSingleLine(true);
    arriveCol.addView(mArrive);
    TextView arriveLabel = text(12, false);
    arriveLabel.setText("arrival");
    arriveCol.addView(arriveLabel);
    mNavLabels = new TextView[] {mNavSpeedUnit, mEta, arriveLabel};
    bottomRow.addView(arriveCol, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

    mFloatNav = new LinearLayout(activity);
    mFloatNav.setOrientation(HORIZONTAL);
    mFloatNav.setGravity(Gravity.CENTER_VERTICAL);
    mFloatNav.setPadding(dp(8), dp(8), dp(14), dp(8));
    mFloatNav.setElevation(dp(10));
    mFloatNav.setVisibility(GONE);
    android.widget.FrameLayout floatTile = new android.widget.FrameLayout(activity);
    floatTile.setBackground(MotoColors.rounded(kTurnTile, dp(10)));
    mFloatTurn = new ImageView(activity);
    mFloatTurn.setColorFilter(0xFFFFFFFF);
    floatTile.addView(mFloatTurn, new android.widget.FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
    mFloatNav.addView(floatTile, new LayoutParams(dp(42), dp(42)));
    LinearLayout floatText = new LinearLayout(activity);
    floatText.setOrientation(VERTICAL);
    mFloatDist = text(22, true);
    mFloatDist.setSingleLine(true);
    floatText.addView(mFloatDist);
    mFloatStreet = text(13, true);
    mFloatStreet.setSingleLine(true);
    mFloatStreet.setEllipsize(TextUtils.TruncateAt.END);
    mFloatStreet.setMaxWidth(dp(220));
    floatText.addView(mFloatStreet);
    LayoutParams floatTextLp =
        new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    floatTextLp.leftMargin = dp(10);
    mFloatNav.addView(floatText, floatTextLp);

    mRecentre = new TextView(activity);
    mRecentre.setText("➤  Re-centre");
    mRecentre.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
    mRecentre.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    mRecentre.setTextColor(0xFF1A73E8);
    mRecentre.setGravity(Gravity.CENTER);
    mRecentre.setPadding(dp(18), 0, dp(18), 0);
    mRecentre.setBackground(MotoColors.rounded(0xFFFFFFFF, dp(22)));
    mRecentre.setElevation(dp(8));
    mRecentre.setVisibility(GONE);
    mRecentre.setOnClickListener(v -> app.organicmaps.sdk.location.LocationState.nativeSwitchToNextMode());
    mEndNav = new TextView(activity);
    mEndNav.setText("✕");
    mEndNav.setContentDescription("End navigation");
    mEndNav.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
    mEndNav.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    mEndNav.setGravity(Gravity.CENTER);
    mEndNav.setTextColor(0xFFFFFFFF);
    mEndNav.setOnClickListener(v -> endNavigation());
    mEndNav.setVisibility(GONE);
    mHeat = new LinearLayout(activity);
    mHeat.setOrientation(HORIZONTAL);
    mHeat.setGravity(Gravity.CENTER_VERTICAL);
    mHeat.setPadding(dp(16), dp(8), dp(6), dp(8));
    mHeat.setElevation(dp(10));
    mHeat.setVisibility(GONE);
    mHeat.setBackground(MotoColors.rounded(0xFFFFB300, dp(22)));
    mHeatText = text(15, true);
    mHeatText.setTextColor(0xFF2B1D00);
    mHeat.addView(mHeatText);
    TextView heatClose = text(18, true);
    heatClose.setText("\u2715");
    heatClose.setTextColor(0xFF2B1D00);
    heatClose.setGravity(Gravity.CENTER);
    heatClose.setOnClickListener(v -> {
      mHeatDismissed = true;
      mHeat.setVisibility(GONE);
    });
    LayoutParams closeLp = new LayoutParams(dp(40), dp(40));
    closeLp.leftMargin = dp(8);
    mHeat.addView(heatClose, closeLp);
    mBanner = new LinearLayout(activity);
    mBanner.setOrientation(HORIZONTAL);
    mBanner.setGravity(Gravity.CENTER_VERTICAL);
    mBanner.setPadding(dp(18), dp(12), dp(14), dp(14));
    mBannerIcon = new ImageView(activity);
    mBannerIcon.setVisibility(GONE);
    LayoutParams bannerIconLp = new LayoutParams(dp(40), dp(40));
    bannerIconLp.rightMargin = dp(14);
    mBanner.addView(mBannerIcon, bannerIconLp);
    LinearLayout bannerText = new LinearLayout(activity);
    bannerText.setOrientation(VERTICAL);
    mBanner.addView(bannerText, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    mBanner.setElevation(dp(14));
    mBanner.setVisibility(GONE);
    mBannerApp = text(13, true);
    mBannerApp.setSingleLine(true);
    bannerText.addView(mBannerApp);
    mBannerTitle = text(18, true);
    mBannerTitle.setSingleLine(true);
    mBannerTitle.setEllipsize(TextUtils.TruncateAt.END);
    bannerText.addView(mBannerTitle);
    mBannerText = text(15, false);
    mBannerText.setMaxLines(2);
    mBannerText.setEllipsize(TextUtils.TruncateAt.END);
    bannerText.addView(mBannerText);
    mBannerAction = new TextView(activity);
    mBannerAction.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
    mBannerAction.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    mBannerAction.setTextColor(0xFFFFFFFF);
    mBannerAction.setGravity(Gravity.CENTER);
    mBannerAction.setPadding(dp(22), 0, dp(22), 0);
    mBannerAction.setVisibility(GONE);
    mBannerAction.setOnClickListener(v -> runBannerAction());
    mBannerLater = new TextView(activity);
    mBannerLater.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
    mBannerLater.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    mBannerLater.setGravity(Gravity.CENTER);
    mBannerLater.setPadding(dp(22), 0, dp(22), 0);
    mBannerLater.setText("Later");
    mBannerLater.setVisibility(GONE);
    mBannerLater.setOnClickListener(v -> {
      mHandler.removeCallbacks(mHideBanner);
      hideBanner();
    });
    LayoutParams laterLp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
    laterLp.leftMargin = dp(12);
    mBanner.addView(mBannerLater, laterLp);
    LayoutParams actionLp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
    actionLp.leftMargin = dp(12);
    mBanner.addView(mBannerAction, actionLp);
    mBanner.setOnClickListener(v -> {
      if (mBannerActionRun != null)
      {
        runBannerAction();
        return;
      }
      mHandler.removeCallbacks(mHideBanner);
      mHideBanner.run();
    });
    mFuel = new ImageView(activity);
    mFuel.setImageResource(R.drawable.ic_moto_fuel);
    mFuel.setPadding(dp(14), dp(14), dp(14), dp(14));
    mFuel.setElevation(dp(6));
    mFuel.setContentDescription("Nearest gas station");
    mFuel.setOnClickListener(v -> searchFuel());
    mSaveDest = new TextView(activity);
    mSaveDest.setText("＋ Stop");
    mSaveDest.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
    mSaveDest.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    mSaveDest.setGravity(Gravity.CENTER);
    mSaveDest.setTextColor(0xFFFFFFFF);
    mSaveDest.setVisibility(GONE);
    mSaveDest.setOnClickListener(v -> mPanels.openAddStop());
    mNavBox.addView(bottomRow,
                    new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mNavBox.setVisibility(GONE);
    // Shrinks evenly when the next-stop line leaves too little room for the turn row.
    mInfoCard.addView(new MotoFit(activity, mNavBox),
                      new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                  ViewGroup.LayoutParams.MATCH_PARENT));
    LinearLayout.LayoutParams infoLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, kHomeInfoWeight);
    mSide.addView(mInfoCard, infoLp);

    Typeface condensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    mCondensed = condensed;
    mMediaBox = new LinearLayout(activity);
    mMediaBox.setOrientation(VERTICAL);
    mMediaBox.setPadding(dp(20), dp(16), dp(20), dp(8));
    mPager = new MotoPager(activity);

    LinearLayout music = new LinearLayout(activity);
    music.setOrientation(VERTICAL);
    music.setPadding(0, 0, 0, 0);
    mArt = new ImageView(activity);
    mArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
    mArt.setVisibility(GONE);
    mArtScrim = new View(activity);
    mArtScrim.setVisibility(GONE);
    mTitle = text(19, true);
    mTitle.setTypeface(condensed);
    mTitle.setSingleLine(true);
    mTitle.setEllipsize(TextUtils.TruncateAt.END);
    mArtist = text(13, false);
    mArtist.setSingleLine(true);
    mArtist.setEllipsize(TextUtils.TruncateAt.END);
    // CJK and emoji fallback fonts would make a line taller and push the controls out of the card.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
    {
      mTitle.setFallbackLineSpacing(false);
      mArtist.setFallbackLineSpacing(false);
    }
    mTitle.setGravity(Gravity.CENTER_VERTICAL);
    mArtist.setGravity(Gravity.CENTER_VERTICAL);
    music.addView(mTitle, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)));
    music.addView(mArtist, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)));
    mTitle.setOnClickListener(v -> {
      if (!mMediaAccess)
        runUnlocked(() -> MotoApps.start(mActivity, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
    });
    android.widget.FrameLayout track = new android.widget.FrameLayout(activity);
    mProgressTrack = track;
    mProgressFill = new View(activity);
    mProgressFill.setPivotX(0f);
    track.addView(mProgressFill, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                             ViewGroup.LayoutParams.MATCH_PARENT));
    LayoutParams trackLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
    trackLp.topMargin = dp(8);
    music.addView(track, trackLp);
    music.addView(new View(activity), new LayoutParams(1, 0, 1f));
    LinearLayout controls = new LinearLayout(activity);
    controls.setOrientation(HORIZONTAL);
    controls.setGravity(Gravity.CENTER);
    controls.setPadding(0, dp(6), 0, 0);
    mPrev = roundButton(R.drawable.ic_moto_prev, 40);
    mPrev.setOnClickListener(v -> mMedia.previous());
    controls.addView(mPrev, new LayoutParams(dp(40), dp(40)));
    mPlay = roundButton(R.drawable.ic_moto_play, 50);
    mPlay.setOnClickListener(v -> mMedia.playPause());
    controls.addView(mPlay, margins(new LayoutParams(dp(50), dp(50)), 28));
    mNext = roundButton(R.drawable.ic_moto_next, 40);
    mNext.setOnClickListener(v -> mMedia.next());
    controls.addView(mNext, margins(new LayoutParams(dp(40), dp(40)), 28));
    music.addView(controls, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mPager.addPage(music);
    mMusicPage = music;

    android.widget.ScrollView notif = new android.widget.ScrollView(activity);
    notif.setVerticalScrollBarEnabled(false);
    notif.setOverScrollMode(View.OVER_SCROLL_NEVER);
    mNotifList = new LinearLayout(activity);
    mNotifList.setOrientation(VERTICAL);
    notif.addView(mNotifList,
                  new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mNotifScroll = notif;
    mPager.addPage(notif);

    mMediaBox.addView(mPager, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    mDots = new LinearLayout(activity);
    mDots.setOrientation(HORIZONTAL);
    mDots.setGravity(Gravity.CENTER);
    // Room between the controls and the page dots.
    mDots.setPadding(0, dp(10), 0, dp(2));
    buildDots();
    mMediaBox.addView(mDots,
                      new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mPager.setListener(new MotoPager.Listener() {
      @Override
      public void onPageChanged(int page, boolean byUser)
      {
        if (mPager.getChildAt(page) == mNotifScroll)
          mNotifScroll.scrollTo(0, 0);
        updateDots();
        updateArt();
        touchPager();
      }

      @Override
      public void onInteraction()
      {
        touchPager();
      }
    });
    mMediaCard = new android.widget.FrameLayout(activity);
    mMediaCard.setClipToOutline(true);
    android.widget.FrameLayout.LayoutParams fill = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    mNoArtNote = new ImageView(activity);
    mNoArtNote.setImageResource(R.drawable.ic_moto_music);
    mNoArtNote.setAlpha(0.08f);
    // Top right, clear of the controls.
    android.widget.FrameLayout.LayoutParams noteLp =
        new android.widget.FrameLayout.LayoutParams(dp(64), dp(64), Gravity.END | Gravity.TOP);
    noteLp.topMargin = dp(14);
    noteLp.rightMargin = dp(14);
    mMediaCard.addView(mNoArtNote, noteLp);
    mMediaCard.addView(mArt, fill);
    mMediaCard.addView(mArtScrim, new android.widget.FrameLayout.LayoutParams(fill));
    mMediaCard.addView(mMediaBox, new android.widget.FrameLayout.LayoutParams(fill));
    LinearLayout.LayoutParams mediaLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    mediaLp.topMargin = gap();
    mSide.addView(mMediaCard, mediaLp);
    LinearLayout.LayoutParams statusLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
    statusLp.topMargin = gap();
    mSide.addView(mStatus, statusLp);
    mWeather = MotoLinkServer.get(activity).getWeather();
    renderNotifs();

    mDock = new LinearLayout(activity);
    mDock.setOrientation(VERTICAL);
    mDock.setGravity(Gravity.CENTER_HORIZONTAL);
    addView(mDock, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    addView(new View(activity), new LayoutParams(1, 0, 1f));
    addView(mMic, new LayoutParams(dp(46), dp(46)));

    mApps = roundButton(R.drawable.ic_moto_apps, 46);
    mApps.setContentDescription("Apps");
    mApps.setOnClickListener(v -> {
      if (mRiding)
        toast("Apps are locked while riding");
      else
        runUnlocked(this::openDrawer);
    });

    LayoutParams appsLp = new LayoutParams(dp(46), dp(46));
    appsLp.topMargin = dp(12);
    addView(mApps, appsLp);
    buildDock();

    mSearchBox = new LinearLayout(activity);
    mSearchBox.setOrientation(HORIZONTAL);
    mSearchBox.setGravity(Gravity.CENTER_VERTICAL);
    mSearchBox.setPadding(dp(16), 0, dp(16), 0);
    mSearchBox.setElevation(dp(6));
    mSearchIcon = icon(R.drawable.ic_search);
    mSearchBox.addView(mSearchIcon, new LayoutParams(dp(24), dp(24)));
    mSearchHint = text(16, false);
    mSearchHint.setText("Search places or addresses");
    mSearchHint.setSingleLine(true);
    mSearchHint.setEllipsize(TextUtils.TruncateAt.END);
    mSearchHint.setPadding(dp(12), 0, dp(8), 0);
    mSearchBox.addView(mSearchHint, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    mSearchBox.setOnClickListener(v -> {
      if (mActivity.getMotoPendingEnd() != null)
        mActivity.cancelMotoPending();
      else if (mRiding)
        runUnlocked(this::startVoice);
      else
        mActivity.showSearch("");
    });
    mActivity.setMotoPendingListener(this::updatePending);

    applyColors();
    updateClock();
    updateSpeed();
    updateBattery();
  }

  public static void onRoutePlanChanged()
  {
    if (sBar != null)
      sBar.mHandler.post(() -> {
        sBar.mPanels.refresh();
        sBar.updateFocus();
      });
  }

  public static boolean openSearch(@Nullable String query)
  {
    if (sBar == null)
      return false;
    sBar.mPanels.openSearch(query);
    return true;
  }

  @NonNull
  private MotoPanels.Host panelHost()
  {
    return new MotoPanels.Host() {
      @NonNull
      @Override
      public MotoColors colors()
      {
        return mColors;
      }

      @Override
      public void onPanelModeChanged()
      {
        boolean screen = mPanels.isScreen();
        setVisibility(screen || RoutingController.get().isNavigating() ? GONE : VISIBLE);
        mHandler.post(MotoBar.this::applyStage);
        mPanels.mHeader.setVisibility(screen ? VISIBLE : GONE);
        updateFocus();
      }

      @Override
      public void navigateToSaved(@NonNull MotoPlaces.Place place)
      {
        navigateToPlace(place);
      }

      @Override
      public void openMenu()
      {
        openDrawer();
        mActivity.overridePendingTransition(R.anim.moto_pop_in, R.anim.moto_pop_out);
      }

      @Override
      public void savePlace(@NonNull String title, double lat, double lon)
      {
        askNickname("Save place", title, lat, lon);
      }
    };
  }

  private float mStage;
  @Nullable
  private View mPills;
  @Nullable
  private android.animation.ValueAnimator mStageAnim;

  int gap()
  {
    return dp(8);
  }

  private static final int kTurnTile = 0xFF2FA36B;
  // Home: the weather card is a glance, so it gets a bit less than the music card.
  private static final float kHomeInfoWeight = 0.85f;
  private TextView[] mNavLabels;

  @NonNull
  private LinearLayout navColumn(int gravity)
  {
    LinearLayout col = new LinearLayout(getContext());
    col.setOrientation(VERTICAL);
    col.setGravity(gravity);
    return col;
  }

  private int infoBackground()
  {
    if (!RoutingController.get().isNavigating())
      return mColors.card;
    return Color.luminance(mColors.card) < 0.5f ? 0xFF1F3B2C : 0xFFE6F4EC;
  }

  // Width of the side column (widgets, or a panel in their place), inside the map card's coordinates.
  private int sideWidth()
  {
    return mMapCard == null ? 0 : Math.round(mMapCard.getWidth() * 0.36f);
  }

  // Search gets a wider panel than the others: result rows need the room. Kept while the panel slides out.
  private int mPanelWidth;

  private int mapLeft()
  {
    return (mFocus ? mPanelWidth : sideWidth()) + gap();
  }

  // Right edge of the open panel during the slide; the map's left edge follows it.
  private int panelRight(float f)
  {
    int side = sideWidth();
    return Math.round(side + (mPanelWidth - side) * f);
  }

  // Width of the rail lying over the map card's right side, 0 while it is hidden.
  private int railCover()
  {
    return getVisibility() == VISIBLE ? getWidth() : 0;
  }

  private int mapRight()
  {
    return mMapCard.getWidth() - railCover();
  }

  private void applyStage()
  {
    if (mMapCard == null || mMapCard.getWidth() == 0)
      return;
    int side = sideWidth();
    if (mFocus || mPanelWidth == 0)
      mPanelWidth = mFocus && mPanels.mode() == MotoPanels.Mode.SEARCH ? Math.round(mMapCard.getWidth() * 0.46f) : side;
    for (View v : new View[] {mSide, mPanels.mRoot})
    {
      int w = v == mSide ? side : mPanelWidth;
      ViewGroup.LayoutParams lp = v.getLayoutParams();
      if (lp != null && lp.width != w)
      {
        lp.width = w;
        v.setLayoutParams(lp);
      }
    }
    int left = mapLeft();
    int rail = railCover();
    setMargins(mListen, left, rail);
    setMargins(mLoader, left, rail);
    setMargins(mPanels.mPopup, left, rail);
    setMargins(mActivity.findViewById(R.id.navigation_frame), left, rail);
    setMargins(mActivity.findViewById(R.id.map_buttons), 0, rail);
    mActivity.updateCompassOffset(-1, rail);
    setMargins(mGpsPill, left + dp(12), 0);
    setMargins(mPills, left + dp(12), 0);
    setMargins(mFloatNav, left + dp(12), 0);
    // The map download popup is centred in a RelativeLayout, where margins don't move it: shift it instead.
    View downloader = mActivity.findViewById(R.id.onmap_downloader);
    if (downloader != null)
      downloader.setTranslationX((left - rail) / 2f);
    if (mSearchLp != null && mFuelLp != null)
    {
      int width = Math.min(dp(SEARCH_WIDTH_DP), mapRight() - left - dp(12 + 10 + 54 + 12));
      if (mSearchLp.leftMargin != left + dp(12) || mSearchLp.width != width)
      {
        mSearchLp.leftMargin = left + dp(12);
        mSearchLp.width = width;
        mSearchBox.setLayoutParams(mSearchLp);
        mFuelLp.leftMargin = left + dp(12) + width + dp(10);
        mFuel.setLayoutParams(mFuelLp);
      }
    }
    drawStage(mStage);
    applyVisibleRect();
  }

  private void setMargins(@Nullable View v, int left, int right)
  {
    if (v == null || !(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams lp))
      return;
    if (lp.leftMargin != left || lp.rightMargin != right)
    {
      lp.leftMargin = left;
      lp.rightMargin = right;
      v.setLayoutParams(lp);
    }
  }

  // f = 0: widgets in the side column; f = 1: a panel in their place. The map never moves.
  private void drawStage(float f)
  {
    mStage = f;
    int side = sideWidth();
    int right = panelRight(f);
    float panelLeft = right * (1f - f);
    mMapMask.setHoles(panelLeft, f > 0f ? right : panelLeft, right + gap(), mapRight());
    mPanels.mRoot.setTranslationX(panelLeft);
    // The part of the sliding panel still over the map must not show: the map hole in the mask would reveal it.
    int shown = Math.round(right - panelLeft);
    mPanels.mRoot.setClipBounds(f >= 1f ? null : new android.graphics.Rect(0, 0, shown, mPanels.mRoot.getHeight()));
    mSide.setTranslationX(-side * f);
    mSide.setAlpha(1f - f);
    if (mPills != null)
    {
      boolean navigating = RoutingController.get().isNavigating();
      mPills.setAlpha(1f - f);
      mPills.setVisibility(!navigating ? GONE : f > 0.02f ? INVISIBLE : VISIBLE);
      mEndBox.setAlpha(1f - f);
      mEndBox.setVisibility(f > 0.02f ? INVISIBLE : VISIBLE);
    }
    mFloatNav.setAlpha(f);
    mFloatNav.setVisibility(f > 0.02f && RoutingController.get().isNavigating() ? VISIBLE : GONE);
  }

  private void applyVisibleRect()
  {
    applyVisibleRect(mFocus);
  }

  // The stock place page and search reset the visible rect to the whole screen width, but the map card
  // ends at the side cards. @return true when Moto Nav is shown and applied its own rect instead.
  public static boolean applyVisibleRectIfShown()
  {
    MotoBar bar = sBar;
    if (bar == null || bar.mMapCard == null || bar.mMapCard.getHeight() == 0)
      return false;
    bar.applyVisibleRect();
    return true;
  }

  private void applyVisibleRect(boolean focus)
  {
    int h = mMapCard == null ? 0 : mMapCard.getHeight();
    if (h == 0)
      return;
    app.organicmaps.sdk.Framework.nativeSetVisibleRect(mapLeft(), 0, mapRight(), h);
  }

  // Jumps to the end of the panel slide-in instead of animating it.
  private void snapStage()
  {
    if (!mFocus || mMapCard == null)
      return;
    if (mStageAnim != null)
      mStageAnim.cancel();
    drawStage(1f);
    mSide.setVisibility(INVISIBLE);
  }

  private void updateFocus()
  {
    RoutingController rc = RoutingController.get();
    boolean want = mPanels.isOpen();
    if (want == mFocus || mMapCard == null)
      return;
    mFocus = want;
    applyStage();
    boolean bar = !want && !rc.isNavigating();
    mSearchBox.setVisibility(bar ? VISIBLE : GONE);
    mFuel.setVisibility(bar ? VISIBLE : GONE);
    // Zoom and location buttons hide while a panel is open, as in the spec; navigation keeps them hidden.
    View zoom = mActivity.findViewById(R.id.zoom_buttons_container);
    if (zoom != null)
      zoom.setVisibility(bar && !mRiding ? VISIBLE : GONE);
    updatePositionButton();
    updateGpsPill();
    if (mStageAnim != null)
      mStageAnim.cancel();
    mSide.setVisibility(VISIBLE);
    applyVisibleRect(want);
    mStageAnim = android.animation.ValueAnimator.ofFloat(mStage, want ? 1f : 0f);
    mStageAnim.setDuration(260L);
    mStageAnim.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
    mStageAnim.addUpdateListener(a -> drawStage((float) a.getAnimatedValue()));
    mStageAnim.addListener(new android.animation.AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd(android.animation.Animator animation)
      {
        if (mStage >= 1f)
          mSide.setVisibility(INVISIBLE);
      }
    });
    mStageAnim.start();
  }

  private void stylePanels()
  {
    for (int id :
         new int[] {R.id.search_container_fragment, R.id.routing_container, R.id.place_page_container_fragment})
    {
      View v = mActivity.findViewById(id);
      if (v != null && v.getVisibility() != GONE)
        v.setVisibility(GONE);
    }
  }

  void setInsets(int top, int right, int bottom)
  {
    setPadding(dp(4), gap() + top, gap() + right, gap() + bottom);
  }

  private void runUnlocked(@NonNull Runnable action)
  {
    KeyguardManager km = mActivity.getSystemService(KeyguardManager.class);
    if (km == null || !km.isKeyguardLocked() || Build.VERSION.SDK_INT < Build.VERSION_CODES.O)
    {
      action.run();
      return;
    }
    km.requestDismissKeyguard(mActivity, new KeyguardManager.KeyguardDismissCallback() {
      @Override
      public void onDismissSucceeded()
      {
        action.run();
      }
    });
  }

  int dp(int value)
  {
    return Math.round(
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
  }

  @NonNull
  private LayoutParams margins(@NonNull LayoutParams lp, int left)
  {
    lp.leftMargin = dp(left);
    return lp;
  }

  @NonNull
  private TextView text(int sp, boolean bold)
  {
    TextView t = new TextView(getContext());
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTypeface(Typeface.create(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL));
    t.setFontFeatureSettings("tnum");
    t.setIncludeFontPadding(false);
    return t;
  }

  @NonNull
  private ImageView icon(int res)
  {
    ImageView v = new ImageView(getContext());
    v.setImageResource(res);
    return v;
  }

  @NonNull
  private ImageView roundButton(int res, int size)
  {
    ImageView v = icon(res);
    int pad = Math.round(dp(size) * 0.22f);
    v.setPadding(pad, pad, pad, pad);
    v.setScaleType(ImageView.ScaleType.FIT_CENTER);
    return v;
  }

  private void applyColors()
  {
    MotoColors c = mColors;
    setBackgroundColor(c.screen);
    mMapMask.setColor(c.screen);
    mLoader.setBackground(MotoColors.rounded(c.card, dp(28)));
    mLoaderSpinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(c.accent));
    mLoaderText.setTextColor(c.text);
    mGpsPill.setBackground(MotoColors.rounded(c.background, dp(12)));
    mLoaderCancel.setTextColor(c.text);
    mLoaderCancel.setBackground(MotoColors.rounded(c.surfaceHigh, dp(20)));
    renderWeather();
    renderNotifs();
    updateDots();
    mClock.setTextColor(c.text);
    mDate.setTextColor(c.textDim);
    mSpeedUnit.setTextColor(c.textDim);
    mSide.setBackgroundColor(c.screen);
    mInfoCard.setBackground(MotoColors.rounded(infoBackground(), dp(24)));
    updateMediaCardBackground();
    mWxNav.setColors(c);
    mDivider.setBackgroundColor(c.surfaceHigh);
    mVDivider.setBackgroundColor(c.surfaceHigh);
    mNavSpeedUnit.setTextColor(c.textDim);
    mEtaTime.setTextColor(c.text);
    mEndNav.setBackground(MotoColors.oval(c.bad));
    if (mRoot != null)
      mRoot.setBackgroundColor(c.screen);
    mTurnDist.setTextColor(c.text);
    mNextStreet.setTextColor(c.text);
    mEta.setTextColor(c.textDim);
    mPlay.setBackground(MotoColors.oval(c.accent));
    mPlay.setColorFilter(c.onAccent);
    styleDock();
    mApps.setBackground(MotoColors.oval(c.surfaceHigh));
    mApps.setColorFilter(c.accent);
    mMic.setBackground(MotoColors.oval(c.accent));
    mMic.setColorFilter(c.onAccent);
    mStatusMic.setBackground(MotoColors.oval(c.accent));
    mStatusMic.setColorFilter(c.onAccent);
    mSaveDest.setBackground(MotoColors.rounded(c.card, dp(23)));
    mSaveDest.setTextColor(c.text);
    mFloatNav.setBackground(MotoColors.rounded(Color.luminance(c.card) < 0.5f ? 0xF21F3B2C : 0xF2E6F4EC, dp(16)));
    mFloatDist.setTextColor(Color.luminance(c.card) < 0.5f ? 0xFFFFFFFF : 0xFF000000);
    mFloatStreet.setTextColor(Color.luminance(c.card) < 0.5f ? 0xFFFFFFFF : 0xFF000000);
    mSearchBox.setBackground(MotoColors.rounded(c.background, dp(27)));
    mFuel.setBackground(MotoColors.oval(c.background));
    styleBanner();
    mFuel.setColorFilter(c.accent);
    updatePending();
    updateBattery();
    updateSpeed();
    updateMedia(null, null);
    updateArt();
  }

  @Override
  protected void onConfigurationChanged(Configuration newConfig)
  {
    super.onConfigurationChanged(newConfig);
    mColors = MotoColors.of(getContext());
    applyColors();
  }

  private void updateClock()
  {
    Date now = new Date();
    String clock = new SimpleDateFormat("HH:mm", INDONESIA).format(now);
    if (clock.equals(mClock.getText().toString()))
      return;
    mClock.setText(clock);
    // Once a minute: the forecast age, day or night, and the 3 hour expiry of the weather card.
    renderWeather();
    mDate.setText(new SimpleDateFormat("EEE d MMM", INDONESIA).format(now));
  }

  private void updateBattery()
  {
    boolean low = mBatteryPercent >= 0 && mBatteryPercent <= 20 && !mPlugged;
    mBatteryIcon.setImageResource(mPlugged ? R.drawable.ic_moto_bolt : R.drawable.ic_moto_battery);
    mBatteryIcon.setColorFilter(mPlugged ? mColors.ok : low ? mColors.bad : mColors.textDim);
    mBatteryText.setTextColor(low ? mColors.bad : mColors.textDim);
    mBatteryText.setText(mBatteryPercent >= 0 ? mBatteryPercent + "%" : "--");
    updatePhoneStatus();
  }

  private void updatePhoneStatus()
  {
    MotoLinkServer link = MotoLinkServer.get(mActivity);
    boolean connected = link.isLinked();
    int level = link.getPhoneBattery();
    boolean low = connected && level >= 0 && level <= 20 && !link.isPhoneCharging();
    int dim = (mColors.textDim & 0x00FFFFFF) | 0x55000000;
    mPhoneIcon.setColorFilter(!connected ? dim : link.isFinding() ? mColors.accent : low ? mColors.bad : mColors.ok);
    mPhoneText.setTextColor(low ? mColors.bad : mColors.textDim);
    mPhoneText.setText(connected && level >= 0 ? level + "%" : "");
    mPhoneText.setVisibility(connected && level >= 0 ? VISIBLE : GONE);
    mPhoneIcon.setVisibility(connected ? VISIBLE : GONE);
    int signal = connected ? link.getPhoneSignal() : -1;
    mSignal.set(signal, mColors.textDim);
    mSignalIcon.setVisibility(signal >= 0 ? VISIBLE : GONE);
    mSignalText.setTextColor(mColors.textDim);
    mSignalText.setText(link.getPhoneNet());
    mSignalText.setVisibility(signal >= 0 && !link.getPhoneNet().isEmpty() ? VISIBLE : GONE);
  }

  @Nullable
  private android.widget.FrameLayout mFindModal;

  private void showFindBanner()
  {
    if (mFindModal != null)
      return;
    ViewGroup content = mActivity.findViewById(android.R.id.content);
    if (content == null)
      return;
    android.widget.FrameLayout scrim = new android.widget.FrameLayout(mActivity);
    scrim.setBackgroundColor(0x99000000);
    scrim.setClickable(true);
    LinearLayout card = new LinearLayout(mActivity);
    card.setOrientation(VERTICAL);
    card.setGravity(Gravity.CENTER_HORIZONTAL);
    card.setPadding(dp(32), dp(28), dp(32), dp(24));
    card.setBackground(MotoColors.rounded(mColors.card, dp(28)));
    ImageView icon = new ImageView(mActivity);
    icon.setImageResource(R.drawable.ic_moto_phone);
    icon.setColorFilter(mColors.accent);
    card.addView(icon, new LayoutParams(dp(56), dp(56)));
    TextView title = text(30, true);
    title.setTypeface(mCondensed);
    title.setTextColor(mColors.text);
    title.setText("Ringing your phone");
    title.setPadding(0, dp(12), 0, dp(4));
    card.addView(title);
    TextView body = text(16, false);
    body.setTextColor(mColors.textDim);
    body.setText("It keeps ringing until you find it");
    card.addView(body);
    TextView found = text(20, true);
    found.setText("Found it");
    found.setTextColor(0xFFFFFFFF);
    found.setGravity(Gravity.CENTER);
    found.setBackground(MotoColors.rounded(mColors.accent, dp(30)));
    found.setOnClickListener(v -> stopFindPhone());
    LayoutParams foundLp = new LayoutParams(dp(260), dp(60));
    foundLp.topMargin = dp(22);
    card.addView(found, foundLp);
    android.widget.FrameLayout.LayoutParams cardLp = new android.widget.FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
    scrim.addView(card, cardLp);
    scrim.setAlpha(0f);
    content.addView(
        scrim, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    scrim.animate().alpha(1f).setDuration(180L).start();
    mFindModal = scrim;
    updatePhoneStatus();
  }

  private void stopFindPhone()
  {
    MotoLinkServer.get(mActivity).setFindPhone(false);
    onPhoneFindStopped();
  }

  private void warnPhoneBattery(int level, boolean charging)
  {
    if (level < 0)
      return;
    if (level > 25 || charging)
      mPhoneLowWarned = false;
    else if (level <= 20 && !mPhoneLowWarned)
    {
      mPhoneLowWarned = true;
      showBanner("Phone battery", "Your phone is at " + level + "%", "Consider charging it", false, 5000L);
    }
  }

  private void updateNav()
  {
    RoutingController rc = RoutingController.get();
    boolean navigating = rc.isNavigating();
    if (mBarsNavMode == null || mBarsNavMode != navigating)
    {
      mBarsNavMode = navigating;
      hideStatusBar();
    }
    app.organicmaps.sdk.routing.RoutingInfo info = navigating ? rc.getCachedRoutingInfo() : null;
    mSearchBox.setVisibility(navigating || mFocus ? GONE : VISIBLE);
    mFuel.setVisibility(navigating || mFocus ? GONE : VISIBLE);
    updateGpsPill();
    mSaveDest.setVisibility(navigating ? VISIBLE : GONE);
    mNavBox.setVisibility(navigating ? VISIBLE : GONE);
    mEndNav.setVisibility(navigating ? VISIBLE : GONE);
    applyNavLayout(navigating);
    View zoom = mActivity.findViewById(R.id.zoom_buttons_container);
    if (zoom != null && (navigating || mRiding))
      zoom.setVisibility(GONE);
    updateIdleCard(navigating);
    if (info == null)
      return;
    if (info.carDirection != null)
    {
      mTurnIcon.setImageResource(info.carDirection.getTurnRes(info.exitNum));
      mFloatTurn.setImageResource(info.carDirection.getTurnRes(info.exitNum));
    }
    mTurnDist.setText(info.distToTurn == null ? "" : info.distToTurn.toString(getContext()));
    mNextStreet.setText(info.nextStreet == null ? "" : info.nextStreet);
    mFloatDist.setText(mTurnDist.getText());
    mFloatStreet.setText(mNextStreet.getText());
    updateNextStop();
    int min = Math.max(0, Math.round(info.totalTimeInSeconds / 60f));
    mEtaTime.setText(min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min");
    String arrive = new SimpleDateFormat("HH:mm", INDONESIA)
                        .format(new Date(System.currentTimeMillis() + info.totalTimeInSeconds * 1000L));
    mEta.setText(info.distToTarget == null ? "" : info.distToTarget.toString(getContext()));
    mArrive.setText(arrive);
  }

  // The first stop ahead that isn't a via point, before the destination.
  private void updateNextStop()
  {
    RouteMarkData[] points = Framework.nativeGetRoutePoints();
    RouteMarkData next = null;
    if (points != null)
      for (RouteMarkData p : points)
        if (p.mPointType == RouteMarkType.Intermediate && !p.mIsPassed && !MotoGpxImport.VIA_TITLE.equals(p.mTitle)
            && (next == null || p.mIntermediateIndex < next.mIntermediateIndex))
          next = p;
    double meters = next == null ? -1 : Framework.nativeGetDistanceToStop(next.mLat, next.mLon);
    if (meters < 0)
    {
      mNextStop.setVisibility(GONE);
      return;
    }
    int icon = MotoStopTypes.icon(MotoStopTypes.fromSymbol(next.mSymbol));
    mNextStopIcon.setImageResource(icon != 0 ? icon : R.drawable.ic_moto_stop_plain);
    String name = next.mTitle == null || next.mTitle.isEmpty() ? "Stop" : next.mTitle;
    String dist = meters < 1000 ? Math.round(meters / 10) * 10 + " m"
                                : String.format(Locale.ROOT, meters < 10_000 ? "%.1f km" : "%.0f km", meters / 1000);
    android.text.SpannableString line = new android.text.SpannableString("Next stop: " + name + " · " + dist);
    line.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, 10, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    mNextStopText.setText(line);
    mNextStop.setVisibility(VISIBLE);
  }

  private void updateLoader()
  {
    RoutingController rc = RoutingController.get();
    boolean waitingGps = mActivity.getMotoPendingEnd() != null;
    boolean building = rc.isMotoAutoStartPending() && !rc.isNavigating();
    // The route panel already says it is finding the route; a second indicator would just repeat it.
    boolean panelShowsIt = mPanels != null && mPanels.mode() == MotoPanels.Mode.ROUTE;
    if ((!waitingGps && !building) || panelShowsIt)
    {
      mLoader.setVisibility(GONE);
      return;
    }
    mLoaderText.setText(waitingGps ? "Waiting for GPS…" : "Calculating route…");
    mLoader.setVisibility(VISIBLE);
  }

  private Boolean mNavLayout;
  private View mMusicPage;

  /// While navigating the music card is exactly as tall as its content and the navigation card takes the rest;
  /// layout weights alone would squeeze the controls. At home both share the column by weight.
  // The home music card is about twice the height it has during navigation: bigger text and controls fill it.
  private void sizeMusic(boolean big)
  {
    mTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 24 : 19);
    mArtist.setTextSize(TypedValue.COMPLEX_UNIT_SP, big ? 15 : 13);
    // Fixed line heights: the card never grows with a tall title.
    mTitle.getLayoutParams().height = dp(big ? 30 : 24);
    mArtist.getLayoutParams().height = dp(big ? 20 : 17);
    mTitle.requestLayout();
    sizeButton(mPrev, big ? 40 : 38, 0);
    sizeButton(mPlay, big ? 48 : 44, big ? 28 : 24);
    sizeButton(mNext, big ? 40 : 38, big ? 28 : 24);
  }

  private void sizeButton(@NonNull ImageView b, int size, int left)
  {
    int pad = Math.round(dp(size) * 0.22f);
    b.setPadding(pad, pad, pad, pad);
    LayoutParams lp = (LayoutParams) b.getLayoutParams();
    lp.width = lp.height = dp(size);
    lp.leftMargin = dp(left);
    b.setLayoutParams(lp);
  }

  private void sizeMediaCard()
  {
    boolean navigating = RoutingController.get().isNavigating();
    LayoutParams lp = (LayoutParams) mMediaCard.getLayoutParams();
    int height = 0;
    if (navigating)
    {
      int w = mMediaBox.getWidth() - mMediaBox.getPaddingLeft() - mMediaBox.getPaddingRight();
      if (w <= 0)
      {
        post(this::sizeMediaCard);
        return;
      }
      int exact = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
      int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
      mMusicPage.measure(exact, free);
      mDots.measure(exact, free);
      height = mMusicPage.getMeasuredHeight() + mDots.getMeasuredHeight() + mMediaBox.getPaddingTop()
             + mMediaBox.getPaddingBottom();
    }
    float weight = navigating ? 0f : 1f;
    if (lp.height == height && lp.weight == weight)
      return;
    lp.height = height;
    lp.weight = weight;
    mMediaCard.setLayoutParams(lp);
  }

  /// Navigation hides the rail (mic moves to the status line), turns the info card green and gives it ~56% of the
  /// column; the music card keeps a minimum height so it never gets squeezed.
  private void applyNavLayout(boolean navigating)
  {
    updateRecentre();
    if (mNavLayout != null && mNavLayout == navigating)
      return;
    mNavLayout = navigating;
    setVisibility(navigating || (mPanels != null && mPanels.isScreen()) ? GONE : VISIBLE);
    mHandler.post(this::applyStage);
    mStatusMic.setVisibility(navigating ? VISIBLE : GONE);
    LayoutParams infoLp = (LayoutParams) mInfoCard.getLayoutParams();
    infoLp.weight = navigating ? 1.3f : kHomeInfoWeight;
    mInfoCard.setLayoutParams(infoLp);
    sizeMusic(!navigating);
    sizeMediaCard();
    mInfoCard.setBackground(MotoColors.rounded(infoBackground(), dp(24)));
    boolean dark = Color.luminance(infoBackground()) < 0.5f;
    int text = navigating ? (dark ? 0xFFFFFFFF : 0xFF000000) : mColors.text;
    mTurnDist.setTextColor(text);
    mNextStreet.setTextColor(text);
    mNextStopText.setTextColor(text);
    mEtaTime.setTextColor(text);
    mArrive.setTextColor(text);
    for (TextView t : mNavLabels)
      t.setTextColor((text & 0x00FFFFFF) | 0xBF000000);
    mDivider.setBackgroundColor((text & 0x00FFFFFF) | 0x22000000);
  }

  private void updateRecentre()
  {
    boolean away = mPositionMode == app.organicmaps.sdk.location.LocationState.NOT_FOLLOW;
    boolean navigating = RoutingController.get().isNavigating();
    mRecentre.setVisibility(away && navigating ? VISIBLE : GONE);
    updatePositionButton();
  }

  /// The core's my-position button: hidden while navigating (Re-centre replaces it), while a panel is open, and
  /// without a GPS fix, where it would only spin; the map centres itself once the first fix arrives.
  private void updatePositionButton()
  {
    View myPosition = mActivity.findViewById(R.id.my_position);
    if (myPosition == null)
      return;
    boolean noFix = mPositionMode == app.organicmaps.sdk.location.LocationState.PENDING_POSITION
                 || mPositionMode == app.organicmaps.sdk.location.LocationState.NOT_FOLLOW_NO_POSITION;
    boolean show = !RoutingController.get().isNavigating() && !mFocus && !noFix;
    myPosition.setVisibility(show ? VISIBLE : GONE);
  }

  private void endNavigation()
  {
    RoutingController.get().cancel();
    mActivity.cancelMotoPending();
    updateNav();
  }

  private void updateSpeed()
  {
    boolean permission = hasLocationPermission();
    boolean fresh = mLocation != null && mFixTime > 0 && SystemClock.elapsedRealtime() - mFixTime < 4000L;
    Location loc = mLocation;
    updateRiding(fresh && loc != null && loc.hasSpeed(), loc != null && loc.hasSpeed() ? loc.getSpeed() * 3.6f : 0f);
    if (fresh && loc != null)
    {
      // A fix without speed is standing still: 0, and "–" only without a fix.
      mSpeed.setText(String.valueOf(loc.hasSpeed() ? Math.round(loc.getSpeed() * 3.6f) : 0));
      mSpeed.setTextColor(mColors.text);
      mNavSpeed.setText(mSpeed.getText());
      mNavSpeed.setTextColor(mColors.text);
    }
    else
    {
      mSpeed.setText("–");
      mSpeed.setTextColor(mColors.textDim);
      mNavSpeed.setText("–");
      mNavSpeed.setTextColor(mColors.textDim);
    }
    int tint = !permission || !mProviderEnabled ? mColors.bad : fresh ? mColors.ok : mColors.warn;
    mGpsIcon.setColorFilter(tint);
    mGpsText.setTextColor(tint);
    String gps = !permission || !mProviderEnabled ? "No GPS"
               : fresh && loc != null ? "GPS · " + mSatsUsed + " sats · ±" + Math.round(loc.getAccuracy()) + " m"
                                      : "GPS searching " + mSatsUsed + "/" + mSatsSeen;
    mGpsLost = !fresh;
    mGpsPill.setText(gps);
    mGpsPill.setTextColor(tint);
    android.graphics.drawable.Drawable gpsIcon = ContextCompat.getDrawable(mActivity, R.drawable.ic_moto_gps);
    if (gpsIcon != null)
    {
      gpsIcon = gpsIcon.mutate();
      gpsIcon.setTint(tint);
      gpsIcon.setBounds(0, 0, dp(16), dp(16));
    }
    mGpsPill.setCompoundDrawablesRelative(gpsIcon, null, null, null);
    updateGpsPill();
    updateIdleCard(RoutingController.get().isNavigating());
    if (!permission)
      mGpsText.setText("GPS · no permission");
    else if (!mProviderEnabled)
      mGpsText.setText("GPS · location off");
    else if (fresh && loc != null)
      mGpsText.setText("GPS · " + mSatsUsed + " sats · ±" + Math.round(loc.getAccuracy()) + " m");
    else
      mGpsText.setText("GPS · searching " + mSatsUsed + "/" + mSatsSeen);
  }

  /// Home screen only: navigation has its own GPS wait indicator and a side panel covers that corner.
  private void updateGpsPill()
  {
    // Home only, and only without a fix: "No GPS" or searching with satellite counts. Navigation has its own wait.
    boolean show = !mFocus && !RoutingController.get().isNavigating() && mGpsLost;
    mGpsPill.setVisibility(show ? VISIBLE : GONE);
  }

  private void updateMedia(@Nullable String title, @Nullable String artist)
  {
    if (!mMediaAccess)
    {
      mTitle.setCompoundDrawablesRelative(null, null, null, null);
      mTitle.setText("Media controls");
      mArtist.setText("Tap to allow notification access");
    }
    else if (title != null)
    {
      mTitle.setCompoundDrawablesRelative(null, null, null, null);
      mTitle.setText(title);
      mArtist.setText(artist == null ? "" : artist);
    }
    else
      showIdleMusic();
    mPlay.setImageResource(mPlaying ? R.drawable.ic_moto_pause : R.drawable.ic_moto_play);
  }

  /// Nothing playing: the last music app and how to resume it, or how to pick one.
  private void showIdleMusic()
  {
    String app = mMedia.lastAppLabel();
    mTitle.setText(app == null ? "Music" : app);
    android.graphics.drawable.Drawable icon = app == null ? null : mMedia.lastAppIcon();
    if (icon != null)
      icon.setBounds(0, 0, dp(24), dp(24));
    mTitle.setCompoundDrawablePadding(dp(8));
    mTitle.setCompoundDrawablesRelative(icon, null, null, null);
    mArtist.setText(app == null ? "Tap ▶ to pick a music app" : "Tap ▶ to resume");
  }

  @Override
  public void onMediaChanged(boolean access, @Nullable String title, @Nullable String artist, boolean playing)
  {
    mMediaAccess = access;
    mPlaying = playing;
    post(this::sizeMediaCard);
    updateMedia(title, artist);
    updateArt();
    tickProgress();
  }

  // Album art fills the music card; text stays white on it, so the scrim darkens bright covers enough.
  private void updateArt()
  {
    if (mColors == null)
      return;
    Bitmap art = mMediaAccess ? mMedia.art() : null;
    if (art != mArtBitmap)
    {
      mArtBitmap = art;
      mArt.setImageBitmap(art);
      mArtScrim.setBackground(art == null ? null : artScrim(art));
    }
    boolean show = art != null && mPager.getPage() == 0;
    updateMediaCardBackground();
    mArt.setVisibility(show ? VISIBLE : GONE);
    mArtScrim.setVisibility(show ? VISIBLE : GONE);
    int fg = show ? 0xFFFFFFFF : mColors.text;
    mTitle.setTextColor(fg);
    mArtist.setTextColor(show ? 0xD9FFFFFF : mColors.textDim);
    for (ImageView b : new ImageView[] {mPrev, mNext})
    {
      b.setBackground(MotoColors.oval(show ? 0x33FFFFFF : mColors.surfaceHigh));
      b.setColorFilter(fg);
    }
    mProgressTrack.setBackground(MotoColors.rounded((fg & 0x00FFFFFF) | 0x33000000, dp(2)));
    mProgressFill.setBackground(MotoColors.rounded(fg, dp(2)));
    updateDots();
  }

  private ImageView mNoArtNote;

  /// Music page without album art: a red-to-slate cover with a faint note, so it still reads as a card.
  /// The notifications page is a plain card. Both get a thin edge against the screen.
  private void updateMediaCardBackground()
  {
    MotoColors c = mColors;
    if (c == null)
      return;
    boolean cover = mPager.getPage() == 0 && mMediaAccess && mMedia.art() == null;
    android.graphics.drawable.GradientDrawable bg;
    if (c.dark)
    {
      bg = cover ? new android.graphics.drawable.GradientDrawable(
                       android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[] {0xFF4A1C22, 0xFF1C222B})
                 : new android.graphics.drawable.GradientDrawable();
      if (!cover)
        bg.setColor(0xFF1C222B);
      bg.setStroke(dp(1), 0x1FFFFFFF);
    }
    else
    {
      // The same brand cover as dark, kept pale so the dark text stays readable.
      bg = cover ? new android.graphics.drawable.GradientDrawable(
                       android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[] {0xFFFBE3E5, 0xFFE6EBF1})
                 : new android.graphics.drawable.GradientDrawable();
      if (!cover)
        bg.setColor(c.card);
      bg.setStroke(dp(1), 0xFFD5DBE2);
    }
    bg.setCornerRadius(dp(24));
    mMediaCard.setBackground(bg);
    mMediaCard.setElevation(c.dark ? 0 : dp(2));
    mNoArtNote.setColorFilter(c.text);
    mNoArtNote.setVisibility(cover ? VISIBLE : GONE);
  }

  @NonNull
  private static android.graphics.drawable.GradientDrawable artScrim(@NonNull Bitmap art)
  {
    double sum = 0;
    try
    {
      Bitmap small = Bitmap.createScaledBitmap(art, 16, 16, true);
      // The text sits on the upper half of the card.
      for (int y = 0; y < 9; y++)
        for (int x = 0; x < 16; x++)
          sum += luminance(small.getPixel(x, y));
      sum /= 16 * 9;
    }
    catch (RuntimeException e)
    {
      sum = 1;
    }
    // White text reaches 4.5:1 once the background under it is at most ~0.18 relative luminance.
    double top = Math.max(0.45, Math.min(0.85, 1 - 0.18 / Math.max(sum, 0.01)));
    double bottom = Math.min(0.9, top + 0.15);
    return new android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {(int) Math.round(top * 255) << 24, (int) Math.round(bottom * 255) << 24});
  }

  private static double luminance(int color)
  {
    double r = channel((color >> 16) & 0xFF);
    double g = channel((color >> 8) & 0xFF);
    double b = channel(color & 0xFF);
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  }

  private static double channel(int c)
  {
    double v = c / 255.0;
    return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
  }

  private void tickProgress()
  {
    mHandler.removeCallbacks(mProgressTick);
    float p = mMediaAccess ? mMedia.progress() : -1f;
    mProgressTrack.setVisibility(p < 0 ? INVISIBLE : VISIBLE);
    if (p >= 0)
      mProgressFill.setScaleX(p);
    if (mPlaying && p >= 0 && isAttachedToWindow())
      mHandler.postDelayed(mProgressTick, 1000);
  }

  @Nullable
  private static Boolean sForcedDark;

  private void syncForcedTheme()
  {
    String forced = mActivity.getSharedPreferences("moto", Context.MODE_PRIVATE).getString("forced_theme", "auto");
    Boolean want = "dark".equals(forced) ? Boolean.TRUE : "light".equals(forced) ? Boolean.FALSE : null;
    if (want == null ? sForcedDark == null : want.equals(sForcedDark))
      return;
    sForcedDark = want;
    if (want != null)
      applyLightTheme(want);
    else
    {
      cancelPendingTheme();
      mLightDark = null;
      mLastSunCheck = 0;
      if (!Float.isNaN(mLastLux))
        onLux(mLastLux);
    }
  }

  private void onLux(float lux)
  {
    mLastLux = lux;
    if (!mLightSensorOk && lux > LIGHT_LUX)
      markLightSensorOk();
    if (sForcedDark != null)
    {
      if (!sForcedDark.equals(mLightDark))
        applyLightTheme(sForcedDark);
      return;
    }
    if (!mLightSensorOk)
      return;
    Boolean want = lux < DARK_LUX ? Boolean.TRUE : lux > LIGHT_LUX ? Boolean.FALSE : null;
    if (want == null || want.equals(mLightDark))
    {
      cancelPendingTheme();
      return;
    }
    if (mLightDark == null)
    {
      applyLightTheme(want);
      return;
    }
    // A light sensor reports only changes, so a steady new level must switch the theme without another event.
    if (!want.equals(mPendingDark))
    {
      cancelPendingTheme();
      mPendingDark = want;
      mHandler.postDelayed(mApplyPendingTheme, THEME_DELAY_MS);
    }
  }

  private void markLightSensorOk()
  {
    mLightSensorOk = true;
    mActivity.getSharedPreferences("moto", Context.MODE_PRIVATE).edit().putBoolean(KEY_LIGHT_SENSOR_OK, true).apply();
    applyFullBrightness(false);
  }

  private void updateSunTheme()
  {
    long now = SystemClock.elapsedRealtime();
    if (mLightSensorOk || (mLastSunCheck != 0 && now - mLastSunCheck < SUN_CHECK_MS))
      return;
    Location loc =
        mLocation != null ? mLocation : MwmApplication.from(mActivity).getLocationHelper().getSavedLocation();
    if (loc == null)
      return;
    mLastSunCheck = now;
    boolean day = app.organicmaps.sdk.Framework.nativeIsDayTime(System.currentTimeMillis() / 1000, loc.getLatitude(),
                                                                loc.getLongitude());
    applyFullBrightness(day);
    if (sForcedDark == null && !Boolean.valueOf(!day).equals(mLightDark))
      applyLightTheme(!day);
  }

  private void applyFullBrightness(boolean full)
  {
    WindowManager.LayoutParams lp = mActivity.getWindow().getAttributes();
    float want = full ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                      : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
    if (lp.screenBrightness == want)
      return;
    lp.screenBrightness = want;
    mActivity.getWindow().setAttributes(lp);
  }

  private void cancelPendingTheme()
  {
    mPendingDark = null;
    mHandler.removeCallbacks(mApplyPendingTheme);
  }

  private void applyLightTheme(boolean dark)
  {
    cancelPendingTheme();
    mLightDark = dark;
    ThemeSwitcher.INSTANCE.setMotoDark(dark);
    mActivity.syncMotoTheme();
  }

  private void updatePending()
  {
    MapObject end = mActivity.getMotoPendingEnd();
    if (end == null && mRiding)
    {
      mSearchHint.setText("Riding · tap to say a destination");
      mSearchHint.setTextColor(mColors.text);
      mSearchIcon.setImageResource(R.drawable.ic_moto_mic);
      mSearchIcon.setColorFilter(mColors.accent);
    }
    else if (end == null)
    {
      mSearchHint.setText("Search places or addresses");
      mSearchHint.setTextColor(mColors.textDim);
      mSearchIcon.setImageResource(R.drawable.ic_search);
      mSearchIcon.setColorFilter(mColors.textDim);
    }
    else
    {
      mSearchHint.setText("Waiting for GPS → " + end.getName());
      mSearchHint.setTextColor(mColors.text);
      mSearchIcon.setImageResource(R.drawable.ic_moto_gps);
      mSearchIcon.setColorFilter(mColors.warn);
    }
  }

  private boolean hasLocationPermission()
  {
    return ContextCompat.checkSelfPermission(getContext(), Manifest.permission.ACCESS_FINE_LOCATION)
 == PackageManager.PERMISSION_GRANTED;
  }

  @SuppressLint("MissingPermission")
  private void startLocation()
  {
    if (mLocationRunning || !hasLocationPermission() || mLocationManager == null)
      return;
    mProviderEnabled = mLocationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
    mLocationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, mLocationListener,
                                            Looper.getMainLooper());
    mGnssRegistered = mLocationManager.registerGnssStatusCallback(mGnssCallback, mHandler);
    mLocationRunning = true;
  }

  private void stopLocation()
  {
    if (!mLocationRunning || mLocationManager == null)
      return;
    mLocationManager.removeUpdates(mLocationListener);
    if (mGnssRegistered)
      mLocationManager.unregisterGnssStatusCallback(mGnssCallback);
    mGnssRegistered = false;
    mLocationRunning = false;
  }

  @Override
  public void onStart(@NonNull LifecycleOwner owner)
  {
    ContextCompat.registerReceiver(getContext(), mBatteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                                   ContextCompat.RECEIVER_NOT_EXPORTED);
    startLocation();
    if (mSensorManager != null && mLightSensor != null)
      mSensorManager.registerListener(mLightListener, mLightSensor, SensorManager.SENSOR_DELAY_NORMAL);
    mMedia.setListener(this);
    mMedia.start();
    MotoAsr.warmUp(mActivity);
    MotoLinkServer.get(mActivity).start();
    MotoLinkServer.get(mActivity).setPhoneListener(this);
    MotoMediaListener.setListener(this);
    mLastSunCheck = 0;
    mHandler.post(mTicker);
    mHandler.post(mLoaderPoll);
  }

  @Override
  public void onPause(@NonNull LifecycleOwner owner)
  {
    MotoCallRedirect.setTrigger(null);
  }

  @Override
  public void onResume(@NonNull LifecycleOwner owner)
  {
    hideStatusBar();
    syncForcedTheme();
    MotoCallRedirect.install(mActivity);
    if (MotoLinkServer.get(mActivity).isFinding())
      showFindBanner();
    MotoCallRedirect.setTrigger(() -> runUnlocked(this::startVoice));
    if (MotoCallRedirect.consumePendingVoice())
      mHandler.postDelayed(() -> runUnlocked(this::startVoice), 400L);
    if (!MotoApps.dock(mActivity).equals(mDockItems))
      buildDock();
    // Menu screens are set up before the first frame, so the home screen never shows on the way in.
    if (MENU_PLACES.equals(sMenuAction) || MENU_TRIPS.equals(sMenuAction))
      runMenuAction();
    else if (sMenuAction != null)
      mHandler.post(this::runMenuAction);
    if (!sSetupReminded)
    {
      sSetupReminded = true;
      mHandler.postDelayed(this::remindSetup, 4000L);
    }
  }

  private void remindSetup()
  {
    if (mRiding || RoutingController.get().isNavigating() || mActivity.isFinishing())
      return;
    int left = MotoSetup.missingRequired(mActivity);
    if (left <= 0)
      return;
    showBanner("RYDNEX", "Finish setting up", left + (left == 1 ? " step" : " steps") + " left in Settings", false,
               10_000L, "Open", () -> mActivity.startActivity(new Intent(mActivity, MotoSettingsActivity.class)));
  }

  private void autoRecenter()
  {
    long now = SystemClock.elapsedRealtime();
    if (now - mLastRecenter < 10_000L || now - mLastMapTouch < 10_000L)
      return;
    mLastRecenter = now;
    RoutingController rc = RoutingController.get();
    if (rc.isNavigating() || rc.isPlanning() || !mActivity.hasWindowFocus())
      return;
    if (mSearchBox.getVisibility() != VISIBLE || mActivity.getMotoPendingEnd() != null)
      return;
    // Heading up, like in navigation: not-follow -> follow -> follow-and-rotate.
    int mode = app.organicmaps.sdk.location.LocationState.getMode();
    if (mode == app.organicmaps.sdk.location.LocationState.NOT_FOLLOW)
      app.organicmaps.sdk.location.LocationState.nativeSwitchToNextMode();
    if (mode == app.organicmaps.sdk.location.LocationState.NOT_FOLLOW
        || mode == app.organicmaps.sdk.location.LocationState.FOLLOW)
      app.organicmaps.sdk.location.LocationState.nativeSwitchToNextMode();
  }

  private void enforceBars()
  {
    if (!mActivity.hasWindowFocus())
      return;
    WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(mActivity.getWindow().getDecorView());
    if (insets == null)
      return;
    if (insets.isVisible(WindowInsetsCompat.Type.statusBars())
        || insets.isVisible(WindowInsetsCompat.Type.navigationBars()))
      hideStatusBar();
  }

  private void hideStatusBar()
  {
    WindowInsetsControllerCompat c =
        WindowCompat.getInsetsController(mActivity.getWindow(), mActivity.getWindow().getDecorView());
    c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    c.hide(WindowInsetsCompat.Type.systemBars());
  }

  @Override
  public void onDestroy(@NonNull LifecycleOwner owner)
  {
    try
    {
      mActivity.unregisterReceiver(mScreenReceiver);
    }
    catch (IllegalArgumentException ignored)
    {}
    // onStop keeps GPS running while plugged in, so a recreated activity must release it here.
    stopLocation();
    mHandler.removeCallbacksAndMessages(null);
    if (sBar == this)
      sBar = null;
  }

  @Override
  public void onStop(@NonNull LifecycleOwner owner)
  {
    mHandler.removeCallbacks(mProgressTick);
    mHandler.removeCallbacks(mTicker);
    mHandler.removeCallbacks(mLoaderPoll);
    getContext().unregisterReceiver(mBatteryReceiver);
    if (!mPlugged)
    {
      stopLocation();
      MotoTrips.get(mActivity).tick();
    }
    if (mSensorManager != null)
      mSensorManager.unregisterListener(mLightListener);
    cancelPendingTheme();
    mMedia.stop();
    MotoLinkServer.get(mActivity).setPhoneListener(null);
    MotoMediaListener.setListener(null);
  }

  private void buildDock()
  {
    mDock.removeAllViews();
    mShortcutViews.clear();
    mActionViews.clear();
    List<String> items = MotoApps.dock(mActivity);
    mDockItems = items;
    for (int i = 0; i < items.size(); i++)
    {
      String item = items.get(i);
      int slot = i;
      ImageView v = new ImageView(mActivity);
      if (MotoApps.isAction(item))
      {
        v.setImageResource(R.drawable.ic_moto_bluetooth);
        v.setPadding(dp(11), dp(11), dp(11), dp(11));
        v.setOnClickListener(x -> runUnlocked(() -> MotoApps.start(mActivity, new Intent(item))));
        mActionViews.add(v);
      }
      else
      {
        Drawable d = MotoApps.icon(mActivity, item);
        if (d != null)
          v.setImageDrawable(d);
        v.setPadding(dp(4), dp(4), dp(4), dp(4));
        v.setOnClickListener(x -> runUnlocked(() -> MotoApps.launchPackage(mActivity, item)));
        mShortcutViews.add(v);
      }
      v.setContentDescription(MotoApps.label(mActivity, item));
      v.setOnLongClickListener(x -> {
        showDockMenu(x, slot);
        return true;
      });
      LayoutParams itemLp = new LayoutParams(dp(46), dp(46));
      itemLp.topMargin = mDock.getChildCount() == 0 ? 0 : dp(12);
      mDock.addView(v, itemLp);
    }
    if (items.isEmpty())
    {
      ImageView add = new ImageView(mActivity);
      add.setImageResource(R.drawable.ic_moto_apps);
      add.setPadding(dp(12), dp(12), dp(12), dp(12));
      add.setContentDescription("Add shortcut");
      add.setOnClickListener(x -> openPicker(0));
      mActionViews.add(add);
      mDock.addView(add, new LayoutParams(dp(46), dp(46)));
    }
    mDock.setOnLongClickListener(x -> {
      showDockMenu(x, -1);
      return true;
    });
    if (mColors != null)
      styleDock();
  }

  private void styleDock()
  {
    for (ImageView v : mShortcutViews)
      v.setBackground(null);
    for (ImageView v : mActionViews)
    {
      v.setBackground(MotoColors.oval(0xFF1A73E8));
      v.setColorFilter(0xFFFFFFFF);
    }
  }

  private void showDockMenu(@NonNull View anchor, int slot)
  {
    android.widget.PopupMenu menu = new android.widget.PopupMenu(mActivity, anchor, Gravity.TOP);
    int size = mDockItems.size();
    if (slot >= 0)
    {
      menu.getMenu().add(0, 1, 0, "Replace");
      if (slot > 0)
        menu.getMenu().add(0, 2, 1, "Move left");
      if (slot < size - 1)
        menu.getMenu().add(0, 3, 2, "Move right");
      menu.getMenu().add(0, 4, 3, "Remove");
    }
    if (size < MotoApps.DOCK_MAX)
      menu.getMenu().add(0, 5, 4, "Add shortcut");
    menu.getMenu().add(0, 6, 5, "Reset to default");
    menu.setOnMenuItemClickListener(item -> {
      List<String> items = new ArrayList<>(mDockItems);
      switch (item.getItemId())
      {
      case 1 -> openPicker(slot);
      case 2 ->
      {
        java.util.Collections.swap(items, slot, slot - 1);
        MotoApps.saveDock(mActivity, items);
      }
      case 3 ->
      {
        java.util.Collections.swap(items, slot, slot + 1);
        MotoApps.saveDock(mActivity, items);
      }
      case 4 ->
      {
        items.remove(slot);
        MotoApps.saveDock(mActivity, items);
      }
      case 5 -> openPicker(size);
      case 6 -> MotoApps.resetDock(mActivity);
      default ->
      {
      }
      }
      buildDock();
      return true;
    });
    menu.show();
  }

  private void checkHeat()
  {
    long now = SystemClock.elapsedRealtime();
    if (now - mLastHeatCheck < 10_000L)
      return;
    mLastHeatCheck = now;
    float battery = MotoThermal.batteryTemp(mActivity);
    float cpu = MotoThermal.cpuTemp();
    boolean hot = battery >= MotoThermal.BATTERY_HOT || cpu >= MotoThermal.CPU_HOT;
    boolean cool = battery < MotoThermal.BATTERY_HOT - MotoThermal.COOL_MARGIN
                && cpu < MotoThermal.CPU_HOT - MotoThermal.COOL_MARGIN;
    if (cool)
    {
      mHeatDismissed = false;
      mHeat.setVisibility(GONE);
      return;
    }
    if (!hot || mHeatDismissed)
      return;
    StringBuilder sb = new StringBuilder("Phone is hot \u00B7 Battery ");
    sb.append(String.format(Locale.ENGLISH, "%.0f\u00B0C", battery));
    if (cpu > 0)
      sb.append(String.format(Locale.ENGLISH, " \u00B7 CPU %.0f\u00B0C", cpu));
    mHeatText.setText(sb);
    if (mHeat.getVisibility() != VISIBLE)
      Log.i("MotoHeat", sb.toString());
    mHeat.setVisibility(VISIBLE);
  }

  private void navigateToPlace(@NonNull MotoPlaces.Place p)
  {
    toast("Navigating to " + p.nickname);
    mActivity.startLocationToPoint(app.organicmaps.sdk.bookmarks.data.MapObject.createMapObject(
        app.organicmaps.sdk.bookmarks.data.MapObject.SEARCH, p.title.isEmpty() ? p.nickname : p.title, p.nickname,
        p.lat, p.lon));
  }

  // Set by the menu, run once the map is back in front.
  @Nullable
  private static String sMenuAction;
  @Nullable
  private static String sMenuArg;

  static final String MENU_TRIPS = "trips";
  static final String MENU_PLACES = "places";
  static final String MENU_START_TRIP = "start_trip";
  static final String MENU_NAVIGATE = "navigate";
  // MENU_TRIPS argument: open the planner on a new trip.
  static final String MENU_NEW_TRIP = "new";

  static void postMenuAction(@NonNull String action, @Nullable String arg)
  {
    sMenuAction = action;
    sMenuArg = arg;
  }

  private void runMenuAction()
  {
    String action = sMenuAction;
    String arg = sMenuArg;
    sMenuAction = null;
    sMenuArg = null;
    if (action == null || mPanels == null)
      return;
    switch (action)
    {
    case MENU_TRIPS ->
    {
      mPanels.openSaved(true);
      if (MENU_NEW_TRIP.equals(arg))
        mPanels.openNewTrip();
      snapStage();
    }
    case MENU_PLACES ->
    {
      mPanels.openSaved(false);
      snapStage();
    }
    case MENU_START_TRIP -> mPanels.startPlanNamed(arg == null ? "" : arg);
    case MENU_NAVIGATE ->
    {
      for (MotoPlaces.Place p : MotoPlaces.load(mActivity))
        if (p.nickname.equals(arg))
        {
          navigateToPlace(p);
          break;
        }
    }
    default ->
    {
    }
    }
  }

  public static boolean handleBack()
  {
    return sBar != null && sBar.mPanels.back();
  }

  private void askNickname(@NonNull String dialogTitle, @NonNull String placeTitle, double lat, double lon)
  {
    LinearLayout box = new LinearLayout(mActivity);
    box.setOrientation(VERTICAL);
    box.setPadding(dp(24), dp(8), dp(24), 0);
    android.widget.EditText input = new android.widget.EditText(mActivity);
    input.setSingleLine(true);
    input.setHint("Name you will say, e.g. office");
    input.setText(placeTitle);
    input.setSelectAllOnFocus(true);
    box.addView(input);
    LinearLayout presets = new LinearLayout(mActivity);
    presets.setOrientation(HORIZONTAL);
    presets.setPadding(0, dp(8), 0, 0);
    for (String preset : new String[] {"home", "office", "gym", "school"})
    {
      TextView chip = text(14, true);
      chip.setText(preset);
      chip.setTextColor(mColors.text);
      chip.setPadding(dp(14), dp(8), dp(14), dp(8));
      chip.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(16)));
      chip.setOnClickListener(v -> input.setText(preset));
      LayoutParams lp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.rightMargin = dp(8);
      presets.addView(chip, lp);
    }
    box.addView(presets);
    new android.app.AlertDialog.Builder(mActivity)
        .setTitle(dialogTitle)
        .setMessage("Say \"navigate to <name>\" to go there later.")
        .setView(box)
        .setPositiveButton("Save",
                           (d, w) -> {
                             String nick = input.getText().toString().trim();
                             if (nick.isEmpty())
                               return;
                             MotoPlaces.add(mActivity, new MotoPlaces.Place(nick, placeTitle, lat, lon));
                             toast("Saved \"" + nick + "\"");
                           })
        .setNegativeButton("Cancel", null)
        .show();
  }

  private void showWakeSplash()
  {
    ViewGroup content = mActivity.findViewById(android.R.id.content);
    if (content == null || mActivity.isFinishing())
      return;
    if (mWakeSplash != null)
      return;
    MotoSplashView splash = new MotoSplashView(mActivity);
    splash.setClickable(true);
    splash.setElevation(dp(40));
    content.addView(
        splash, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    mWakeSplash = splash;
    splash.start(2000L);
    mHandler.postDelayed(()
                             -> splash.animate()
                                    .alpha(0f)
                                    .setDuration(350L)
                                    .withEndAction(() -> {
                                      content.removeView(splash);
                                      if (mWakeSplash == splash)
                                        mWakeSplash = null;
                                    })
                                    .start(),
                         2000L);
  }

  private void touchPager()
  {
    mHandler.removeCallbacks(mPagerReturn);
    if (mPager.getPage() != 0)
      mHandler.postDelayed(mPagerReturn, PAGER_RETURN_MS);
  }

  /// One dot per pager page; the weather page comes and goes with navigation.
  private void buildDots()
  {
    mDots.removeAllViews();
    for (int i = 0; i < mPager.getPageCount(); i++)
    {
      View dot = new View(mActivity);
      int page = i;
      dot.setOnClickListener(v -> mPager.setPage(page, true));
      mDots.addView(dot, margins(new LayoutParams(dp(8), dp(8)), i == 0 ? 0 : 8));
    }
    updateDots();
  }

  private void updateDots()
  {
    if (mColors == null)
      return;
    for (int i = 0; i < mDots.getChildCount(); i++)
    {
      boolean on = i == mPager.getPage();
      int fg = mArt.getVisibility() == VISIBLE ? 0xFFFFFFFF : mColors.text;
      mDots.getChildAt(i).setBackground(MotoColors.oval(on ? fg : (fg & 0x00FFFFFF) | 0x40000000));
    }
  }

  private void addNotif(@Nullable String id, @NonNull String app, @NonNull String title, @NonNull String message,
                        @NonNull String icon)
  {
    if (id != null)
      removeNotif(id);
    String time = new SimpleDateFormat("HH:mm", INDONESIA).format(new Date());
    mNotifs.add(0, new Notif(id, app, title, message, time, icon));
    while (mNotifs.size() > 30)
      mNotifs.remove(mNotifs.size() - 1);
    renderNotifs();
    mNotifScroll.scrollTo(0, 0);
  }

  private boolean removeNotif(@NonNull String id)
  {
    for (Iterator<Notif> it = mNotifs.iterator(); it.hasNext();)
      if (id.equals(it.next().id))
      {
        it.remove();
        return true;
      }
    return false;
  }

  private void renderNotifs()
  {
    if (mColors == null)
      return;
    mNotifList.removeAllViews();
    if (mNotifs.isEmpty())
    {
      MotoLinkServer link = MotoLinkServer.get(mActivity);
      boolean connected = link.isLinked();
      boolean paired = !connected && link.isPaired();
      TextView title = text(24, true);
      title.setTypeface(mCondensed);
      title.setTextColor(mColors.text);
      title.setText(paired ? "Phone not connected" : "All caught up");
      title.setPadding(0, dp(18), 0, 0);
      mNotifList.addView(title);
      TextView body = text(14, false);
      body.setTextColor(mColors.textDim);
      if (paired)
        body.setText("Notifications from " + link.getPhoneName() + " show here when it connects.");
      else
        body.setText("Pair your phone in Settings → Phone link to see its notifications too.");
      if (!connected)
        mNotifList.addView(body);
      return;
    }
    for (int i = 0; i < mNotifs.size(); i++)
    {
      Notif n = mNotifs.get(i);
      LinearLayout row = new LinearLayout(mActivity);
      row.setOrientation(HORIZONTAL);
      row.setPadding(0, dp(i == 0 ? 2 : 8), 0, dp(8));
      Drawable iconDrawable = notifIcon(n.icon);
      if (iconDrawable != null)
      {
        ImageView icon = new ImageView(mActivity);
        icon.setImageDrawable(iconDrawable);
        LayoutParams iconLp = new LayoutParams(dp(26), dp(26));
        iconLp.rightMargin = dp(10);
        iconLp.topMargin = dp(2);
        row.addView(icon, iconLp);
      }
      LinearLayout col = new LinearLayout(mActivity);
      col.setOrientation(VERTICAL);
      row.addView(col, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
      TextView app = text(11, true);
      app.setTextColor(mColors.accent);
      app.setText(n.app.toUpperCase(Locale.ENGLISH) + " · " + n.time);
      col.addView(app);
      TextView title = text(19, true);
      title.setTypeface(mCondensed);
      title.setTextColor(mColors.text);
      title.setSingleLine(true);
      title.setEllipsize(TextUtils.TruncateAt.END);
      title.setText(n.title);
      col.addView(title);
      if (!n.text.isEmpty())
      {
        TextView msg = text(14, false);
        msg.setTextColor(mColors.textDim);
        msg.setMaxLines(2);
        msg.setEllipsize(TextUtils.TruncateAt.END);
        msg.setText(n.text);
        col.addView(msg);
      }
      mNotifList.addView(row,
                         new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      if (i < mNotifs.size() - 1)
      {
        View div = new View(mActivity);
        div.setBackgroundColor(mColors.surfaceHigh);
        mNotifList.addView(div, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2)));
      }
    }
  }

  /// Forecasts older than this give the card back to the speed readout.
  private static final long WEATHER_FRESH_MS = 3 * 3600_000L;

  private static final long WEATHER_STALE_MIN = 60;

  private static boolean isDayHour()
  {
    int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
    return hour >= 6 && hour < 18;
  }

  private boolean isWeatherFresh()
  {
    Messages.Weather w = mWeather;
    return w != null && System.currentTimeMillis() - w.time * 1000 < WEATHER_FRESH_MS;
  }

  /// Idle: weather (or speed) top right. Navigating: the route top right, and weather joins the side pager.
  private void updateIdleCard(boolean navigating)
  {
    boolean fresh = isWeatherFresh();
    boolean weather = !navigating && fresh;
    mIdleBox.setVisibility(navigating || weather ? GONE : VISIBLE);
    mWxBox.setVisibility(weather ? VISIBLE : GONE);
    if (weather)
      mInfoCard.setPadding(0, 0, 0, 0);
    else
      mInfoCard.setPadding(dp(16), dp(12), dp(16), dp(12));
    boolean inPager = mWxNavPage.getParent() != null;
    if (navigating && fresh && !inPager)
      mPager.addPage(mWxNavPage, 1);
    else if (!(navigating && fresh) && inPager)
      mPager.removePage(mWxNavPage);
    else
      return;
    buildDots();
  }

  private int rainColor()
  {
    return MotoWeatherCard.rainColor(mColors);
  }

  private void renderWeather()
  {
    Messages.Weather w = mWeather;
    if (w == null || mColors == null)
      return;
    Location loc =
        mLocation != null ? mLocation : MwmApplication.from(mActivity).getLocationHelper().getSavedLocation();
    long now = System.currentTimeMillis();
    boolean day = loc != null
                    ? app.organicmaps.sdk.Framework.nativeIsDayTime(now / 1000, loc.getLatitude(), loc.getLongitude())
                    : isDayHour();
    // A forecast is refreshed every 15 minutes; its age only matters once it is over an hour old.
    long ageMin = (now - w.time * 1000) / 60_000L;
    String age = ageMin < WEATHER_STALE_MIN ? null : "updated " + (ageMin / 60) + " h ago";
    mWxBox.render(w, day, age);
    mWxNav.render(w, day, age);
    updateIdleCard(RoutingController.get().isNavigating());
  }

  @Override
  public void onPhoneWeather(@NonNull Messages.Weather weather)
  {
    mWeather = weather;
    renderWeather();
    checkRainWarning(weather);
  }

  /// Warns once per hour when the coming hour looks wet, also while navigating.
  private void checkRainWarning(@NonNull Messages.Weather w)
  {
    if (w.hours.size() < 2 || Forecast.isWet(w.hours.get(0)))
      return;
    Messages.Weather.Hour next = w.hours.get(1);
    if (!Forecast.isWet(next))
      return;
    String key = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR) + ":" + next.hour;
    if (key.equals(mRainWarnedKey) || mBannerCall)
      return;
    mRainWarnedKey = key;
    showBanner("Weather", String.format(Locale.ENGLISH, "Rain expected around %02d:00", next.hour),
               next.pop + "% · get your rain gear ready", false, 8000L);
    bannerGlyph(R.drawable.ic_moto_rain, rainColor());
  }

  private void runBannerAction()
  {
    Runnable run = mBannerActionRun;
    mBannerActionRun = null;
    mHandler.removeCallbacks(mHideBanner);
    mHideBanner.run();
    if (run != null)
      run.run();
  }

  private void showBanner(@NonNull String app, @NonNull String title, @NonNull String message, boolean call,
                          long durationMs)
  {
    showBanner(app, title, message, call, durationMs, null, null);
  }

  private void showBanner(@NonNull String app, @NonNull String title, @NonNull String message, boolean call,
                          long durationMs, @Nullable String action, @Nullable Runnable onAction)
  {
    showBanner(app, title, message, call, durationMs, action, onAction, "");
  }

  private void showBanner(@NonNull String app, @NonNull String title, @NonNull String message, boolean call,
                          long durationMs, @Nullable String action, @Nullable Runnable onAction, @NonNull String icon)
  {
    mBannerIconHash = icon;
    Drawable drawable = notifIcon(icon);
    mBannerIcon.setImageDrawable(drawable);
    mBannerIcon.setBackground(null);
    mBannerIcon.setPadding(0, 0, 0, 0);
    mBannerIcon.clearColorFilter();
    mBannerIcon.setVisibility(drawable == null ? GONE : VISIBLE);
    mBannerActionRun = onAction;
    mBannerAction.setText(action == null ? "" : action);
    mBannerAction.setVisibility(action == null ? GONE : VISIBLE);
    mBannerLater.setVisibility(GONE);
    mBannerCall = call;
    mBannerApp.setText(app.toUpperCase(Locale.ENGLISH));
    mBannerTitle.setText(title);
    mBannerText.setText(message);
    mBannerText.setVisibility(message.isEmpty() ? GONE : VISIBLE);
    styleBanner();
    mHandler.removeCallbacks(mHideBanner);
    mBanner.animate().cancel();
    if (mBanner.getVisibility() != VISIBLE)
    {
      mBanner.setAlpha(0f);
      mBanner.setTranslationY(-dp(40));
      mBanner.setVisibility(VISIBLE);
    }
    mBanner.animate().alpha(1f).translationY(0f).setDuration(220L).start();
    mHandler.postDelayed(mHideBanner, durationMs);
  }

  /// A white glyph on a coloured tile in place of an app icon, as in the design (call, rain, place).
  private void bannerGlyph(int drawable, int tile)
  {
    mBannerIconHash = "";
    mBannerIcon.setImageResource(drawable);
    mBannerIcon.setColorFilter(0xFFFFFFFF);
    mBannerIcon.setBackground(MotoColors.rounded(tile, dp(12)));
    mBannerIcon.setPadding(dp(9), dp(9), dp(9), dp(9));
    mBannerIcon.setVisibility(VISIBLE);
  }

  private void styleBanner()
  {
    if (mColors == null)
      return;
    int bg = mBannerCall ? 0xFF0F9D58 : mColors.card;
    int fg = mBannerCall ? 0xFFFFFFFF : mColors.text;
    mBanner.setBackground(MotoColors.rounded(bg, dp(20)));
    mBannerApp.setTextColor(mBannerCall ? 0xFFFFFFFF : mColors.accent);
    mBannerTitle.setTextColor(fg);
    mBannerText.setTextColor(mBannerCall ? 0xE6FFFFFF : mColors.textDim);
    mBannerAction.setBackground(MotoColors.rounded(mColors.accent, dp(24)));
    mBannerLater.setBackground(MotoColors.rounded(mColors.pill, dp(24)));
    mBannerLater.setTextColor(mColors.text);
  }

  // ---- Moto Link ----

  @Nullable
  private Boolean mWasLinked;

  @Override
  public void onPhoneFindStopped()
  {
    android.widget.FrameLayout modal = mFindModal;
    mFindModal = null;
    if (modal != null && modal.getParent() instanceof ViewGroup)
      ((ViewGroup) modal.getParent()).removeView(modal);
    updatePhoneStatus();
  }

  @Override
  public void onPhoneLinkChanged()
  {
    updatePhoneStatus();
    MotoLinkServer link = MotoLinkServer.get(mActivity);
    boolean linked = link.isLinked();
    if (mWasLinked != null && mWasLinked != linked)
      toast(linked ? "Phone connected" : "Phone disconnected");
    mWasLinked = linked;
    if (linked)
      warnPhoneBattery(link.getPhoneBattery(), link.isPhoneCharging());
    else
    {
      // The head unit's own notifications stay.
      mNotifs.removeIf(n -> !n.icon.startsWith(LOCAL_ICON));
      if (mBannerCall)
      {
        mHandler.removeCallbacks(mHideBanner);
        mHideBanner.run();
      }
    }
    renderNotifs();
  }

  @Override
  public void onPhoneNotification(@NonNull Messages.Notif n)
  {
    addNotif(n.id, n.app, n.title, n.text, n.icon);
    if (!mBannerCall)
      showBanner(n.app + " · " + new SimpleDateFormat("HH:mm", INDONESIA).format(new Date()), n.title, n.text, false,
                 5000L, null, null, n.icon);
  }

  @Override
  public void onLocalNotification(@NonNull String key, @NonNull String pkg, @NonNull String title, @NonNull String text,
                                  boolean alert)
  {
    String app = MotoApps.label(mActivity, pkg);
    if (title.isEmpty())
      title = app;
    // Silent updates of a row already shown keep their place instead of jumping to the top.
    for (int i = 0; i < mNotifs.size(); i++)
    {
      Notif old = mNotifs.get(i);
      if (key.equals(old.id))
      {
        if (old.title.equals(title) && old.text.equals(text))
          return;
        if (!alert)
        {
          mNotifs.set(i, new Notif(key, app, title, text, old.time, LOCAL_ICON + pkg));
          renderNotifs();
          return;
        }
        break;
      }
    }
    addNotif(key, app, title, text, LOCAL_ICON + pkg);
    if (alert && !mBannerCall)
      showBanner(app + " · " + new SimpleDateFormat("HH:mm", INDONESIA).format(new Date()), title, text, false, 5000L,
                 null, null, LOCAL_ICON + pkg);
  }

  @Override
  public void onLocalNotificationRemoved(@NonNull String key)
  {
    if (removeNotif(key))
      renderNotifs();
  }

  @Nullable
  private Drawable notifIcon(@NonNull String icon)
  {
    if (icon.startsWith(LOCAL_ICON))
      return MotoApps.icon(mActivity, icon.substring(LOCAL_ICON.length()));
    Bitmap b = MotoLinkServer.get(mActivity).getIcon(icon);
    return b != null ? new android.graphics.drawable.BitmapDrawable(getResources(), b) : null;
  }

  @Override
  public void onPhoneNotificationRemoved(@NonNull String id)
  {
    if (removeNotif(id))
      renderNotifs();
  }

  @Override
  public void onPhoneCall(@NonNull Messages.Call call)
  {
    if (!call.isRinging())
    {
      if (mBannerCall)
      {
        mHandler.removeCallbacks(mHideBanner);
        mHideBanner.run();
      }
      return;
    }
    String caller = call.name.isEmpty() ? "Unknown caller" : call.name;
    addNotif(null, "Call", caller, call.app.isEmpty() ? "Incoming call" : call.app + " call", "");
    showBanner(call.app.isEmpty() ? "Incoming call" : call.app + " call", caller,
               call.app.isEmpty() ? "" : "Incoming call", true, 30000L);
    bannerGlyph(R.drawable.ic_moto_call, 0x33FFFFFF);
  }

  @Override
  public void onPhonePlace(@NonNull Messages.Place p)
  {
    MotoPlaces.Place target = new MotoPlaces.Place(p.name, p.name, p.lat, p.lon);
    StringBuilder msg = new StringBuilder(p.addr);
    Location loc =
        mLocation != null ? mLocation : MwmApplication.from(mActivity).getLocationHelper().getSavedLocation();
    if (loc != null)
    {
      float[] meters = new float[1];
      Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), p.lat, p.lon, meters);
      if (msg.length() > 0)
        msg.append(" · ");
      msg.append(meters[0] < 1000 ? Math.round(meters[0] / 10) * 10 + " m"
                                  : String.format(Locale.ENGLISH, "%.1f km", meters[0] / 1000));
    }
    if (!p.exact)
      msg.append(msg.length() > 0 ? " · " : "").append("approximate");
    RoutingController rc = RoutingController.get();
    boolean routing = rc.isNavigating() || rc.isPlanning();
    String label = "Place from phone";
    switch (p.action)
    {
    case Messages.Place.NAVIGATE:
      // Starting right away is fine when idle; a route in progress is only replaced on Go.
      if (!routing)
      {
        navigateToPlace(target);
        return;
      }
      break;
    case Messages.Place.SAVE:
      MotoPlaces.add(mActivity, target);
      label = "Saved from phone";
      break;
    default: showPin(p, !routing); break;
    }
    if (mBannerCall)
    {
      toast(label + ": " + p.name);
      return;
    }
    showBanner(label, p.name, msg.toString(), false, 30000L, "Go", () -> navigateToPlace(target));
    bannerGlyph(R.drawable.ic_moto_pin, mColors.accent);
  }

  /// Already saved with a New label by the link server, so nothing is lost when the banner goes; Open reviews it.
  @Override
  public void onPhoneTrip(@NonNull id.moto.link.protocol.Gpx.Trip trip, @NonNull MotoTripPlans.Plan plan)
  {
    int stops = plan.stopCount();
    String phone = MotoLinkServer.get(mActivity).getPhoneName();
    String msg =
        (stops == 1 ? "1 stop" : stops + " stops") + (phone == null || phone.isEmpty() ? "" : " · from " + phone);
    if (mBannerCall)
    {
      toast("Trip received: " + plan.name);
      return;
    }
    showBanner("Trip received", plan.name, msg, false, 30000L, "Open", () -> {
      mPanels.openSaved(true);
      mPanels.reviewTrip(trip, plan.name);
    });
    // The trip is already saved, so Later just closes the banner; it stays New in the trip list.
    mBannerLater.setVisibility(VISIBLE);
    bannerGlyph(R.drawable.ic_moto_route, mColors.accent);
  }

  /// Drops a named pin on the map through Organic Maps' map API (the same as an om://map link), and moves the map
  /// to it unless a route is on screen.
  private void showPin(@NonNull Messages.Place p, boolean move)
  {
    String url = String.format(Locale.ROOT, "om://map?v=1&ll=%.6f,%.6f&n=%s", p.lat, p.lon,
                               android.net.Uri.encode(p.name.isEmpty() ? "Place from phone" : p.name));
    if (app.organicmaps.sdk.Framework.nativeParseAndSetApiUrl(url) != app.organicmaps.sdk.api.RequestType.MAP)
      return;
    if (move)
    {
      app.organicmaps.sdk.Framework.nativeStopLocationFollow();
      app.organicmaps.sdk.Map.executeMapApiRequest();
    }
  }

  @Override
  public void onPhoneIcon(@NonNull String hash)
  {
    if (hash.equals(mBannerIconHash) && mBanner.getVisibility() == VISIBLE)
    {
      mBannerIcon.setImageBitmap(MotoLinkServer.get(mActivity).getIcon(hash));
      mBannerIcon.setVisibility(VISIBLE);
    }
    for (Notif n : mNotifs)
      if (hash.equals(n.icon))
      {
        renderNotifs();
        break;
      }
  }

  private void openPicker(int slot)
  {
    runUnlocked(
        ()
            -> mActivity.startActivity(
                new Intent(mActivity, MotoAppsActivity.class).putExtra(MotoAppsActivity.EXTRA_PICK_SLOT, slot)));
  }

  private void openDrawer()
  {
    mActivity.startActivity(new Intent(mActivity, MotoAppsActivity.class));
  }

  private void startVoice()
  {
    if (MotoAsr.selected(mActivity) == null)
    {
      if (!startFutoVoice())
        toast("Download a voice input model in Settings");
      return;
    }
    if (ContextCompat.checkSelfPermission(mActivity, Manifest.permission.RECORD_AUDIO)
        != PackageManager.PERMISSION_GRANTED)
    {
      androidx.core.app.ActivityCompat.requestPermissions(mActivity, new String[] {Manifest.permission.RECORD_AUDIO},
                                                          7310);
      toast("Allow the microphone, then tap the mic again");
      return;
    }
    if (MotoAsr.isListening())
    {
      MotoAsr.cancel();
      return;
    }
    MotoNameMatcher.cancelActive();
    showListen("Starting…", "");
    MotoAsr.listen(mActivity, new MotoAsr.Callback() {
      @Override
      public void onListening()
      {
        showListen("Listening", "Say a destination or a command in English");
      }

      @Override
      public void onLevel(float level)
      {
        float s = 1f + level * 0.85f;
        mListenRing.setScaleX(s);
        mListenRing.setScaleY(s);
      }

      @Override
      public void onProcessing()
      {
        showListen("Thinking…", "");
      }

      @Override
      public void onResult(@Nullable String text)
      {
        if (text == null)
        {
          hideListen();
          return;
        }
        mListenSub.setText("\u201C" + text + "\u201D");
        mHandler.postDelayed(MotoBar.this::hideListen, 900L);
        handleVoice(java.util.Collections.singletonList(text));
      }

      @Override
      public void onError(@NonNull String message)
      {
        hideListen();
        toast(message);
      }
    });
  }

  private void showListen(@NonNull String title, @NonNull String sub)
  {
    mListenTitle.setText(title);
    mListenSub.setText(sub);
    if (mListen.getVisibility() != VISIBLE)
    {
      mListen.setAlpha(0f);
      mListen.setVisibility(VISIBLE);
      mListen.animate().alpha(1f).setDuration(150L).start();
    }
  }

  private void hideListen()
  {
    mListen.animate().alpha(0f).setDuration(150L).withEndAction(() -> mListen.setVisibility(GONE)).start();
  }

  private boolean startFutoVoice()
  {
    Intent base = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                      .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                      .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                      .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                      .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a command");
    Intent futo = new Intent(base).setPackage(FUTO_PACKAGE);
    PackageManager pm = mActivity.getPackageManager();
    Intent intent = futo.resolveActivity(pm) != null ? futo : base.resolveActivity(pm) != null ? base : null;
    if (intent == null)
      return false;
    try
    {
      mVoiceLauncher.launch(intent);
      return true;
    }
    catch (RuntimeException e)
    {
      return false;
    }
  }

  private void handleVoice(@NonNull List<String> heard)
  {
    MotoVoice.Command cmd = MotoVoice.parse(heard);
    if (cmd == null)
    {
      toast("\"" + heard.get(0) + "\" not recognized");
      return;
    }
    switch (cmd.kind)
    {
    case SEARCH ->
    {
      MotoPlaces.Place saved = MotoPlaces.match(mActivity, cmd.argument);
      if (saved != null)
        navigateToPlace(saved);
      else if (MotoVoice.isFuel(cmd.argument))
      {
        mActivity.showSearch("Gas station ", "en", false);
        toast("Searching gas stations");
      }
      else
      {
        String q = MotoVoice.cleanQuery(cmd.argument);
        toast("Looking for \"" + q + "\"");
        MotoNameMatcher.match(mActivity, q, name -> {
          String target = name != null ? name : q;
          mActivity.showSearch(target);
          if (name != null && !MotoNameMatcher.clean(name).equals(MotoNameMatcher.clean(q)))
            toast("Found \"" + name + "\"");
        });
      }
    }
    case OPEN_APP ->
    {
      MotoApps.Entry e = MotoVoice.matchApp(MotoApps.load(mActivity), cmd.argument);
      if (e != null && MotoApps.launch(mActivity, e.component))
        toast("Opening " + e.label);
      else
        toast("App \"" + cmd.argument + "\" not found");
    }
    case PLAY ->
    {
      mMedia.play();
      toast("Play");
    }
    case PAUSE ->
    {
      mMedia.pause();
      toast("Pause");
    }
    case NEXT ->
    {
      mMedia.next();
      toast("Next track");
    }
    case PREVIOUS ->
    {
      mMedia.previous();
      toast("Previous track");
    }
    case DRAWER -> openDrawer();
    }
  }

  private void toast(@NonNull String message)
  {
    Toast.makeText(mActivity, message, Toast.LENGTH_SHORT).show();
  }
}
