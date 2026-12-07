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
  private SwitchCompat mAsrSwitch;
  private LinearLayout mThemeRow;
  private TextView mThemeHint;
  private final TextView[] mTiles = new TextView[6];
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
    mPages[PAGE_VOICE] = voicePage();
    mPages[3] = page(ignitionCard(), roadCard());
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

  /// Voice page: guidance voice left, voice input right; both lists scroll inside their card.
  @NonNull
  private View voicePage()
  {
    LinearLayout page = new LinearLayout(this);
    page.setOrientation(LinearLayout.HORIZONTAL);
    page.setPadding(0, dp(4), 0, dp(10));

    TextView test = button("▶ Test", false, v -> {
      if (MotoVoices.selected(this) == null)
        Toast.makeText(this, "Download a voice first", Toast.LENGTH_SHORT).show();
      else if (TtsPlayer.getState() == TtsPlayer.State.READY_ON)
        TtsPlayer.INSTANCE.speak("In two hundred meters, turn right. Then, you have arrived.");
      else
        Toast.makeText(this, "Voice is loading, try again in a moment", Toast.LENGTH_SHORT).show();
    });
    mVoiceList = column();
    page.addView(listCard("Guidance voice", test, mVoiceList), cardParams());

    mAsrSwitch = new SwitchCompat(this);
    mAsrSwitch.setScaleX(1.25f);
    mAsrSwitch.setScaleY(1.25f);
    mAsrList = column();
    page.addView(listCard("Voice input", mAsrSwitch, mAsrList), cardParams());
    return page;
  }

  /// A full-height half of the page.
  @NonNull
  private LinearLayout.LayoutParams cardParams()
  {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MATCH, 1f);
    lp.setMargins(dp(4), dp(4), dp(4), 0);
    return lp;
  }

  private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;

  @NonNull
  private View listCard(@NonNull String title, @NonNull View action, @NonNull LinearLayout list)
  {
    LinearLayout card = bareCard();
    LinearLayout capRow = new LinearLayout(this);
    capRow.setGravity(Gravity.CENTER_VERTICAL);
    capRow.setMinimumHeight(dp(48));
    capRow.addView(caption(title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    LinearLayout.LayoutParams alp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    alp.rightMargin = action instanceof SwitchCompat ? dp(8) : 0;
    capRow.addView(action, alp);
    card.addView(capRow);
    ScrollView scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    // Fades into the card where more rows follow.
    scroll.setVerticalFadingEdgeEnabled(true);
    scroll.setFadingEdgeLength(dp(40));
    scroll.addView(list);
    card.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));
    return card;
  }

  /// A list row; the one in use sits on a tint without dividers around it.
  @NonNull
  private View listRow(@NonNull LinearLayout list, @NonNull String title, @NonNull String sub, @NonNull View action,
                       boolean current)
  {
    View row = addSetupRow(list, title, sub, mColors.textDim, action);
    if (current)
    {
      int before = list.getChildCount() - 2;
      if (before >= 0 && "div".equals(list.getChildAt(before).getTag()))
        list.removeViewAt(before);
      row.setTag("cur");
      row.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(14)));
      row.setPadding(dp(8), 0, dp(8), 0);
      LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) row.getLayoutParams();
      lp.leftMargin = -dp(8);
      lp.rightMargin = -dp(8);
      row.setLayoutParams(lp);
    }
    return row;
  }

  @NonNull
  private View actionFor(int progress, boolean selected, boolean installed, @NonNull String size, @NonNull Runnable use,
                         @NonNull Runnable download)
  {
    if (progress >= 0)
      return text("Downloading " + progress + "%", 16, true, mColors.textDim);
    if (selected)
      return text("In use", 16, true, mColors.ok);
    if (installed)
      return button("Use", false, v -> use.run());
    return button("Download · " + size, false, v -> download.run());
  }

  private void confirmDelete(@NonNull View row, @NonNull String what, @NonNull Runnable delete)
  {
    row.setOnLongClickListener(x -> {
      new android.app.AlertDialog.Builder(this)
          .setMessage("Delete " + what + "?")
          .setPositiveButton("Delete", (d, w) -> delete.run())
          .setNegativeButton("Cancel", null)
          .show();
      return true;
    });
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
      boolean installed = MotoVoices.isInstalled(this, v);
      int progress = MotoVoices.progress(v);
      View row = listRow(mVoiceList, v.name, v.description,
                         actionFor(progress, v == selected, installed, "63 MB",
                                   () -> MotoVoices.select(this, v), () -> MotoVoices.download(this, v)),
                         v == selected);
      if (installed && progress < 0)
        confirmDelete(row, "the " + v.name + " voice", () -> MotoVoices.delete(this, v));
    }
    addSetupRow(mVoiceList, "Speed", "", mColors.textDim, speedStepper());
    SwitchCompat streets = new SwitchCompat(this);
    streets.setChecked(Config.TTS.getAnnounceStreets());
    streets.setScaleX(1.25f);
    streets.setScaleY(1.25f);
    streets.setOnCheckedChangeListener((b, on) -> Config.TTS.setAnnounceStreets(on));
    addSetupRow(mVoiceList, "Street names", "Read with each turn", mColors.textDim, streets)
        .setOnClickListener(v -> streets.toggle());
  }

  @NonNull
  private View speedStepper()
  {
    return stepper(() -> String.format(Locale.ENGLISH, "%.2f×", MotoVoices.speed(this)), dir -> {
      float speed = Math.round((MotoVoices.speed(this) + dir * 0.1f) * 10) / 10f;
      MotoVoices.setSpeed(this, Math.max(0.7f, Math.min(1.5f, speed)));
    });
  }

  private interface Label
  {
    @NonNull
    String get();
  }

  private interface Step
  {
    void apply(int dir);
  }

  /// − value +, with 48 dp round buttons.
  @NonNull
  private View stepper(@NonNull Label label, @NonNull Step onStep)
  {
    LinearLayout step = new LinearLayout(this);
    step.setGravity(Gravity.CENTER_VERTICAL);
    TextView value = text(label.get(), 18, true, mColors.text);
    value.setGravity(Gravity.CENTER);
    for (int i = 0; i < 2; i++)
    {
      int dir = i == 0 ? -1 : 1;
      TextView b = text(i == 0 ? "−" : "+", 24, true, mColors.text);
      b.setGravity(Gravity.CENTER);
      b.setBackground(MotoColors.oval(mColors.surfaceHigh));
      b.setOnClickListener(v -> {
        onStep.apply(dir);
        value.setText(label.get());
      });
      if (i == 1)
        step.addView(value, new LinearLayout.LayoutParams(dp(62), ViewGroup.LayoutParams.WRAP_CONTENT));
      step.addView(b, new LinearLayout.LayoutParams(dp(48), dp(48)));
    }
    return step;
  }

  @Override
  public void onModelsChanged()
  {
    renderAsr();
  }

  private void renderAsr()
  {
    if (mAsrList == null)
      return;
    mAsrSwitch.setOnCheckedChangeListener(null);
    mAsrSwitch.setChecked(MotoSetup.isOn(this, MotoSetup.Feature.VOICE_COMMANDS));
    mAsrSwitch.setOnCheckedChangeListener((b, on) -> toggleFeature(b, MotoSetup.Feature.VOICE_COMMANDS, on));
    mAsrList.removeAllViews();
    MotoAsr.Model selected = MotoAsr.selected(this);
    for (MotoAsr.Model m : MotoAsr.MODELS)
    {
      boolean installed = MotoAsr.isInstalled(this, m);
      int progress = MotoAsr.progress(m);
      View row = listRow(mAsrList, m.name, m.description,
                         actionFor(progress, m == selected, installed, m.sizeMb + " MB",
                                   () -> MotoAsr.select(this, m), () -> MotoAsr.download(this, m)),
                         m == selected);
      if (installed && progress < 0)
        confirmDelete(row, m.name, () -> MotoAsr.delete(this, m));
    }
    addFeatureRow(mAsrList, MotoSetup.Feature.INTERCOM, "Intercom redial starts voice",
                  "Redial listens instead of calling");
  }

  @NonNull
  private View themeCard()
  {
    LinearLayout card = bareCard();
    card.addView(caption("Theme"));
    mThemeRow = new LinearLayout(this);
    mThemeRow.setPadding(dp(4), dp(4), dp(4), dp(4));
    mThemeRow.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(16)));
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.topMargin = dp(8);
    card.addView(mThemeRow, lp);
    mThemeHint = text("", 14, false, mColors.textDim);
    mThemeHint.setPadding(dp(2), dp(6), 0, dp(4));
    card.addView(mThemeHint);
    addSwitchRow(card, "Falling petals", "Over your own splash", MotoSplash.petals(this),
                 on -> MotoSplash.setPetals(this, on));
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
      TextView t = text(m[1], 16, true, on ? mColors.onAccent : mColors.text);
      t.setGravity(Gravity.CENTER);
      t.setBackground(on ? MotoColors.rounded(mColors.accent, dp(12)) : null);
      t.setOnClickListener(v -> {
        getSharedPreferences("moto", Context.MODE_PRIVATE).edit().putString("forced_theme", m[0]).apply();
        renderTheme();
      });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1f);
      lp.leftMargin = mThemeRow.getChildCount() > 0 ? dp(4) : 0;
      mThemeRow.addView(t, lp);
    }
    mThemeHint.setText(current.equals("auto") ? "Auto: light sensor · now " + (mColors.dark ? "Dark" : "Light")
                                              : "Always " + current);
  }

  @NonNull
  private View ignitionCard()
  {
    LinearLayout card = bareCard();
    card.setVisibility(View.GONE);
    MotoRoot.check(granted -> {
      if (!isFinishing())
        card.setVisibility(granted ? View.VISIBLE : View.GONE);
    });
    card.addView(caption("Ignition"));
    addSwitchRow(card, "Follow the ignition", "Wakes and sleeps with the charger", MotoIgnitionService.isEnabled(this),
                 on -> MotoIgnitionService.setEnabled(this, on));
    addSwitchRow(card, "Power off when parked", "After unplugged for", MotoIgnitionService.isAutoOffEnabled(this),
                 on -> MotoIgnitionService.setAutoOffEnabled(this, on));
    int step = MotoIgnitionService.AUTO_OFF_STEP_HOURS;
    addSetupRow(
        card, "Off after", "", mColors.textDim,
        stepper(()
                    -> MotoIgnitionService.autoOffHours(this) + " h",
                dir -> MotoIgnitionService.setAutoOffHours(this, MotoIgnitionService.autoOffHours(this) + dir * step)));
    return card;
  }

  @NonNull
  private View roadCard()
  {
    LinearLayout card = bareCard();
    card.addView(caption("On the road"));
    // System pop-ups cover the map; RYDNEX shows the same notifications in its own banner. Needs root.
    SharedPreferences prefs = getSharedPreferences("moto", MODE_PRIVATE);
    View popups = addSwitchRow(card, "Hide system pop-ups", "Keeps Android pop-ups off the map",
                               prefs.getBoolean("hide_popups", false), on -> {
                                 prefs.edit().putBoolean("hide_popups", on).apply();
                                 MotoRoot.run("settings put global heads_up_notifications_enabled " + (on ? 0 : 1));
                               });
    double meters = 0;
    long from = MotoTripsActivity.startOfWeek();
    for (MotoTrips.Trip t : MotoTrips.get(this).load())
      if (t.start >= from)
        meters += t.meters;
    addSetupRow(card, "Trips this week", MotoTripsActivity.km(meters) + " · auto recorded", mColors.textDim,
                button("Open", false, v -> startActivity(new Intent(this, MotoTripsActivity.class))));
    View divider = card.getChildAt(card.indexOfChild(popups) + 1);
    popups.setVisibility(View.GONE);
    divider.setVisibility(View.GONE);
    MotoRoot.check(granted -> {
      if (isFinishing())
        return;
      popups.setVisibility(granted ? View.VISIBLE : View.GONE);
      divider.setVisibility(granted ? View.VISIBLE : View.GONE);
    });
    return card;
  }

  @NonNull
  private View addSwitchRow(@NonNull LinearLayout card, @NonNull String title, @NonNull String sub, boolean value,
                            @NonNull BoolSink sink)
  {
    SwitchCompat sw = new SwitchCompat(this);
    sw.setChecked(value);
    sw.setScaleX(1.25f);
    sw.setScaleY(1.25f);
    sw.setOnCheckedChangeListener((b, on) -> sink.set(on));
    View row = addSetupRow(card, title, sub, mColors.textDim, sw);
    row.setOnClickListener(v -> sw.toggle());
    return row;
  }

  @NonNull
  private ImageView infoButton(@NonNull String title, @NonNull String body)
  {
    ImageView info = new ImageView(this);
    info.setImageResource(app.organicmaps.R.drawable.ic_moto_info);
    info.setColorFilter(mColors.textDim);
    info.setPadding(dp(12), dp(12), dp(12), dp(12));
    info.setContentDescription("More");
    info.setOnClickListener(v -> sheet(title, body, new String[0], "", () -> {}));
    return info;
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
    LinearLayout card = bareCard();
    card.addView(caption("RYDNEX"));
    TextView version = text(MotoUpdater.currentVersion(), 32, true, mColors.text);
    version.setPadding(0, dp(4), 0, 0);
    card.addView(version);
    TextView status = text("", 16, true, mColors.text);
    status.setMaxLines(3);
    status.setPadding(0, dp(4), 0, dp(10));
    card.addView(status);
    LinearLayout actionRow = new LinearLayout(this);
    TextView action = button("Check again", false, v -> {});
    actionRow.addView(action);
    card.addView(actionRow);
    LinearLayout freeRow = new LinearLayout(this);
    freeRow.setGravity(Gravity.CENTER_VERTICAL);
    freeRow.setPadding(0, dp(6), 0, 0);
    freeRow.addView(text("Free, not for sale. Only official builds get updates.", 14, false, mColors.textDim),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    freeRow.addView(infoButton("RYDNEX " + MotoUpdater.currentVersion(),
                               "RYDNEX is free and not for sale. If you paid for it, ask for a refund and get the "
                                   + "official build from github.com/edgarjuvianno/moto-nav. Only official builds "
                                   + "receive updates.\n\nAndroid " + Build.VERSION.RELEASE + " · " + Build.MODEL),
                    new LinearLayout.LayoutParams(dp(48), dp(48)));
    card.addView(freeRow);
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
    action.setBackground(MotoColors.rounded(primary ? mColors.accent : mColors.surfaceHigh, dp(24)));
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
            "✓ Up to date · "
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
      addFeatureRow(mFeaturesCard, f, f.title, f.needs);
    renderAsr();
  }

  /// A feature's switch, or its reason and Turn on once Android took the permission away.
  private void addFeatureRow(@NonNull LinearLayout card, @NonNull MotoSetup.Feature f, @NonNull String title,
                             @NonNull String offSub)
  {
    if (MotoSetup.wasRemoved(this, f))
    {
      addSetupRow(card, title, "Turned off · " + f.permission + " was removed", mColors.warn,
                  button("Turn on", true, v -> turnOn(f)));
      return;
    }
    boolean isOn = MotoSetup.isOn(this, f);
    SwitchCompat sw = new SwitchCompat(this);
    sw.setChecked(isOn);
    sw.setScaleX(1.25f);
    sw.setScaleY(1.25f);
    sw.setOnCheckedChangeListener((b, checked) -> toggleFeature(b, f, checked));
    addSetupRow(card, title, isOn ? "On · " + f.permission + " allowed" : offSub, mColors.textDim, sw)
        .setOnClickListener(v -> sw.toggle());
  }

  private void toggleFeature(@NonNull android.widget.CompoundButton sw, @NonNull MotoSetup.Feature f, boolean on)
  {
    if (on)
    {
      // Stays off until Android allows it.
      sw.setOnCheckedChangeListener(null);
      sw.setChecked(false);
      sw.setOnCheckedChangeListener((b, checked) -> toggleFeature(b, f, checked));
      turnOn(f);
    }
    else
      turnOff(f);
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
      line.setTag("div");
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
    d.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
    d.setEllipsize(TextUtils.TruncateAt.END);
    texts.addView(d);
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.leftMargin = dp(10);
    // Plain text ("In use", "✓") lines up with the label inside buttons, not with their edge.
    boolean plainText =
        action instanceof TextView && !(action instanceof SwitchCompat) && !action.hasOnClickListeners();
    lp.rightMargin = action instanceof SwitchCompat ? dp(8) : plainText ? dp(18) : 0;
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
    // Without an action it only explains: one OK.
    if (!action.isEmpty())
      acts.addView(button("Not now", false, v -> dialog.dismiss()));
    TextView go = button(action.isEmpty() ? "OK" : action, true, v -> {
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
    LinearLayout card = bareCard();
    LinearLayout capRow = new LinearLayout(this);
    capRow.setGravity(Gravity.CENTER_VERTICAL);
    capRow.addView(caption("Splash"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    capRow.addView(infoButton("Splash", "Shown when the screen turns on. Tap Light or Dark to pick a picture, such as "
                                            + "your bike. It's cropped to fill the screen, so keep the lower right "
                                            + "clear for the loading bar."),
                   new LinearLayout.LayoutParams(dp(48), dp(48)));
    card.addView(capRow);
    LinearLayout thumbs = new LinearLayout(this);
    mSplashLight = splashThumb(false);
    mSplashDark = splashThumb(true);
    thumbs.addView(splashSlot("Light", mSplashLight, !mColors.dark),
                   new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    thumbs.addView(new View(this), new LinearLayout.LayoutParams(dp(10), 1));
    thumbs.addView(splashSlot("Dark", mSplashDark, mColors.dark),
                   new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    card.addView(thumbs);
    mSplashStatus = text("", 14, false, mColors.textDim);
    mSplashStatus.setPadding(0, dp(4), 0, 0);
    card.addView(mSplashStatus);
    LinearLayout buttons = new LinearLayout(this);
    buttons.setPadding(0, dp(8), 0, dp(4));
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.rightMargin = dp(8);
    buttons.addView(button("Preview", false, v -> previewSplash()), lp);
    buttons.addView(button("Use default", false, v -> {
                      MotoSplash.reset(this);
                      mSplashStatus.setText("Back to the default splash.");
                      renderSplashThumbs();
                    }), lp);
    card.addView(buttons);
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

  /// The ring marks the picture showing now, the one for the current theme.
  @NonNull
  private View splashSlot(@NonNull String label, @NonNull ImageView thumb, boolean now)
  {
    LinearLayout col = column();
    android.widget.FrameLayout ring = new android.widget.FrameLayout(this);
    ring.setPadding(dp(5), dp(5), dp(5), dp(5));
    if (now)
    {
      android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
      d.setCornerRadius(dp(17));
      d.setStroke(dp(3), mColors.accent);
      ring.setBackground(d);
    }
    ring.addView(thumb, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(72)));
    col.addView(ring);
    TextView t = text(now ? label + " · now" : label, 14, true, mColors.text);
    t.setGravity(Gravity.CENTER);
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
    LinearLayout card = bareCard();
    card.addView(caption("Device"));
    String[] labels = {"Battery", "Batt °C", "Voltage", "CPU °C", "RAM free", "Storage"};
    for (int r = 0; r < 2; r++)
    {
      LinearLayout row = new LinearLayout(this);
      for (int c = 0; c < 3; c++)
      {
        LinearLayout tile = column();
        tile.setPadding(dp(10), dp(8), dp(10), dp(8));
        tile.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(14)));
        tile.addView(text(labels[r * 3 + c], 14, false, mColors.textDim));
        TextView value = text("—", 20, true, mColors.text);
        value.setSingleLine(true);
        tile.addView(value);
        mTiles[r * 3 + c] = value;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = c > 0 ? dp(8) : 0;
        row.addView(tile, lp);
      }
      LinearLayout.LayoutParams lp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.topMargin = dp(8);
      card.addView(row, lp);
    }
    mStatus = text("", 14, false, mColors.textDim);
    mStatus.setPadding(0, dp(8), 0, dp(4));
    card.addView(mStatus);
    return card;
  }

  private void tile(int index, @NonNull String value, boolean warn)
  {
    mTiles[index].setText(value);
    mTiles[index].setTextColor(warn ? mColors.warn : mColors.text);
  }

  /// A tile turns amber when hot (over 45 °C) or low.
  private void renderStatus()
  {
    Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    String state = "";
    if (b != null)
    {
      int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100
                / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
      float temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
      int plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
      int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
      state = status == BatteryManager.BATTERY_STATUS_CHARGING ? "Charging · "
            : status == BatteryManager.BATTERY_STATUS_FULL     ? "Full · "
            : plugged != 0                                     ? "Plugged, not charging · "
                                                               : "On battery · ";
      tile(0, level + "%", level < 20);
      tile(1, String.format(Locale.ENGLISH, "%.1f°", temp), temp > 45);
      tile(2, String.format(Locale.ENGLISH, "%.2f V", b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f), false);
    }
    float cpu = MotoThermal.cpuTemp();
    if (cpu > 0)
      tile(3, String.format(Locale.ENGLISH, "%.1f°", cpu), cpu > 45);
    ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
    if (am != null)
    {
      ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
      am.getMemoryInfo(mi);
      tile(4, String.format(Locale.ENGLISH, "%.1f GB", mi.availMem / 1e9), mi.lowMemory);
    }
    double free = new StatFs(Environment.getDataDirectory().getPath()).getAvailableBytes() / 1e9;
    tile(5, String.format(Locale.ENGLISH, "%.0f GB", free), free < 2);
    mStatus.setText(state + "up " + SystemClock.elapsedRealtime() / 3_600_000L + " h");
  }

  private interface BoolSink
  {
    void set(boolean value);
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
