package app.organicmaps.moto;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import app.organicmaps.sdk.Framework;
import app.organicmaps.sdk.sound.TtsPlayer;
import app.organicmaps.sdk.util.Config;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class MotoSettingsActivity extends AppCompatActivity implements MotoVoices.Listener, MotoAsr.ModelsListener
{
  // Rail pages, in rail order.
  private static final String[] PAGES = {"Setup", "Phone link", "Voice", "Ride", "Display", "Maps", "About"};
  private static final int PAGE_SETUP = 0;
  private static final int PAGE_PHONE_LINK = 1;
  private static final int PAGE_VOICE = 2;
  private static final int PAGE_ABOUT = 6;
  private static final String KEY_PAGE = "page";
  private final View[] mPages = new View[PAGES.length];
  private final TextView[] mRailItems = new TextView[PAGES.length];
  private int mPage = -1;
  private TextView mTitle;
  private View mSetupDot;
  private LinearLayout mNeededCard;
  private LinearLayout mFeaturesCard;
  @Nullable
  private MotoSetup.Feature mPendingFeature;
  // Music controls sent the rider to Android's notification access page.
  private boolean mAwaitingMusic;
  private final ActivityResultLauncher<String[]> mSetupPermissions =
      registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
        MotoSetup.Feature feature = mPendingFeature;
        mPendingFeature = null;
        if (result.containsValue(false))
        {
          boolean canAsk = false;
          for (String p : result.keySet())
            canAsk |= shouldShowRequestPermissionRationale(p);
          if (!canAsk)
          {
            Toast.makeText(this, "Allow it in App info → Permissions", Toast.LENGTH_LONG).show();
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                     android.net.Uri.parse("package:" + getPackageName())));
          }
        }
        else if (feature != null)
          onFeatureAllowed(feature);
        renderSetup();
      });
  private final ActivityResultLauncher<Intent> mSetupRole =
      registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
        MotoSetup.Feature feature = mPendingFeature;
        mPendingFeature = null;
        if (feature == MotoSetup.Feature.INTERCOM && MotoSetup.granted(this, feature))
          MotoCallRedirect.setEnabled(this, true);
        else
          MotoCallRedirect.install(this);
        renderSetup();
      });

  private boolean mPickDark;
  private ImageView mSplashLight;
  private ImageView mSplashDark;
  private TextView mSplashStatus;
  private final ActivityResultLauncher<PickVisualMediaRequest> mSplashPicker =
      registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
        if (uri == null)
          return;
        boolean dark = mPickDark;
        mSplashStatus.setText("Saving…");
        MotoSplash.save(this, uri, dark, ok -> {
          if (isFinishing())
            return;
          mSplashStatus.setText(ok ? "Saved. Tap Preview to see it." : "Couldn't use that image.");
          renderSplashThumbs();
        });
      });

  private MotoColors mColors;
  private LinearLayout mVoiceList;
  private LinearLayout mAsrList;
  private LinearLayout mThemeRow;
  private TextView mStatus;
  @Nullable
  private TextView mPhoneLinkStatus;
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  private final Runnable mStatusTick = new Runnable() {
    @Override
    public void run()
    {
      renderStatus();
      renderPhoneLink();
      mHandler.postDelayed(this, 1000L);
    }
  };

  private int dp(int value)
  {
    return Math.round(
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
  }

  @Override
  protected void onCreate(Bundle savedInstanceState)
  {
    super.onCreate(savedInstanceState);
    WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
    mColors = MotoColors.of(this);

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.HORIZONTAL);
    root.setBackgroundColor(mColors.dark ? 0xFF0A0B0D : 0xFFE8EBEF);
    root.addView(rail(), new LinearLayout.LayoutParams(dp(98), ViewGroup.LayoutParams.MATCH_PARENT));

    LinearLayout pane = column();
    pane.setPadding(dp(14), dp(8), dp(12), 0);
    LinearLayout header = new LinearLayout(this);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.addView(MotoColors.backButton(this, mColors.surfaceHigh, mColors.text, v -> finish()),
                   MotoColors.backParams(this));
    mTitle = text("", 24, true, mColors.text);
    mTitle.setPadding(dp(12), 0, 0, 0);
    header.addView(mTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    header.addView(new MotoHeaderStatus(this, mColors));
    pane.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

    android.widget.FrameLayout pages = new android.widget.FrameLayout(this);
    // Today's cards, one rail item each; the new page designs replace them milestone by milestone.
    mNeededCard = bareCard();
    mFeaturesCard = bareCard();
    mPages[PAGE_SETUP] = page(mNeededCard, mFeaturesCard);
    mPages[PAGE_PHONE_LINK] = page(phoneLinkCard(), null);
    mPages[PAGE_VOICE] = page(voiceCard(), asrCard());
    mPages[3] = page(ignitionCard(), popupsCard());
    mPages[4] = page(themeCard(), splashCard());
    mPages[5] = page(mapsCard(), null);
    mPages[PAGE_ABOUT] = page(updateCard(), statusCard());
    for (View page : mPages)
      pages.addView(page);
    pane.addView(pages, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    root.addView(pane, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

    int first;
    if (savedInstanceState != null)
      first = savedInstanceState.getInt(KEY_PAGE, PAGE_SETUP);
    else if (getIntent().getBooleanExtra(EXTRA_UPDATE_NOW, false))
      first = PAGE_ABOUT;
    else if (getIntent().getBooleanExtra(EXTRA_SETUP, false))
      first = PAGE_SETUP;
    else
      first = MotoSetup.missingRequired(this) > 0 ? PAGE_SETUP : PAGE_PHONE_LINK;
    showPage(first);

    ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
      Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
      v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
      return WindowInsetsCompat.CONSUMED;
    });
    setContentView(root);
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState)
  {
    super.onSaveInstanceState(outState);
    outState.putInt(KEY_PAGE, mPage);
  }

  @NonNull
  private View rail()
  {
    LinearLayout rail = column();
    rail.setGravity(Gravity.CENTER_HORIZONTAL);
    rail.setPadding(dp(7), dp(8), dp(7), dp(8));
    rail.setBackgroundColor(mColors.dark ? 0xFF121418 : 0xFFF5F6F8);
    for (int i = 0; i < PAGES.length; i++)
    {
      int index = i;
      TextView item = text(PAGES[i].replace(' ', '\n'), 17, false, mColors.textDim);
      item.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      item.setLineSpacing(0, 0.95f);
      item.setGravity(Gravity.CENTER_VERTICAL);
      item.setMinHeight(dp(48));
      item.setPadding(dp(12), dp(6), dp(4), dp(6));
      item.setOnClickListener(v -> showPage(index));
      mRailItems[i] = item;
      android.widget.FrameLayout slot = new android.widget.FrameLayout(this);
      slot.addView(item, new android.widget.FrameLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT));
      if (i == PAGE_SETUP)
      {
        mSetupDot = new View(this);
        mSetupDot.setBackground(MotoColors.oval(mColors.accent));
        android.widget.FrameLayout.LayoutParams dot = new android.widget.FrameLayout.LayoutParams(dp(10), dp(10));
        dot.gravity = Gravity.END | Gravity.TOP;
        dot.setMargins(0, dp(8), dp(6), 0);
        slot.addView(mSetupDot, dot);
      }
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.bottomMargin = dp(2);
      rail.addView(slot, lp);
    }
    return rail;
  }

  /// One rail page: a card per column, the page scrolls until its cards are redesigned to fit.
  @NonNull
  private View page(@NonNull View left, @Nullable View right)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(0, dp(4), 0, dp(10));
    LinearLayout l = column();
    l.addView(left);
    row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    if (right != null)
    {
      LinearLayout r = column();
      r.addView(right);
      row.addView(r, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }
    ScrollView scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.addView(row);
    return scroll;
  }

  private void showPage(int index)
  {
    mPage = index;
    for (int i = 0; i < PAGES.length; i++)
    {
      boolean on = i == index;
      mPages[i].setVisibility(on ? View.VISIBLE : View.GONE);
      TextView item = mRailItems[i];
      item.setBackground(on ? MotoColors.rounded(mColors.dark ? 0xFF3A1216 : 0xFFFBE3E4, dp(14)) : null);
      item.setTextColor(on ? mColors.accent : mColors.textDim);
      item.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }
    mTitle.setText(PAGES[index]);
  }

  @Override
  protected void onResume()
  {
    super.onResume();
    WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
    bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    bars.hide(WindowInsetsCompat.Type.systemBars());
    MotoVoices.setListener(this);
    MotoAsr.setModelsListener(this);
    renderVoices();
    renderAsr();
    renderTheme();
    if (mAwaitingMusic)
    {
      mAwaitingMusic = false;
      if (MotoSetup.granted(this, MotoSetup.Feature.MUSIC))
        MotoSetup.setWanted(this, MotoSetup.Feature.MUSIC, true);
      else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        restrictedSettingsSheet();
    }
    renderSetup();
    MotoLinkServer.get(this).setListener(this::renderPhoneLink);
    mHandler.post(mStatusTick);
  }

  @Override
  protected void onPause()
  {
    super.onPause();
    MotoVoices.setListener(null);
    MotoAsr.setModelsListener(null);
    MotoLinkServer.get(this).setListener(null);
    mHandler.removeCallbacks(mStatusTick);
  }

  @Override
  public void onVoicesChanged()
  {
    renderVoices();
  }

  @NonNull
  private View voiceCard()
  {
    LinearLayout card = card("Voice guidance");
    card.addView(
        text("Download a voice to hear turn-by-turn directions. Voices work offline.", 13, false, mColors.textDim));
    mVoiceList = new LinearLayout(this);
    mVoiceList.setOrientation(LinearLayout.VERTICAL);
    mVoiceList.setPadding(0, dp(8), 0, dp(4));
    card.addView(mVoiceList);

    card.addView(label("Speed"));
    TextView speedValue = text("", 13, true, mColors.text);
    SeekBar speed = new SeekBar(this);
    speed.setMax(10);
    speed.setProgress(Math.round((MotoVoices.speed(this) - 0.7f) / 0.08f));
    speedValue.setText(String.format(Locale.ENGLISH, "%.2fx", MotoVoices.speed(this)));
    speed.setOnSeekBarChangeListener(new SimpleSeek() {
      @Override
      public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser)
      {
        float s = 0.7f + progress * 0.08f;
        speedValue.setText(String.format(Locale.ENGLISH, "%.2fx", s));
        if (fromUser)
          MotoVoices.setSpeed(MotoSettingsActivity.this, s);
      }
    });
    card.addView(sliderRow(speed, speedValue));

    card.addView(label("Volume"));
    TextView volumeValue = text("", 13, true, mColors.text);
    SeekBar volume = new SeekBar(this);
    volume.setMax(10);
    volume.setProgress(Math.round(Config.TTS.getVolume() * 10));
    volumeValue.setText(Math.round(Config.TTS.getVolume() * 100) + "%");
    volume.setOnSeekBarChangeListener(new SimpleSeek() {
      @Override
      public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser)
      {
        volumeValue.setText(progress * 10 + "%");
        if (fromUser)
          TtsPlayer.INSTANCE.setVolume(progress / 10f);
      }
    });
    card.addView(sliderRow(volume, volumeValue));

    card.addView(switchRow("Announce street names", "Reads the next street name with each turn",
                           Config.TTS.getAnnounceStreets(), Config.TTS::setAnnounceStreets));

    TextView test = pill("Test voice", v -> {
      if (MotoVoices.selected(this) == null)
        Toast.makeText(this, "Download a voice first", Toast.LENGTH_SHORT).show();
      else if (TtsPlayer.getState() == TtsPlayer.State.READY_ON)
        TtsPlayer.INSTANCE.speak("In two hundred meters, turn right. Then, you have arrived.");
      else
        Toast.makeText(this, "Voice is loading, try again in a moment", Toast.LENGTH_SHORT).show();
    });
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
    lp.topMargin = dp(12);
    card.addView(test, lp);
    return card;
  }

  private void renderVoices()
  {
    renderSetup();
    if (mVoiceList == null)
      return;
    mVoiceList.removeAllViews();
    MotoVoices.Voice selected = MotoVoices.selected(this);
    for (MotoVoices.Voice v : MotoVoices.CATALOG)
    {
      LinearLayout row = new LinearLayout(this);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(dp(12), dp(8), dp(8), dp(8));
      boolean isSelected = v == selected;
      row.setBackground(MotoColors.rounded(isSelected ? mColors.surfaceHigh : 0x00000000, dp(14)));
      LinearLayout texts = new LinearLayout(this);
      texts.setOrientation(LinearLayout.VERTICAL);
      texts.addView(text(v.name, 16, true, mColors.text));
      texts.addView(text(v.description, 12, false, mColors.textDim));
      row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
      boolean installed = MotoVoices.isInstalled(this, v);
      int progress = MotoVoices.progress(v);
      TextView action;
      if (progress >= 0)
        action = text("Downloading " + progress + "%", 13, true, mColors.textDim);
      else if (isSelected)
        action = text("In use", 13, true, mColors.ok);
      else if (installed)
        action = pill("Use", x -> MotoVoices.select(this, v));
      else
        action = pill("Download · 63 MB", x -> MotoVoices.download(this, v));
      row.addView(action);
      if (installed && progress < 0)
        row.setOnLongClickListener(x -> {
          new android.app.AlertDialog.Builder(this)
              .setMessage("Delete the " + v.name + " voice?")
              .setPositiveButton("Delete", (d, w) -> MotoVoices.delete(this, v))
              .setNegativeButton("Cancel", null)
              .show();
          return true;
        });
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(4);
      mVoiceList.addView(row, lp);
    }
    if (selected == null)
      mVoiceList.addView(
          text("No voice installed yet. Navigation stays silent until you download one.", 12, false, mColors.warn));
    else
      mVoiceList.addView(text("Long-press a downloaded voice to delete it.", 12, false, mColors.textDim));
  }

  @Override
  public void onModelsChanged()
  {
    renderAsr();
  }

  @NonNull
  private View asrCard()
  {
    LinearLayout card = card("Voice input");
    card.addView(text("Built-in English speech recognition for the mic button and the intercom. Works offline. "
                          + "Try \"navigate to …\", \"find a gas station\", \"next song\", \"pause music\", "
                          + "\"open Musicolet\".",
                      13, false, mColors.textDim));
    card.addView(label("Model"));
    mAsrList = new LinearLayout(this);
    mAsrList.setOrientation(LinearLayout.VERTICAL);
    card.addView(mAsrList);
    return card;
  }

  private void renderAsr()
  {
    renderSetup();
    if (mAsrList == null)
      return;
    mAsrList.removeAllViews();
    MotoAsr.Model selected = MotoAsr.selected(this);
    for (MotoAsr.Model m : MotoAsr.MODELS)
    {
      LinearLayout row = new LinearLayout(this);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(dp(12), dp(8), dp(8), dp(8));
      boolean isSelected = m == selected;
      row.setBackground(MotoColors.rounded(isSelected ? mColors.surfaceHigh : 0x00000000, dp(14)));
      LinearLayout texts = new LinearLayout(this);
      texts.setOrientation(LinearLayout.VERTICAL);
      texts.addView(text(m.name, 16, true, mColors.text));
      texts.addView(text(m.description, 12, false, mColors.textDim));
      row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
      boolean installed = MotoAsr.isInstalled(this, m);
      int progress = MotoAsr.progress(m);
      TextView action;
      if (progress >= 0)
        action = text("Downloading " + progress + "%", 13, true, mColors.textDim);
      else if (isSelected)
        action = text("In use", 13, true, mColors.ok);
      else if (installed)
        action = pill("Use", x -> MotoAsr.select(this, m));
      else
        action = pill("Download · " + m.sizeMb + " MB", x -> MotoAsr.download(this, m));
      row.addView(action);
      if (installed && progress < 0)
        row.setOnLongClickListener(x -> {
          new android.app.AlertDialog.Builder(this)
              .setMessage("Delete " + m.name + "?")
              .setPositiveButton("Delete", (d, w) -> MotoAsr.delete(this, m))
              .setNegativeButton("Cancel", null)
              .show();
          return true;
        });
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(4);
      mAsrList.addView(row, lp);
    }
    if (selected == null)
      mAsrList.addView(
          text("No model yet. The mic falls back to FUTO Voice Input if it is installed.", 12, false, mColors.warn));
  }

  @NonNull
  private View themeCard()
  {
    LinearLayout card = card("Theme");
    card.addView(text("Auto follows the light sensor.", 13, false, mColors.textDim));
    mThemeRow = new LinearLayout(this);
    mThemeRow.setOrientation(LinearLayout.HORIZONTAL);
    mThemeRow.setPadding(0, dp(10), 0, 0);
    card.addView(mThemeRow);
    return card;
  }

  private void renderTheme()
  {
    mThemeRow.removeAllViews();
    String current = getSharedPreferences("moto", Context.MODE_PRIVATE).getString("forced_theme", "auto");
    String[][] modes = {{"auto", "Auto"}, {"light", "Light"}, {"dark", "Dark"}};
    for (String[] m : modes)
    {
      boolean on = m[0].equals(current);
      TextView t = text(m[1], 15, true, on ? 0xFFFFFFFF : mColors.text);
      t.setGravity(Gravity.CENTER);
      t.setBackground(MotoColors.rounded(on ? mColors.accent : mColors.surfaceHigh, dp(20)));
      t.setOnClickListener(v -> {
        getSharedPreferences("moto", Context.MODE_PRIVATE).edit().putString("forced_theme", m[0]).apply();
        renderTheme();
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
      lp.rightMargin = dp(8);
      mThemeRow.addView(t, lp);
    }
  }

  @NonNull
  private View ignitionCard()
  {
    LinearLayout card = card("Ignition automation");
    card.setVisibility(View.GONE);
    MotoRoot.check(granted -> {
      if (!isFinishing())
        card.setVisibility(granted ? View.VISIBLE : View.GONE);
    });
    card.addView(switchRow("Follow the ignition", "Wakes and sleeps with the charger",
                           "Charger plugged: wake, location and Bluetooth on, airplane off. Unplugged: screen off, "
                               + "location off and airplane on after 15 s, Bluetooth off after 10 min. Bluetooth "
                               + "also goes off after 10 min with no device connected. Needs root.",
                           MotoIgnitionService.isEnabled(this), on -> MotoIgnitionService.setEnabled(this, on)));
    card.addView(switchRow("Power off when parked", "Off after 48 h unplugged",
                           "Turns the phone off after 48 h unplugged. Most phones won't turn back on by themselves "
                               + "when the bike starts, so leave this off unless yours boots on charger.",
                           MotoIgnitionService.isAutoOffEnabled(this),
                           on -> MotoIgnitionService.setAutoOffEnabled(this, on)));
    return card;
  }

  /// System pop-ups cover the map; RYDNEX shows the same notifications in its own banner. Needs root to change.
  private View popupsCard()
  {
    LinearLayout card = card("System notifications");
    card.setVisibility(View.GONE);
    MotoRoot.check(granted -> {
      if (!isFinishing())
        card.setVisibility(granted ? View.VISIBLE : View.GONE);
    });
    SharedPreferences prefs = getSharedPreferences("moto", MODE_PRIVATE);
    card.addView(switchRow("Hide system pop-ups", "Keeps Android pop-ups off the map",
                           "Stops Android's notification pop-ups over the map. Notifications still show in RYDNEX "
                               + "and in the notification shade, with their sounds. Needs root.",
                           prefs.getBoolean("hide_popups", false), on -> {
                             prefs.edit().putBoolean("hide_popups", on).apply();
                             MotoRoot.run("settings put global heads_up_notifications_enabled " + (on ? 0 : 1));
                           }));
    return card;
  }

  @NonNull
  private View mapsCard()
  {
    LinearLayout card = card("Maps");
    card.addView(text("Offline maps update automatically over Wi-Fi.", 13, false, mColors.textDim));
    TextView update = pill("Manage and update maps", v -> {
      Intent intent = new Intent(this, app.organicmaps.downloader.DownloaderActivity.class);
      intent.putExtra(app.organicmaps.downloader.DownloaderActivity.EXTRA_OPEN_DOWNLOADED, true);
      startActivity(intent);
    });
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
    lp.topMargin = dp(10);
    card.addView(update, lp);
    Framework.Params3dMode mode = new Framework.Params3dMode();
    Framework.nativeGet3dMode(mode);
    card.addView(switchRow("Light map", "No 3D buildings, keeps the phone cooler",
                           "Flat map without 3D buildings. Less work for the phone, so it stays cooler.",
                           !mode.enabled && !mode.buildings, on -> Framework.nativeSet3dMode(!on, !on)));
    return card;
  }

  @NonNull
  private View updateCard()
  {
    LinearLayout card = card("RYDNEX " + MotoUpdater.currentVersion());
    View title = card.getChildAt(0);
    card.removeView(title);
    LinearLayout head = new LinearLayout(this);
    head.setOrientation(LinearLayout.HORIZONTAL);
    head.setGravity(Gravity.CENTER_VERTICAL);
    head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    TextView action = pill("Check again", v -> {});
    head.addView(action, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)));
    card.addView(head);
    TextView status = text("", 14, true, mColors.text);
    status.setMaxLines(3);
    status.setPadding(0, dp(8), 0, 0);
    card.addView(status);
    TextView free = text("RYDNEX is free and not for sale. If you paid for it, ask for a refund and get the official "
                             + "build from github.com/edgarjuvianno/moto-nav. Only official builds receive updates.",
                         12, false, mColors.textDim);
    free.setMaxLines(5);
    free.setPadding(0, dp(8), 0, 0);
    card.addView(free);
    MotoUpdater.InstallCallback progress = new MotoUpdater.InstallCallback() {
      @Override
      public void onProgress(int percent)
      {
        action.setText("Downloading · " + percent + "%");
      }

      @Override
      public void onStatus(@NonNull String message, boolean finished)
      {
        status.setText(message);
        styleAction(action, finished ? "Check again" : "Please wait…", false);
        action.setEnabled(finished);
        if (finished)
          action.setOnClickListener(v -> checkUpdate(status, action, this));
      }
    };
    action.setOnClickListener(v -> checkUpdate(status, action, progress));
    if (MotoUpdater.isBusy())
    {
      action.setText("Please wait…");
      action.setEnabled(false);
    }
    else if (getIntent().getBooleanExtra(EXTRA_UPDATE_NOW, false))
      checkUpdate(status, action, progress, true);
    else
      checkUpdate(status, action, progress);
    return card;
  }

  /// Settings opened from the update alert: install the newer version right away.
  static final String EXTRA_UPDATE_NOW = "update_now";
  /// Opened from a feature that is off, such as the music card.
  static final String EXTRA_SETUP = "setup";

  private void styleAction(@NonNull TextView action, @NonNull String label, boolean primary)
  {
    action.setText(label);
    action.setTextColor(primary ? mColors.onAccent : mColors.text);
    action.setBackground(MotoColors.rounded(primary ? mColors.accent : mColors.surfaceHigh, dp(18)));
  }

  private void checkUpdate(@NonNull TextView status, @NonNull TextView action,
                           @NonNull MotoUpdater.InstallCallback progress)
  {
    checkUpdate(status, action, progress, false);
  }

  private void checkUpdate(@NonNull TextView status, @NonNull TextView action,
                           @NonNull MotoUpdater.InstallCallback progress, boolean installNow)
  {
    action.setEnabled(false);
    styleAction(action, "Checking…", false);
    MotoUpdater.check((release, error) -> {
      if (isFinishing())
        return;
      action.setEnabled(true);
      if (release == null)
      {
        status.setTextColor(mColors.textDim);
        status.setText(error == null ? "Couldn't check for updates" : error);
        styleAction(action, "Check again", false);
        return;
      }
      if (!release.isNewer())
      {
        status.setTextColor(mColors.ok);
        status.setText(
            "✓ Up to date · checked "
            + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date()));
        styleAction(action, "Check again", false);
        return;
      }
      String size = release.size > 0 ? " · " + Math.max(1, release.size / (1024 * 1024)) + " MB" : "";
      status.setTextColor(mColors.text);
      status.setText("Update " + release.version + " is ready" + size);
      styleAction(action, "Update now", true);
      Runnable install = () ->
      {
        action.setEnabled(false);
        styleAction(action, "Downloading…", false);
        MotoUpdater.downloadAndInstall(this, release, progress);
      };
      action.setOnClickListener(v -> install.run());
      if (installNow)
        install.run();
    });
  }

  @NonNull
  private View phoneLinkCard()
  {
    // One row: phone icon, title with the phone in use, chevron. The whole card opens the Phone link screen.
    LinearLayout card = card("");
    card.removeAllViews();
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    ImageView icon = new ImageView(this);
    icon.setImageResource(app.organicmaps.R.drawable.ic_moto_phone);
    icon.setColorFilter(mColors.accent);
    int pad = dp(9);
    icon.setPadding(pad, pad, pad, pad);
    GradientDrawable tile = MotoColors.rounded(mColors.accent, dp(12));
    tile.setAlpha(40);
    icon.setBackground(tile);
    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(44), dp(44));
    ilp.rightMargin = dp(14);
    row.addView(icon, ilp);
    LinearLayout texts = column();
    texts.addView(text("Phone link", 18, true, mColors.text));
    mPhoneLinkStatus = text("", 14, false, mColors.textDim);
    mPhoneLinkStatus.setSingleLine(true);
    texts.addView(mPhoneLinkStatus);
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    row.addView(text("›", 24, false, mColors.textDim));
    card.addView(row);
    card.setOnClickListener(v -> startActivity(new Intent(this, MotoPhoneLinkActivity.class)));
    return card;
  }

  /// A one-line summary; pairing and the phone's actions live on the Phone link screen.
  private void renderPhoneLink()
  {
    if (mPhoneLinkStatus == null)
      return;
    MotoLinkServer link = MotoLinkServer.get(this);
    String status;
    int dot = mColors.textDim;
    if (!link.isStarted())
      status = "Allow Nearby devices in Setup first";
    else if (link.isPairing())
    {
      status = "Ready to pair";
      dot = mColors.accent;
    }
    else if (!link.isPaired())
      status = link.getPhones().isEmpty() ? "No phone paired" : "No phone in use";
    else if (link.isLinked())
    {
      status = link.getPhoneName() + " in use · connected";
      dot = mColors.ok;
    }
    else
    {
      long seen = link.getLastSeen();
      status = link.getPhoneName() + " in use · " + (seen > 0 ? "seen " + ago(seen) : "not seen yet");
    }
    int count = link.getPhones().size();
    if (count > 1 && !link.isPairing())
      status += " · " + count + " phones";
    SpannableString line = new SpannableString("● " + status);
    line.setSpan(new ForegroundColorSpan(dot), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    mPhoneLinkStatus.setText(line);
  }

  @NonNull
  private static String ago(long time)
  {
    long min = Math.max(0, (System.currentTimeMillis() - time) / 60000);
    if (min < 1)
      return "just now";
    if (min < 60)
      return min + " min ago";
    if (min < 48 * 60)
      return (min / 60) + " h ago";
    return (min / 1440) + " days ago";
  }

  @NonNull
  private LinearLayout bareCard()
  {
    LinearLayout c = column();
    c.setPadding(dp(14), dp(10), dp(14), dp(10));
    c.setBackground(MotoColors.rounded(mColors.card, dp(20)));
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.setMargins(dp(4), dp(4), dp(4), dp(8));
    c.setLayoutParams(lp);
    return c;
  }

  @NonNull
  private TextView caption(@NonNull String s)
  {
    TextView t = text(s.toUpperCase(Locale.ROOT), 13, true, mColors.textDim);
    t.setLetterSpacing(0.05f);
    t.setPadding(0, dp(2), 0, 0);
    return t;
  }

  private void renderSetup()
  {
    if (mNeededCard == null)
      return;
    java.util.List<MotoSetup.Item> items = MotoSetup.items(this);
    int needed = 0;
    int done = 0;
    for (MotoSetup.Item item : items)
      if (item.required)
      {
        needed++;
        if (MotoSetup.isDone(this, item))
          done++;
      }
    mSetupDot.setVisibility(done < needed ? View.VISIBLE : View.GONE);

    mNeededCard.removeAllViews();
    mNeededCard.addView(caption("Needed · " + done + " of " + needed + " done"));
    LinearLayout bar = new LinearLayout(this);
    bar.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(3)));
    View fill = new View(this);
    fill.setBackground(MotoColors.rounded(mColors.accent, dp(3)));
    bar.addView(fill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, done));
    bar.addView(new View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, needed - done));
    LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
    barLp.topMargin = dp(6);
    mNeededCard.addView(bar, barLp);
    for (MotoSetup.Item item : items)
    {
      View action;
      if (MotoSetup.isDone(this, item))
        action = text("✓", 16, true, mColors.ok);
      else
      {
        String label = item == MotoSetup.Item.VOICE ? "Download" : item == MotoSetup.Item.HOME ? "Set" : "Allow";
        action = button(label, item.required, v -> fixSetup(item));
      }
      addSetupRow(mNeededCard, item.title, item.description, mColors.textDim, action);
    }

    mFeaturesCard.removeAllViews();
    int on = 0;
    for (MotoSetup.Feature f : MotoSetup.Feature.values())
      if (MotoSetup.isOn(this, f))
        on++;
    mFeaturesCard.addView(caption("Features · " + (on == 0 ? "off" : on + " on")));
    for (MotoSetup.Feature f : MotoSetup.Feature.values())
    {
      if (MotoSetup.wasRemoved(this, f))
      {
        addSetupRow(mFeaturesCard, f.title, "Turned off · " + f.permission + " was removed", mColors.warn,
                    button("Turn on", true, v -> turnOn(f)));
        continue;
      }
      boolean isOn = MotoSetup.isOn(this, f);
      SwitchCompat sw = new SwitchCompat(this);
      sw.setChecked(isOn);
      sw.setScaleX(1.25f);
      sw.setScaleY(1.25f);
      sw.setOnCheckedChangeListener((b, checked) -> {
        if (checked)
        {
          // Stays off until Android allows it.
          b.setChecked(false);
          turnOn(f);
        }
        else
          turnOff(f);
      });
      View row = addSetupRow(mFeaturesCard, f.title, isOn ? "On · " + f.permission + " allowed" : f.needs,
                             mColors.textDim, sw);
      row.setOnClickListener(v -> sw.toggle());
    }
  }

  @NonNull
  private TextView button(@NonNull String label, boolean primary, @NonNull View.OnClickListener onClick)
  {
    TextView b = text(label, 16, true, primary ? mColors.onAccent : mColors.text);
    b.setGravity(Gravity.CENTER);
    b.setPadding(dp(18), 0, dp(18), 0);
    b.setMinHeight(dp(48));
    b.setBackground(MotoColors.rounded(primary ? mColors.accent : mColors.surfaceHigh, dp(24)));
    b.setOnClickListener(onClick);
    return b;
  }

  /// A 64 dp row: title and one line under it, the action on the right; rows after the first get a divider.
  @NonNull
  private View addSetupRow(@NonNull LinearLayout card, @NonNull String title, @NonNull String sub, int subColor,
                           @NonNull View action)
  {
    if (card.getChildCount() > 0 && "row".equals(card.getChildAt(card.getChildCount() - 1).getTag()))
    {
      View line = new View(this);
      line.setBackgroundColor(mColors.surfaceHigh);
      card.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
    }
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(64));
    row.setTag("row");
    LinearLayout texts = column();
    TextView t = text(title, 18, true, mColors.text);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(t);
    TextView d = text(sub, 14, false, subColor);
    // A removed permission says why in full.
    d.setMaxLines(subColor == mColors.warn ? 2 : 1);
    d.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(d);
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.leftMargin = dp(10);
    lp.rightMargin = action instanceof SwitchCompat ? dp(8) : 0;
    row.addView(action, lp);
    card.addView(row);
    return row;
  }

  private void fixSetup(@NonNull MotoSetup.Item item)
  {
    switch (item)
    {
    case HOME:
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        requestRole(android.app.role.RoleManager.ROLE_HOME);
      else
        startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS));
      return;
    case VOICE: showPage(PAGE_VOICE); return;
    default:
      if (item == MotoSetup.Item.LOCATION)
        Config.setLocationRequested();
      String[] perms = MotoSetup.permissionsFor(item);
      if (perms.length > 0)
        mSetupPermissions.launch(perms);
    }
  }

  /// Explains the feature first; Continue opens Android's prompt or settings page, Not now leaves it off.
  private void turnOn(@NonNull MotoSetup.Feature f)
  {
    sheet(f.title, f.explain, f.lines, "Continue", () -> {
      if (MotoSetup.granted(this, f))
      {
        onFeatureAllowed(f);
        renderSetup();
        return;
      }
      mPendingFeature = f;
      switch (f)
      {
      case MUSIC:
        mPendingFeature = null;
        mAwaitingMusic = true;
        startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        return;
      case INTERCOM:
        if (MotoSetup.granted(this, MotoSetup.callLogPermissions()))
        {
          requestRole(android.app.role.RoleManager.ROLE_CALL_REDIRECTION);
          return;
        }
        break;
      default: break;
      }
      mSetupPermissions.launch(MotoSetup.permissionsFor(f));
    });
  }

  private void onFeatureAllowed(@NonNull MotoSetup.Feature f)
  {
    switch (f)
    {
    case INTERCOM:
      if (!MotoSetup.granted(this, f))
      {
        mPendingFeature = f;
        requestRole(android.app.role.RoleManager.ROLE_CALL_REDIRECTION);
        return;
      }
      MotoCallRedirect.setEnabled(this, true);
      return;
    case PHONE_LINK:
      MotoSetup.setWanted(this, f, true);
      MotoLinkServer.get(this).start();
      return;
    case VOICE_COMMANDS:
      MotoSetup.setWanted(this, f, true);
      if (MotoAsr.selected(this) == null)
      {
        showPage(PAGE_VOICE);
        Toast.makeText(this, "Pick a speech model to finish", Toast.LENGTH_LONG).show();
      }
      return;
    default: MotoSetup.setWanted(this, f, true);
    }
  }

  private void turnOff(@NonNull MotoSetup.Feature f)
  {
    if (f == MotoSetup.Feature.INTERCOM)
      MotoCallRedirect.setEnabled(this, false);
    else
      MotoSetup.setWanted(this, f, false);
    if (f == MotoSetup.Feature.PHONE_LINK)
      MotoLinkServer.get(this).stop();
    renderSetup();
  }

  /// Android 13+ greys out notification access for sideloaded apps until "Allow restricted settings".
  private void restrictedSettingsSheet()
  {
    sheet("Android blocked this for now",
          "Apps installed outside the Play Store need one extra step before notification access can be turned on.",
          new String[] {"1  Tap Open app info below", "2  Tap ⋮ in the top corner → Allow restricted settings",
                        "3  Come back and turn Music controls on again"},
          "Open app info",
          ()
              -> startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                          android.net.Uri.parse("package:" + getPackageName()))));
  }

  private void sheet(@NonNull String title, @NonNull String body, @NonNull String[] lines, @NonNull String action,
                     @NonNull Runnable onAction)
  {
    android.app.Dialog dialog = new android.app.Dialog(this);
    LinearLayout box = column();
    box.setPadding(dp(22), dp(20), dp(22), dp(20));
    box.setBackground(MotoColors.rounded(mColors.card, dp(26)));
    box.addView(text(title, 22, true, mColors.text));
    TextView p = text(body, 16, false, mColors.textDim);
    p.setPadding(0, dp(4), 0, dp(8));
    box.addView(p);
    for (String line : lines)
    {
      TextView l = text(line, 16, false, mColors.text);
      l.setPadding(0, dp(3), 0, dp(3));
      box.addView(l);
    }
    LinearLayout acts = new LinearLayout(this);
    acts.setGravity(Gravity.END);
    acts.setPadding(0, dp(14), 0, 0);
    acts.addView(button("Not now", false, v -> dialog.dismiss()));
    TextView go = button(action, true, v -> {
      dialog.dismiss();
      onAction.run();
    });
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.leftMargin = dp(8);
    acts.addView(go, lp);
    box.addView(acts);
    dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
    dialog.setContentView(box);
    android.view.Window w = dialog.getWindow();
    if (w != null)
    {
      w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
      w.setLayout(dp(480), ViewGroup.LayoutParams.WRAP_CONTENT);
    }
    dialog.show();
  }

  private void requestRole(@NonNull String role)
  {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)
      return;
    android.app.role.RoleManager rm = getSystemService(android.app.role.RoleManager.class);
    if (rm == null || !rm.isRoleAvailable(role))
    {
      Toast.makeText(this, "Not supported on this phone", Toast.LENGTH_LONG).show();
      return;
    }
    mSetupRole.launch(rm.createRequestRoleIntent(role));
  }

  @NonNull
  private View splashCard()
  {
    LinearLayout card = card("Splash");
    TextView hint = text("Shown when the screen turns on. Tap Light or Dark to pick a picture, such as your bike. "
                             + "It's cropped to fill the screen, so keep the lower right clear for the loading bar.",
                         13, false, mColors.textDim);
    hint.setMaxLines(5);
    card.addView(hint);
    LinearLayout thumbs = new LinearLayout(this);
    thumbs.setOrientation(LinearLayout.HORIZONTAL);
    thumbs.setPadding(0, dp(10), 0, 0);
    mSplashLight = splashThumb(false);
    mSplashDark = splashThumb(true);
    thumbs.addView(splashSlot("Light", mSplashLight),
                   new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    View gap = new View(this);
    thumbs.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
    thumbs.addView(splashSlot("Dark", mSplashDark),
                   new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    card.addView(thumbs);
    mSplashStatus = text("", 13, false, mColors.textDim);
    mSplashStatus.setPadding(0, dp(6), 0, 0);
    card.addView(mSplashStatus);
    LinearLayout buttons = new LinearLayout(this);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
    lp.topMargin = dp(8);
    lp.rightMargin = dp(10);
    buttons.addView(pill("Preview", v -> previewSplash()), lp);
    buttons.addView(pill("Use default", v -> {
                      MotoSplash.reset(this);
                      mSplashStatus.setText("Back to the default splash.");
                      renderSplashThumbs();
                    }), lp);
    card.addView(buttons);
    card.addView(switchRow("Falling petals", "Red petals drift across your own splash picture.",
                           MotoSplash.petals(this), on -> MotoSplash.setPetals(this, on)));
    renderSplashThumbs();
    return card;
  }

  @NonNull
  private ImageView splashThumb(boolean dark)
  {
    ImageView iv = new ImageView(this);
    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
    iv.setClipToOutline(true);
    iv.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(12)));
    iv.setOnClickListener(v -> {
      mPickDark = dark;
      mSplashPicker.launch(new PickVisualMediaRequest.Builder()
                               .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                               .build());
    });
    return iv;
  }

  @NonNull
  private View splashSlot(@NonNull String label, @NonNull ImageView thumb)
  {
    LinearLayout col = column();
    col.addView(thumb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)));
    TextView t = text(label, 13, true, mColors.text);
    t.setGravity(Gravity.CENTER);
    t.setPadding(0, dp(4), 0, 0);
    col.addView(t);
    return col;
  }

  private void renderSplashThumbs()
  {
    for (boolean dark : new boolean[] {false, true})
    {
      ImageView iv = dark ? mSplashDark : mSplashLight;
      android.graphics.Bitmap b = MotoSplash.thumbnail(this, dark);
      if (b == null && MotoSplash.hasCustom(this, !dark))
        b = MotoSplash.thumbnail(this, !dark);
      if (b == null)
      {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inSampleSize = 8;
        b = android.graphics.BitmapFactory.decodeResource(
            getResources(),
            dark ? app.organicmaps.R.drawable.moto_splash_dark : app.organicmaps.R.drawable.moto_splash_light, o);
      }
      iv.setImageBitmap(b);
    }
  }

  private void previewSplash()
  {
    ViewGroup content = findViewById(android.R.id.content);
    MotoSplashView splash = new MotoSplashView(this);
    splash.setClickable(true);
    splash.setElevation(dp(40));
    content.addView(
        splash, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    splash.start(2000L);
    Runnable close =
        () -> splash.animate().alpha(0f).setDuration(300L).withEndAction(() -> content.removeView(splash)).start();
    splash.setOnClickListener(v -> close.run());
    new Handler(Looper.getMainLooper()).postDelayed(close, 2600L);
  }

  @NonNull
  private View statusCard()
  {
    LinearLayout card = card("Device status");
    mStatus = text("", 14, false, mColors.text);
    mStatus.setLineSpacing(dp(3), 1f);
    card.addView(mStatus);
    return card;
  }

  private void renderStatus()
  {
    Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    StringBuilder sb = new StringBuilder();
    if (b != null)
    {
      int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
      int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
      float temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
      float volt = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f;
      int plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
      int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
      String state = status == BatteryManager.BATTERY_STATUS_CHARGING ? "charging"
                   : status == BatteryManager.BATTERY_STATUS_FULL     ? "full"
                   : plugged != 0                                     ? "plugged, not charging"
                                                                      : "on battery";
      sb.append(String.format(Locale.ENGLISH, "Battery  %d%% · %s\n", level * 100 / Math.max(1, scale), state));
      sb.append(String.format(Locale.ENGLISH, "Battery temperature  %.1f °C\n", temp));
      sb.append(String.format(Locale.ENGLISH, "Battery voltage  %.2f V\n", volt));
    }
    float cpu = MotoThermal.cpuTemp();
    if (cpu > 0)
      sb.append(String.format(Locale.ENGLISH, "CPU temperature  %.1f °C\n", cpu));
    ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
    if (am != null)
    {
      ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
      am.getMemoryInfo(mi);
      sb.append(String.format(Locale.ENGLISH, "Memory  %.1f of %.1f GB free\n", mi.availMem / 1e9, mi.totalMem / 1e9));
    }
    StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
    sb.append(String.format(Locale.ENGLISH, "Storage  %.1f of %.1f GB free\n", fs.getAvailableBytes() / 1e9,
                            fs.getTotalBytes() / 1e9));
    long up = SystemClock.elapsedRealtime() / 60000;
    sb.append(String.format(Locale.ENGLISH, "Uptime  %dh %02dm\n", up / 60, up % 60));
    sb.append("Android ").append(Build.VERSION.RELEASE).append(" · ").append(Build.MODEL);
    mStatus.setText(sb.toString());
  }

  private interface BoolSink
  {
    void set(boolean value);
  }

  private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener
  {
    @Override
    public void onStartTrackingTouch(SeekBar seekBar)
    {}

    @Override
    public void onStopTrackingTouch(SeekBar seekBar)
    {}
  }

  @NonNull
  private View switchRow(@NonNull String title, @NonNull String desc, boolean value, @NonNull BoolSink sink)
  {
    return switchRow(title, desc, null, value, sink);
  }

  /// A 52 dp row that toggles anywhere on it. With a full text, an info button opens it under the row.
  @NonNull
  private View switchRow(@NonNull String title, @NonNull String desc, @Nullable String full, boolean value,
                         @NonNull BoolSink sink)
  {
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(dp(52));
    row.setPadding(dp(10), dp(4), dp(10), dp(4));
    android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
    bg.addState(new int[] {android.R.attr.state_pressed}, MotoColors.rounded(mColors.surfaceHigh, dp(12)));
    bg.addState(new int[0], MotoColors.rounded(0, dp(12)));
    row.setBackground(bg);
    LinearLayout texts = new LinearLayout(this);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.addView(text(title, 16, true, mColors.text));
    TextView line = text(desc, 13, false, mColors.textDim);
    line.setSingleLine(true);
    line.setEllipsize(android.text.TextUtils.TruncateAt.END);
    texts.addView(line);
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    TextView more = null;
    if (full != null)
    {
      TextView fullText = text(full, 13, false, mColors.textDim);
      fullText.setPadding(dp(10), 0, dp(10), dp(8));
      fullText.setVisibility(View.GONE);
      more = fullText;
      ImageView info = new ImageView(this);
      info.setImageResource(app.organicmaps.R.drawable.ic_moto_info);
      info.setColorFilter(mColors.textDim);
      info.setPadding(dp(10), dp(10), dp(10), dp(10));
      info.setContentDescription("More");
      info.setOnClickListener(
          v -> fullText.setVisibility(fullText.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
      row.addView(info, new LinearLayout.LayoutParams(dp(40), dp(40)));
    }
    SwitchCompat sw = new SwitchCompat(this);
    sw.setChecked(value);
    sw.setOnCheckedChangeListener((b, on) -> sink.set(on));
    sw.setScaleX(1.25f);
    sw.setScaleY(1.25f);
    // Room on both sides for the 1.25x scale, which draws past the view's own bounds.
    LinearLayout.LayoutParams swlp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    swlp.leftMargin = dp(14);
    swlp.rightMargin = dp(8);
    row.addView(sw, swlp);
    row.setOnClickListener(v -> sw.toggle());
    box.addView(row);
    if (more != null)
      box.addView(more);
    return box;
  }

  @NonNull
  private View sliderRow(@NonNull SeekBar bar, @NonNull TextView value)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.addView(bar, new LinearLayout.LayoutParams(0, dp(40), 1f));
    value.setMinWidth(dp(52));
    value.setGravity(Gravity.END);
    row.addView(value);
    return row;
  }

  @NonNull
  private TextView label(@NonNull String s)
  {
    TextView t = text(s, 13, true, mColors.textDim);
    t.setPadding(0, dp(10), 0, 0);
    return t;
  }

  @NonNull
  private LinearLayout column()
  {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    return c;
  }

  @NonNull
  private LinearLayout card(@NonNull String title)
  {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setPadding(dp(18), dp(14), dp(18), dp(16));
    c.setBackground(MotoColors.rounded(mColors.card, dp(20)));
    TextView t = text(title, 18, true, mColors.text);
    t.setPadding(0, 0, 0, dp(4));
    c.addView(t);
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.setMargins(dp(4), dp(4), dp(4), dp(8));
    c.setLayoutParams(lp);
    return c;
  }

  @NonNull
  private TextView pill(@NonNull String label, @NonNull View.OnClickListener onClick)
  {
    TextView t = text(label, 14, true, mColors.text);
    t.setGravity(Gravity.CENTER);
    t.setPadding(dp(16), dp(10), dp(16), dp(10));
    t.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(18)));
    t.setOnClickListener(onClick);
    return t;
  }

  @NonNull
  private TextView text(@NonNull String s, int sp, boolean bold, int color)
  {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTextColor(color);
    t.setEllipsize(TextUtils.TruncateAt.END);
    if (bold)
      t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    return t;
  }
}
