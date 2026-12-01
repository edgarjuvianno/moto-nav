package app.organicmaps.moto;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/// Settings → Phone link: pairing with RYDNEX LINK and the paired phone, as two side-by-side cards like the design.
public final class MotoPhoneLinkActivity extends AppCompatActivity
{
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  private MotoColors mColors;
  private LinearLayout mLeft;
  private LinearLayout mRight;
  /// The line that changes every tick (countdown, battery, last seen); null when the state has none.
  @Nullable
  private TextView mLive;
  @Nullable
  private String mBuiltFor;

  private final Runnable mTick = new Runnable() {
    @Override
    public void run()
    {
      render();
      mHandler.postDelayed(this, 1000L);
    }
  };

  private int dp(float v)
  {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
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
    header.addView(pill("Back", false, v -> finish()));
    TextView title = text("Phone link", 20, true, mColors.text);
    title.setPadding(dp(16), 0, 0, 0);
    header.addView(title);
    root.addView(header);

    LinearLayout body = new LinearLayout(this);
    body.setOrientation(LinearLayout.HORIZONTAL);
    body.setPadding(dp(12), 0, dp(12), dp(14));
    mLeft = card();
    mRight = card();
    LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
    leftLp.rightMargin = dp(12);
    body.addView(mLeft, leftLp);
    body.addView(mRight, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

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
    MotoLinkServer.get(this).setListener(this::render);
    mHandler.post(mTick);
  }

  @Override
  protected void onPause()
  {
    super.onPause();
    MotoLinkServer.get(this).setListener(null);
    mHandler.removeCallbacks(mTick);
  }

  private void render()
  {
    MotoLinkServer link = MotoLinkServer.get(this);
    String key = link.isStarted() + "/" + link.isPairing() + "/" + link.isPaired() + "/" + link.isLinked() + "/"
               + link.isVersionMismatch() + "/" + link.getPhoneName();
    if (!key.equals(mBuiltFor))
    {
      mBuiltFor = key;
      mLeft.removeAllViews();
      mRight.removeAllViews();
      mLive = null;
      build(link);
    }
    if (mLive != null)
      mLive.setText(liveText(link));
  }

  private void build(@NonNull MotoLinkServer link)
  {
    if (!link.isStarted())
    {
      mLeft.addView(label("Phone link", mColors.accent));
      mLeft.addView(sub("Allow Nearby devices in Settings → Setup first."));
      mRight.setVisibility(View.INVISIBLE);
      return;
    }
    mRight.setVisibility(View.VISIBLE);
    if (link.isPairing() || !link.isPaired())
    {
      pairSteps(mLeft);
      LinearLayout top = column();
      if (link.isPairing())
      {
        top.addView(dotLabel("Ready to pair", mColors.accent));
        top.addView(sub("Visible as"));
        top.addView(big("RYDNEX"));
        mLive = sub("");
        top.addView(mLive);
        mRight.addView(top, grow());
        mRight.addView(pill("Cancel", false, v -> link.closePairing()), fill());
      }
      else
      {
        top.addView(dotLabel("No phone paired", mColors.textDim));
        top.addView(sub("Pairing stays open for 2 minutes. Start it, then tap Pair in RYDNEX LINK."));
        mRight.addView(top, grow());
        mRight.addView(pill("Pair phone", true, v -> link.openPairing()), fill());
      }
      return;
    }

    boolean linked = link.isLinked();
    boolean mismatch = link.isVersionMismatch();
    String phone = link.getPhoneName().isEmpty() ? "your phone" : link.getPhoneName();
    LinearLayout top = column();
    top.addView(dotLabel(mismatch ? "Update needed" : linked ? "Connected" : "Not connected",
                         mismatch ? mColors.bad : linked ? mColors.ok : mColors.textDim));
    top.addView(big(link.getPhoneName().isEmpty() ? "Phone" : link.getPhoneName()));
    mLive = sub("");
    mLive.setMaxLines(3);
    top.addView(mLive);
    if (!link.getPhoneApp().isEmpty())
      top.addView(sub("RYDNEX LINK " + link.getPhoneApp()));
    mLeft.addView(top, grow());
    LinearLayout buttons = new LinearLayout(this);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    TextView find = pill("Find phone", false, v -> {
      if (link.setFindPhone(true))
        startActivity(new Intent(this, app.organicmaps.MwmActivity.class)
                          .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
      else
        Toast.makeText(this, "Connect your phone first", Toast.LENGTH_SHORT).show();
    });
    find.setAlpha(linked && !mismatch ? 1f : 0.4f);
    LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(48), 1f);
    half.rightMargin = dp(8);
    buttons.addView(find, half);
    buttons.addView(pill("Forget phone", false, v -> {
      link.forgetPhone();
      Toast.makeText(this, "Also remove the phone from Bluetooth settings", Toast.LENGTH_LONG).show();
      startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
    }), new LinearLayout.LayoutParams(0, dp(48), 1f));
    mLeft.addView(buttons, fill());

    LinearLayout another = column();
    another.addView(label("Another phone", mColors.accent));
    TextView remembers = text("RYDNEX remembers one phone", 16, true, mColors.text);
    remembers.setPadding(0, dp(6), 0, 0);
    another.addView(remembers);
    another.addView(sub("Pairing a new phone replaces " + phone + "."));
    mRight.addView(another, grow());
    mRight.addView(pill("Pair new phone", true, v -> link.openPairing()), fill());
  }

  @NonNull
  private String liveText(@NonNull MotoLinkServer link)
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
    return seen > 0 ? "Last seen " + hm.format(new Date(seen)) : "Not seen yet";
  }

  private void pairSteps(@NonNull LinearLayout card)
  {
    card.addView(label("Pair a phone", mColors.accent));
    String[][] items = {{"Install RYDNEX LINK on your phone", "From Releases, next to RYDNEX"},
                        {"Open RYDNEX LINK and tap Pair", "Pick RYDNEX from the list"},
                        {"Confirm the code", "Both screens show the same 6 digits"}};
    for (int i = 0; i < items.length; ++i)
    {
      LinearLayout row = new LinearLayout(this);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setPadding(0, dp(12), 0, 0);
      TextView num = text(String.valueOf(i + 1), 13, true, mColors.text);
      num.setGravity(Gravity.CENTER);
      num.setBackground(MotoColors.oval(mColors.surfaceHigh));
      LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(dp(26), dp(26));
      numLp.rightMargin = dp(14);
      row.addView(num, numLp);
      LinearLayout texts = column();
      texts.addView(text(items[i][0], 16, true, mColors.text));
      texts.addView(sub(items[i][1]));
      row.addView(texts);
      card.addView(row);
    }
  }

  // ---- Views ----

  @NonNull
  private LinearLayout card()
  {
    LinearLayout c = column();
    c.setPadding(dp(20), dp(18), dp(20), dp(18));
    c.setBackground(MotoColors.rounded(mColors.card, dp(22)));
    return c;
  }

  @NonNull
  private LinearLayout column()
  {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    return c;
  }

  /// Takes the free height so buttons sit at the bottom of the card.
  @NonNull
  private LinearLayout.LayoutParams grow()
  {
    return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
  }

  @NonNull
  private LinearLayout.LayoutParams fill()
  {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
    lp.topMargin = dp(12);
    return lp;
  }

  @NonNull
  private TextView label(@NonNull String s, int color)
  {
    TextView t = text(s.toUpperCase(Locale.ENGLISH), 13, true, color);
    t.setLetterSpacing(0.08f);
    return t;
  }

  @NonNull
  private View dotLabel(@NonNull String s, int color)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    View dot = new View(this);
    dot.setBackground(MotoColors.oval(color));
    LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(10), dp(10));
    dotLp.rightMargin = dp(10);
    row.addView(dot, dotLp);
    row.addView(label(s, color));
    return row;
  }

  @NonNull
  private TextView big(@NonNull String s)
  {
    TextView t = text(s, 32, true, mColors.text);
    t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    t.setSingleLine(true);
    t.setPadding(0, dp(4), 0, dp(2));
    return t;
  }

  @NonNull
  private TextView sub(@NonNull String s)
  {
    TextView t = text(s, 15, false, mColors.textDim);
    t.setPadding(0, dp(4), 0, 0);
    return t;
  }

  @NonNull
  private TextView pill(@NonNull String label, boolean primary, @NonNull View.OnClickListener onClick)
  {
    TextView t = text(label, 16, true, primary ? 0xFFFFFFFF : mColors.text);
    t.setGravity(Gravity.CENTER);
    t.setPadding(dp(18), dp(10), dp(18), dp(10));
    t.setBackground(MotoColors.rounded(primary ? mColors.accent : mColors.surfaceHigh, dp(24)));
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
