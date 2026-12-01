package id.moto.link;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/// Full screen, over the lock screen, while RYDNEX rings this phone.
public final class FindActivity extends Activity implements FindPhone.Listener
{
  private final Handler mHandler = new Handler(Looper.getMainLooper());
  private TextView mCountdown;
  private final Runnable mTick = new Runnable() {
    @Override
    public void run()
    {
      long left = Math.max(0, FindPhone.stopsAt() - SystemClock.elapsedRealtime()) / 1000;
      mCountdown.setText(String.format(Locale.ROOT, "Ringing at full volume · stops in %d:%02d", left / 60,
                                       left % 60));
      mHandler.postDelayed(this, 500L);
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
    setShowWhenLocked(true);
    setTurnScreenOn(true);
    boolean dark = getResources().getConfiguration().isNightModeActive();
    int accent = dark ? 0xFFF01826 : 0xFFD8101C;

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setGravity(Gravity.CENTER);
    root.setBackgroundColor(accent);
    root.setPadding(dp(28), dp(28), dp(28), dp(28));

    TextView bell = new TextView(this);
    bell.setText("🔔");
    bell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44);
    bell.setGravity(Gravity.CENTER);
    GradientDrawable ring = new GradientDrawable();
    ring.setShape(GradientDrawable.OVAL);
    ring.setColor(0x2EFFFFFF);
    ring.setStroke(dp(3), 0x59FFFFFF);
    bell.setBackground(ring);
    root.addView(bell, new LinearLayout.LayoutParams(dp(140), dp(140)));

    TextView title = new TextView(this);
    title.setText("RYDNEX is looking for this phone");
    title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
    title.setTypeface(Fonts.condensedBold(this));
    title.setTextColor(0xFFFFFFFF);
    title.setGravity(Gravity.CENTER);
    title.setPadding(0, dp(32), 0, dp(8));
    root.addView(title);

    mCountdown = new TextView(this);
    mCountdown.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
    mCountdown.setTextColor(0xD9FFFFFF);
    mCountdown.setGravity(Gravity.CENTER);
    root.addView(mCountdown);

    TextView found = new TextView(this);
    found.setText("Found it");
    found.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
    found.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    found.setTextColor(accent);
    found.setGravity(Gravity.CENTER);
    found.setPadding(0, dp(16), 0, dp(16));
    GradientDrawable pill = new GradientDrawable();
    pill.setColor(0xFFFFFFFF);
    pill.setCornerRadius(dp(30));
    found.setBackground(pill);
    found.setOnClickListener(v -> FindPhone.stop(true));
    LinearLayout.LayoutParams foundLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                      ViewGroup.LayoutParams.WRAP_CONTENT);
    foundLp.topMargin = dp(40);
    root.addView(found, foundLp);

    setContentView(root);
  }

  @Override
  protected void onResume()
  {
    super.onResume();
    if (!FindPhone.isRinging())
    {
      finish();
      return;
    }
    FindPhone.setListener(this);
    mHandler.post(mTick);
  }

  @Override
  protected void onPause()
  {
    super.onPause();
    FindPhone.setListener(null);
    mHandler.removeCallbacks(mTick);
  }

  @Override
  public void onFindStopped()
  {
    finish();
  }
}
