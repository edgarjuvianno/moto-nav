package app.organicmaps.moto;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.SystemClock;
import android.text.TextUtils;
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
  private ScrollView mScroll;
  private View mVoiceCardView;
  private View mAsrCardView;
  private TextView mSetupSummary;
  private LinearLayout mSetupList;
  @Nullable
  private MotoSetup.Item mPendingSetup;
  private final ActivityResultLauncher<String[]> mSetupPermissions =
      registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
        MotoSetup.Item item = mPendingSetup;
        boolean denied = result.containsValue(false);
        if (denied)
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
        else if (item == MotoSetup.Item.NEARBY)
        {
          MotoLinkServer.get(this).start();
        }
        else if (item == MotoSetup.Item.INTERCOM)
        {
          MotoCallRedirect.install(this);
          if (!MotoSetup.holdsRole(this, android.app.role.RoleManager.ROLE_CALL_REDIRECTION))
            requestRole(android.app.role.RoleManager.ROLE_CALL_REDIRECTION);
        }
        renderSetup();
      });
  private final ActivityResultLauncher<Intent> mSetupRole =
      registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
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
  private LinearLayout mPlacesList;
  private LinearLayout mThemeRow;
  private TextView mStatus;
  @Nullable
  private LinearLayout mPhoneLinkBody;
  /// The line that changes every tick (countdown, battery, last seen); null when the state has none.
  @Nullable
  private TextView mPhoneLinkLive;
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
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
  }

  @Override
  protected void onCreate(Bundle savedInstanceState)
  {
    super.onCreate(savedInstanceState);
    WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
    mColors = MotoColors.of(this);

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(mColors.background);

    LinearLayout header = new LinearLayout(this);
    header.setOrientation(LinearLayout.HORIZONTAL);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(dp(12), dp(10), dp(12), dp(10));
    header.addView(pill("Back", v -> finish()));
    TextView title = text("Settings", 20, true, mColors.text);
    title.setPadding(dp(16), 0, 0, 0);
    header.addView(title);
    root.addView(header);

    ScrollView scroll = new ScrollView(this);
    mScroll = scroll;
    LinearLayout content = new LinearLayout(this);
    content.setOrientation(LinearLayout.HORIZONTAL);
    content.setPadding(dp(8), 0, dp(8), dp(16));
    LinearLayout left = column();
    LinearLayout right = column();
    content.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));
    content.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    scroll.addView(content);
    root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

    left.addView(setupCard());
    left.addView(phoneLinkCard());
    mVoiceCardView = voiceCard();
    left.addView(mVoiceCardView);
    mAsrCardView = asrCard();
    left.addView(mAsrCardView);
    right.addView(placesCard());
    right.addView(themeCard());
    right.addView(splashCard());
    right.addView(ignitionCard());
    right.addView(mapsCard());
    right.addView(statusCard());
    right.addView(updateCard());

    ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
      Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
      v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
      return WindowInsetsCompat.CONSUMED;
    });
    setContentView(root);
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
    renderPlaces();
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
    card.addView(text("Download a voice to hear turn-by-turn directions. Voices work offline.", 13, false,
                      mColors.textDim));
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
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                   ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(4);
      mVoiceList.addView(row, lp);
    }
    if (selected == null)
      mVoiceList.addView(text("No voice installed yet. Navigation stays silent until you download one.", 12,
                              false, mColors.warn));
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
                          + "\"open Musicolet\".", 13, false, mColors.textDim));
    card.addView(label("Model"));
    mAsrList = new LinearLayout(this);
    mAsrList.setOrientation(LinearLayout.VERTICAL);
    card.addView(mAsrList);
    card.addView(switchRow("Intercom redial starts voice",
                           "Redial on your intercom starts listening instead of calling your last number.",
                           MotoCallRedirect.isEnabled(this), on -> {
                             MotoCallRedirect.setEnabled(this, on);
                             if (on && !MotoSetup.isDone(this, MotoSetup.Item.INTERCOM))
                               fixSetup(MotoSetup.Item.INTERCOM);
                             renderSetup();
                           }));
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
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                   ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(4);
      mAsrList.addView(row, lp);
    }
    if (selected == null)
      mAsrList.addView(text("No model yet. The mic falls back to FUTO Voice Input if it is installed.", 12, false,
                            mColors.warn));
  }

  @NonNull
  private View placesCard()
  {
    LinearLayout card = card("Saved places");
    card.addView(text("Say \"navigate to <name>\" or tap the star on the map. Tap a place to rename it, long-press to "
                          + "delete.", 13, false, mColors.textDim));
    mPlacesList = new LinearLayout(this);
    mPlacesList.setOrientation(LinearLayout.VERTICAL);
    mPlacesList.setPadding(0, dp(6), 0, 0);
    card.addView(mPlacesList);
    return card;
  }

  private void renderPlaces()
  {
    if (mPlacesList == null)
      return;
    mPlacesList.removeAllViews();
    java.util.List<MotoPlaces.Place> places = MotoPlaces.load(this);
    if (places.isEmpty())
    {
      mPlacesList.addView(text("No saved places. Use \u2606 Save during navigation or the star button on the map.", 12,
                               false, mColors.textDim));
      return;
    }
    for (MotoPlaces.Place p : places)
    {
      LinearLayout row = new LinearLayout(this);
      row.setOrientation(LinearLayout.VERTICAL);
      row.setPadding(dp(12), dp(8), dp(12), dp(8));
      row.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(14)));
      row.addView(text(p.nickname, 16, true, mColors.text));
      String sub = p.title.isEmpty() ? String.format(Locale.ENGLISH, "%.5f, %.5f", p.lat, p.lon) : p.title;
      row.addView(text(sub, 12, false, mColors.textDim));
      row.setOnClickListener(v -> {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setText(p.nickname);
        input.setSelectAllOnFocus(true);
        new android.app.AlertDialog.Builder(this)
            .setTitle("Rename")
            .setView(input)
            .setPositiveButton("Save", (d, w) -> {
              String nick = input.getText().toString().trim();
              if (!nick.isEmpty())
                MotoPlaces.rename(this, p, nick);
              renderPlaces();
            })
            .setNegativeButton("Cancel", null)
            .show();
      });
      row.setOnLongClickListener(v -> {
        new android.app.AlertDialog.Builder(this)
            .setMessage("Delete \"" + p.nickname + "\"?")
            .setPositiveButton("Delete", (d, w) -> {
              MotoPlaces.remove(this, p);
              renderPlaces();
            })
            .setNegativeButton("Cancel", null)
            .show();
        return true;
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                   ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(6);
      mPlacesList.addView(row, lp);
    }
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
    card.addView(switchRow("Follow the ignition",
                           "Charger plugged: wake, location and Bluetooth on, airplane off. Unplugged: screen off, "
                               + "then location and Bluetooth off and airplane on after 15 s. Needs root.",
                           MotoIgnitionService.isEnabled(this), on -> MotoIgnitionService.setEnabled(this, on)));
    card.addView(switchRow("Power off when parked",
                           "Turns the phone off after 48 h unplugged. Most phones won't turn back on by themselves "
                               + "when the bike starts, so leave this off unless yours boots on charger.",
                           MotoIgnitionService.isAutoOffEnabled(this),
                           on -> MotoIgnitionService.setAutoOffEnabled(this, on)));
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
    card.addView(switchRow("Light map", "Flat map without 3D buildings. Less work for the phone, so it stays cooler.",
                           !mode.enabled && !mode.buildings, on -> Framework.nativeSet3dMode(!on, !on)));
    return card;
  }

  @NonNull
  private View updateCard()
  {
    LinearLayout card = card("About");
    card.addView(text("RYDNEX " + MotoUpdater.currentVersion(), 14, true, mColors.text));
    TextView free = text("RYDNEX is free and not for sale. If you paid for it, ask for a refund and get the official "
                             + "build from github.com/edgarjuvianno/moto-nav. Only official builds receive updates.",
                         13, false, mColors.textDim);
    free.setMaxLines(5);
    free.setPadding(0, dp(4), 0, dp(6));
    card.addView(free);
    TextView status = text("Checks GitHub for the latest release.", 13, false, mColors.textDim);
    status.setMaxLines(4);
    status.setPadding(0, dp(4), 0, 0);
    card.addView(status);
    TextView action = pill("Check for updates", v -> {});
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
    lp.topMargin = dp(10);
    card.addView(action, lp);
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
        action.setText(finished ? "Check for updates" : "Please wait…");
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
    return card;
  }

  private void checkUpdate(@NonNull TextView status, @NonNull TextView action,
                           @NonNull MotoUpdater.InstallCallback progress)
  {
    action.setEnabled(false);
    action.setText("Checking…");
    MotoUpdater.check((release, error) -> {
      if (isFinishing())
        return;
      action.setEnabled(true);
      if (release == null)
      {
        status.setText(error == null ? "Couldn't check for updates" : error);
        action.setText("Check again");
        return;
      }
      if (!release.isNewer())
      {
        status.setText("You're on the latest version.");
        action.setText("Check again");
        return;
      }
      String size = release.size > 0 ? " · " + Math.max(1, release.size / (1024 * 1024)) + " MB" : "";
      String notes = release.notes.replaceAll("[#*`]", "").replaceAll("\\s+", " ").trim();
      status.setText("Version " + release.version + " is available" + size + (notes.isEmpty() ? "" : "\n" + notes));
      action.setText("Download and install");
      action.setOnClickListener(v -> {
        action.setEnabled(false);
        action.setText("Downloading…");
        MotoUpdater.downloadAndInstall(this, release, progress);
      });
    });
  }

  @NonNull
  private View phoneLinkCard()
  {
    LinearLayout card = card("Phone link");
    mPhoneLinkBody = column();
    card.addView(mPhoneLinkBody);
    return card;
  }

  /// Rebuilds the card when the link state changes and refreshes its live lines every tick, following the
  /// design: pairing steps, a "Ready to pair" box with the countdown, or the paired phone with its actions.
  private void renderPhoneLink()
  {
    if (mPhoneLinkBody == null)
      return;
    MotoLinkServer link = MotoLinkServer.get(this);
    String key = link.isStarted() + "/" + link.isPairing() + "/" + link.isPaired() + "/" + link.isLinked() + "/"
               + link.isVersionMismatch() + "/" + link.getPhoneName();
    if (!key.equals(mPhoneLinkBody.getTag()))
    {
      mPhoneLinkBody.setTag(key);
      mPhoneLinkBody.removeAllViews();
      mPhoneLinkLive = null;
      buildPhoneLink(link);
    }
    if (mPhoneLinkLive != null)
      mPhoneLinkLive.setText(phoneLinkLiveText(link));
  }

  private void buildPhoneLink(@NonNull MotoLinkServer link)
  {
    LinearLayout body = mPhoneLinkBody;
    if (!link.isStarted())
    {
      body.addView(text("Allow Nearby devices in Setup first.", 14, false, mColors.textDim));
      return;
    }
    if (link.isPairing())
    {
      body.addView(pairSteps());
      LinearLayout ready = column();
      ready.setPadding(dp(16), dp(12), dp(16), dp(14));
      ready.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(16)));
      ready.addView(statusLabel("Ready to pair", mColors.accent));
      TextView visible = text("Visible as", 13, false, mColors.textDim);
      visible.setPadding(0, dp(6), 0, 0);
      ready.addView(visible);
      TextView name = text("RYDNEX", 26, true, mColors.text);
      name.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
      ready.addView(name);
      mPhoneLinkLive = text("", 13, false, mColors.textDim);
      ready.addView(mPhoneLinkLive);
      LinearLayout.LayoutParams readyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                       ViewGroup.LayoutParams.WRAP_CONTENT);
      readyLp.topMargin = dp(10);
      body.addView(ready, readyLp);
      body.addView(actions(pill("Cancel", v -> link.closePairing())));
      if (link.isPaired())
        body.addView(note("Pairing a new phone replaces " + link.getPhoneName() + "."));
      return;
    }
    if (!link.isPaired())
    {
      body.addView(pairSteps());
      body.addView(actions(primaryPill("Pair phone", v -> link.openPairing())));
      return;
    }
    boolean linked = link.isLinked();
    boolean mismatch = link.isVersionMismatch();
    body.addView(statusLabel(mismatch ? "Update needed" : linked ? "Connected" : "Not connected",
                             mismatch ? mColors.bad : linked ? mColors.ok : mColors.textDim));
    TextView phone = text(link.getPhoneName().isEmpty() ? "Phone" : link.getPhoneName(), 26, true, mColors.text);
    phone.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    phone.setPadding(0, dp(2), 0, 0);
    body.addView(phone);
    mPhoneLinkLive = text("", 14, false, mColors.textDim);
    mPhoneLinkLive.setMaxLines(3);
    body.addView(mPhoneLinkLive);
    if (!link.getPhoneApp().isEmpty())
      body.addView(text("RYDNEX LINK " + link.getPhoneApp(), 14, false, mColors.textDim));
    View find = linked && !mismatch ? primaryPill("Find phone", v -> {
      if (link.setFindPhone(true))
        finish();
    }) : null;
    View forget = pill("Forget phone", v -> {
      link.forgetPhone();
      Toast.makeText(this, "Also remove the phone from Bluetooth settings", Toast.LENGTH_LONG).show();
      startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
    });
    body.addView(find == null ? actions(forget) : actions(find, forget));

    View div = new View(this);
    div.setBackgroundColor(mColors.surfaceHigh);
    LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                   Math.max(1, dp(1)));
    divLp.setMargins(0, dp(14), 0, dp(10));
    body.addView(div, divLp);
    body.addView(text("Another phone", 15, true, mColors.text));
    body.addView(note("RYDNEX remembers one phone. Pairing a new phone replaces " + link.getPhoneName() + "."));
    body.addView(actions(pill("Pair new phone", v -> link.openPairing())));
  }

  @NonNull
  private String phoneLinkLiveText(@NonNull MotoLinkServer link)
  {
    if (link.isPairing())
    {
      long left = (link.pairingRemainingMs() + 999) / 1000;
      return String.format(Locale.ENGLISH, "Waiting for your phone · %d:%02d", left / 60, left % 60);
    }
    SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
    if (link.isVersionMismatch())
      return link.getPhoneName() + " speaks protocol v" + link.getPhoneVersion() + ", RYDNEX needs v"
          + id.moto.link.protocol.Protocol.VERSION + ". Update the older app.";
    if (link.isLinked())
    {
      StringBuilder sb = new StringBuilder();
      int battery = link.getPhoneBattery();
      if (battery >= 0)
        sb.append("Battery ").append(battery).append('%').append(link.isPhoneCharging() ? " charging" : "").append(" · ");
      return sb.append("since ").append(hm.format(new Date(link.getLinkedSince()))).toString();
    }
    long seen = link.getLastSeen();
    String s = seen > 0 ? "Last seen " + hm.format(new Date(seen)) + ", " + ago(seen) : "Not seen yet";
    return link.isAdvertising() ? s + " · waiting for the phone" : s;
  }

  /// The three pairing steps from the design, numbered.
  @NonNull
  private View pairSteps()
  {
    LinearLayout steps = column();
    steps.addView(text("Pair a phone", 15, true, mColors.text));
    String[][] items = {{"Install RYDNEX LINK on your phone", "From Releases, next to RYDNEX"},
                        {"Open RYDNEX LINK and tap Pair", "Pick RYDNEX from the list"},
                        {"Confirm the code", "Both screens show the same 6 digits"}};
    for (int i = 0; i < items.length; ++i)
    {
      LinearLayout row = new LinearLayout(this);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setPadding(0, dp(8), 0, 0);
      TextView num = text(String.valueOf(i + 1), 12, true, mColors.text);
      num.setGravity(Gravity.CENTER);
      num.setBackground(MotoColors.oval(mColors.surfaceHigh));
      LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(dp(24), dp(24));
      numLp.rightMargin = dp(12);
      row.addView(num, numLp);
      LinearLayout texts = column();
      texts.addView(text(items[i][0], 14, true, mColors.text));
      texts.addView(text(items[i][1], 12, false, mColors.textDim));
      row.addView(texts);
      steps.addView(row);
    }
    return steps;
  }

  @NonNull
  private View statusLabel(@NonNull String label, int color)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    View dot = new View(this);
    dot.setBackground(MotoColors.oval(color));
    LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
    dotLp.rightMargin = dp(8);
    row.addView(dot, dotLp);
    TextView t = text(label.toUpperCase(Locale.ENGLISH), 12, true, color);
    t.setLetterSpacing(0.08f);
    row.addView(t);
    return row;
  }

  @NonNull
  private TextView note(@NonNull String s)
  {
    TextView t = text(s, 13, false, mColors.textDim);
    t.setMaxLines(3);
    t.setPadding(0, dp(4), 0, 0);
    return t;
  }

  @NonNull
  private View actions(@NonNull View... buttons)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(0, dp(12), 0, 0);
    for (View b : buttons)
    {
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
      lp.rightMargin = dp(8);
      row.addView(b, lp);
    }
    return row;
  }

  @NonNull
  private TextView primaryPill(@NonNull String label, @NonNull View.OnClickListener onClick)
  {
    TextView t = pill(label, onClick);
    t.setTextColor(0xFFFFFFFF);
    t.setBackground(MotoColors.rounded(mColors.accent, dp(18)));
    return t;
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
  private View setupCard()
  {
    LinearLayout card = card("Setup");
    mSetupSummary = text("", 13, false, mColors.textDim);
    card.addView(mSetupSummary);
    mSetupList = column();
    mSetupList.setPadding(0, dp(6), 0, 0);
    card.addView(mSetupList);
    return card;
  }

  private void renderSetup()
  {
    if (mSetupList == null)
      return;
    mSetupList.removeAllViews();
    java.util.List<MotoSetup.Item> required = new java.util.ArrayList<>();
    java.util.List<MotoSetup.Item> optional = new java.util.ArrayList<>();
    for (MotoSetup.Item item : MotoSetup.items(this))
      if (!MotoSetup.isDone(this, item))
        (item.required ? required : optional).add(item);
    for (MotoSetup.Item item : required)
      mSetupList.addView(setupRow(item, false));
    if (!optional.isEmpty())
    {
      TextView h = text("Optional", 13, true, mColors.textDim);
      h.setPadding(0, dp(required.isEmpty() ? 2 : 10), 0, dp(2));
      mSetupList.addView(h);
      for (MotoSetup.Item item : optional)
        mSetupList.addView(setupRow(item, false));
    }
    if (!required.isEmpty())
      mSetupSummary.setText(required.size() + (required.size() == 1 ? " step" : " steps") + " left to finish setup");
    else if (!optional.isEmpty())
      mSetupSummary.setText("RYDNEX is ready. These extras are optional.");
    else
      mSetupSummary.setText("✓ Everything is set up.");
    mSetupSummary.setTextColor(required.isEmpty() && optional.isEmpty() ? mColors.ok : mColors.textDim);
  }

  @NonNull
  private View setupRow(@NonNull MotoSetup.Item item, boolean done)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(0, dp(6), 0, dp(6));
    LinearLayout texts = column();
    texts.addView(text(item.title, 15, true, mColors.text));
    TextView d = text(item.description, 12, false, mColors.textDim);
    d.setMaxLines(2);
    texts.addView(d);
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    if (done)
    {
      TextView ok = text("✓ Done", 14, true, mColors.ok);
      ok.setPadding(dp(12), 0, dp(4), 0);
      row.addView(ok);
    }
    else
    {
      String label = item == MotoSetup.Item.VOICE || item == MotoSetup.Item.VOICE_INPUT ? "Download"
                   : item == MotoSetup.Item.HOME || item == MotoSetup.Item.MEDIA ? "Set" : "Allow";
      TextView b = pill(label, v -> fixSetup(item));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
      lp.leftMargin = dp(10);
      row.addView(b, lp);
    }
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
    case VOICE:
      mScroll.smoothScrollTo(0, mVoiceCardView.getTop());
      return;
    case VOICE_INPUT:
      mScroll.smoothScrollTo(0, mAsrCardView.getTop());
      return;
    case MEDIA:
      startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
      return;
    case INTERCOM:
      if (MotoSetup.granted(this, MotoSetup.callLogPermissions()))
      {
        requestRole(android.app.role.RoleManager.ROLE_CALL_REDIRECTION);
        return;
      }
      break;
    default:
      break;
    }
    String[] perms = MotoSetup.permissionsFor(item);
    if (perms.length == 0)
      return;
    mPendingSetup = item;
    mSetupPermissions.launch(perms);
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
    thumbs.addView(splashSlot("Light", mSplashLight), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    View gap = new View(this);
    thumbs.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
    thumbs.addView(splashSlot("Dark", mSplashDark), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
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
    card.addView(switchRow("Falling petals", "Red petals drift across your own splash picture.", MotoSplash.petals(this),
                           on -> MotoSplash.setPetals(this, on)));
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
        b = android.graphics.BitmapFactory.decodeResource(getResources(),
                                                          dark ? app.organicmaps.R.drawable.moto_splash_dark
                                                               : app.organicmaps.R.drawable.moto_splash_light, o);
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
    content.addView(splash, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                       ViewGroup.LayoutParams.MATCH_PARENT));
    splash.start(2000L);
    Runnable close = () -> splash.animate().alpha(0f).setDuration(300L).withEndAction(() -> content.removeView(splash)).start();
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
                   : plugged != 0                                      ? "plugged, not charging"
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
    public void onStartTrackingTouch(SeekBar seekBar) {}

    @Override
    public void onStopTrackingTouch(SeekBar seekBar) {}
  }

  @NonNull
  private View switchRow(@NonNull String title, @NonNull String desc, boolean value, @NonNull BoolSink sink)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(0, dp(10), 0, 0);
    LinearLayout texts = new LinearLayout(this);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.addView(text(title, 15, true, mColors.text));
    texts.addView(text(desc, 12, false, mColors.textDim));
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    SwitchCompat sw = new SwitchCompat(this);
    sw.setChecked(value);
    sw.setOnCheckedChangeListener((b, on) -> sink.set(on));
    row.addView(sw);
    return row;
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
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                 ViewGroup.LayoutParams.WRAP_CONTENT);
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
