package app.organicmaps.moto;

import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/// Settings → Phone link: the phone list on the left, the selected phone or the pairing steps on the right.
public final class MotoPhoneLinkActivity extends AppCompatActivity
{
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  private MotoColors mColors;
  private LinearLayout mLeft;
  private LinearLayout mRight;
  private TextView mPairNew;
  /// The line that changes every tick (countdown, battery, last seen); null when the state has none.
  @Nullable
  private TextView mLive;
  @Nullable
  private TextView mLiveTime;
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
    header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    mPairNew = pill("+  Pair new phone", true, v -> MotoLinkServer.get(this).openPairing());
    header.addView(mPairNew);
    root.addView(header);

    LinearLayout body = new LinearLayout(this);
    body.setOrientation(LinearLayout.HORIZONTAL);
    body.setPadding(dp(12), 0, dp(12), dp(14));
    mLeft = card();
    mRight = card();
    mLeft.setPadding(dp(12), dp(12), dp(12), dp(16));
    LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 36f);
    leftLp.rightMargin = dp(12);
    body.addView(mLeft, leftLp);
    body.addView(mRight, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 64f));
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
      mLiveTime = null;
      build(link);
    }
    renderLive(link);
  }

  private void build(@NonNull MotoLinkServer link)
  {
    mPairNew.setVisibility(link.isStarted() && link.isPaired() && !link.isPairing() ? View.VISIBLE : View.GONE);
    if (!link.isStarted())
    {
      mLeft.addView(label("Phone link", mColors.accent));
      mLeft.addView(sub("Allow Nearby devices in Settings → Setup first."));
      mRight.setVisibility(View.INVISIBLE);
      return;
    }
    mRight.setVisibility(View.VISIBLE);
    boolean linked = link.isLinked();
    boolean mismatch = link.isVersionMismatch();

    // Left: the phone list. RYDNEX still remembers one phone.
    if (link.isPaired())
    {
      mLeft.addView(phoneRow(link.getPhoneName(), mismatch ? "Update needed" : linked ? "Connected" : "Not connected",
                             mismatch ? mColors.bad : linked ? mColors.ok : mColors.textDim, !link.isPairing()));
      mLeft.addView(new View(this), grow());
      mLeft.addView(sub("RYDNEX remembers one phone. Pairing a new phone replaces this one."));
    }
    else
      mLeft.addView(sub("No phone paired yet."));

    // Right: pairing steps, or the phone in use.
    if (link.isPairing() || !link.isPaired())
    {
      LinearLayout top = column();
      if (link.isPairing())
      {
        top.addView(dotLabel("Ready to pair · visible as RYDNEX", mColors.accent));
        mLive = sub("");
        top.addView(mLive);
      }
      else
        top.addView(dotLabel("No phone paired", mColors.textDim));
      pairSteps(top);
      mRight.addView(top, grow());
      if (link.isPairing())
        mRight.addView(pill("Cancel", false, v -> link.closePairing()), fill());
      else
        mRight.addView(pill("Pair phone", true, v -> link.openPairing()), fill());
      return;
    }

    LinearLayout top = column();
    top.addView(dotLabel(mismatch ? "Update needed" : linked ? "Connected" : "Not connected",
                         mismatch ? mColors.bad : linked ? mColors.ok : mColors.textDim));
    top.addView(big(link.getPhoneName()));
    LinearLayout chips = new LinearLayout(this);
    chips.setOrientation(LinearLayout.HORIZONTAL);
    chips.setPadding(0, dp(10), 0, 0);
    mLive = chip(chips, "Battery");
    mLiveTime = chip(chips, linked ? "Connected since" : "Last seen");
    chip(chips, "App").setText(link.getPhoneApp().isEmpty() ? "–" : "LINK " + link.getPhoneApp());
    top.addView(chips);
    if (mismatch)
    {
      TextView why = sub(link.getPhoneName() + " speaks protocol v" + link.getPhoneVersion() + ", RYDNEX needs v"
                         + id.moto.link.protocol.Protocol.VERSION + ". Update the older app.");
      why.setPadding(0, dp(10), 0, 0);
      top.addView(why);
    }
    mRight.addView(top, grow());

    LinearLayout buttons = new LinearLayout(this);
    buttons.setOrientation(LinearLayout.HORIZONTAL);
    TextView find = pill("Find phone", true, v -> {
      if (link.setFindPhone(true))
        startActivity(new Intent(this, app.organicmaps.MwmActivity.class)
                          .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
      else
        Toast.makeText(this, "Connect your phone first", Toast.LENGTH_SHORT).show();
    });
    find.setAlpha(linked && !mismatch ? 1f : 0.4f);
    LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, dp(48), 2f);
    wide.rightMargin = dp(8);
    buttons.addView(find, wide);
    LinearLayout.LayoutParams one = new LinearLayout.LayoutParams(0, dp(48), 1f);
    one.rightMargin = dp(8);
    buttons.addView(pill("Rename", false, v -> rename(link)), one);
    TextView forget = pill("Forget", false, v -> confirmForget(link));
    forget.setTextColor(mColors.accent);
    buttons.addView(forget, new LinearLayout.LayoutParams(0, dp(48), 1f));
    mRight.addView(buttons, fill());
  }

  @NonNull
  private View phoneRow(@NonNull String name, @NonNull String status, int statusColor, boolean selected)
  {
    LinearLayout row = new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(12), dp(10), dp(10), dp(10));
    GradientDrawable bg = MotoColors.rounded(mColors.surfaceHigh, dp(14));
    if (selected)
      bg.setStroke(dp(2), mColors.accent);
    row.setBackground(bg);
    ImageView icon = new ImageView(this);
    icon.setImageResource(app.organicmaps.R.drawable.ic_moto_phone);
    icon.setColorFilter(mColors.text);
    int pad = dp(7);
    icon.setPadding(pad, pad, pad, pad);
    icon.setBackground(MotoColors.rounded(mColors.card, dp(10)));
    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(36), dp(36));
    ilp.rightMargin = dp(12);
    row.addView(icon, ilp);
    LinearLayout texts = column();
    TextView n = text(name, 16, true, mColors.text);
    n.setSingleLine(true);
    texts.addView(n);
    SpannableString line = new SpannableString("● " + status);
    line.setSpan(new ForegroundColorSpan(statusColor), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    TextView st = text("", 13, false, mColors.textDim);
    st.setText(line);
    texts.addView(st);
    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    TextView badge = text("In use", 11, true, mColors.onAccent);
    badge.setPadding(dp(7), dp(2), dp(7), dp(2));
    badge.setBackground(MotoColors.rounded(mColors.accent, dp(6)));
    row.addView(badge);
    return row;
  }

  /// A small box with a dim caption over a value; returns the value view.
  @NonNull
  private TextView chip(@NonNull LinearLayout parent, @NonNull String caption)
  {
    LinearLayout box = column();
    box.setPadding(dp(12), dp(8), dp(12), dp(8));
    box.setBackground(MotoColors.rounded(mColors.surfaceHigh, dp(12)));
    box.addView(text(caption, 13, false, mColors.textDim));
    TextView value = text("–", 17, true, mColors.text);
    value.setSingleLine(true);
    box.addView(value);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    if (parent.getChildCount() > 0)
      lp.leftMargin = dp(8);
    parent.addView(box, lp);
    return value;
  }

  private void rename(@NonNull MotoLinkServer link)
  {
    EditText input = new EditText(this);
    input.setSingleLine(true);
    input.setText(link.getPhoneName());
    input.setSelectAllOnFocus(true);
    new AlertDialog.Builder(this)
        .setTitle("Rename phone")
        .setView(input)
        .setPositiveButton("Save", (d, w) -> link.setPhoneAlias(input.getText().toString()))
        .setNegativeButton("Cancel", null)
        .show();
  }

  private void confirmForget(@NonNull MotoLinkServer link)
  {
    new AlertDialog.Builder(this)
        .setTitle("Forget " + link.getPhoneName() + "?")
        .setMessage("RYDNEX stops connecting to it. Pair it again to use it.")
        .setPositiveButton("Forget", (d, w) -> {
          link.forgetPhone();
          Toast.makeText(this, "Also remove the phone from Bluetooth settings", Toast.LENGTH_LONG).show();
          startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
        })
        .setNegativeButton("Cancel", null)
        .show();
  }

  private void renderLive(@NonNull MotoLinkServer link)
  {
    if (mLive == null)
      return;
    if (link.isPairing())
    {
      long left = (link.pairingRemainingMs() + 999) / 1000;
      mLive.setText(String.format(Locale.ENGLISH, "Waiting for your phone · %d:%02d", left / 60, left % 60));
      return;
    }
    SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
    int battery = link.getPhoneBattery();
    mLive.setText(battery < 0 ? "–" : battery + "%" + (link.isPhoneCharging() ? " ⚡" : ""));
    if (mLiveTime != null)
    {
      long time = link.isLinked() ? link.getLinkedSince() : link.getLastSeen();
      mLiveTime.setText(time > 0 ? hm.format(new Date(time)) : "Not seen yet");
    }
  }

  private void pairSteps(@NonNull LinearLayout card)
  {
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
