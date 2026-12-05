package app.organicmaps.moto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import app.organicmaps.R;

// Navigation off and no forecast: speed in the weather slot, the same shape as the weather card (spec home-cards.html,
// state 3): big speed over KM/H, a divider, HEADING (mini compass) and ALTITUDE, and a GPS chip under them.
final class MotoSpeedCard extends LinearLayout
{
  private static final String[] kDirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

  private final TextView mSpeed;
  private final TextView mHeading;
  private final TextView mAltitude;
  private final Rose mRose;
  private final TextView mGps;

  MotoSpeedCard(@NonNull Context context)
  {
    super(context);
    setOrientation(HORIZONTAL);
    setGravity(Gravity.CENTER_VERTICAL);
    setPadding(dp(14), 0, dp(13), 0);
    GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {0xFF2B3446, 0xFF1A202B});
    bg.setCornerRadius(dp(24));
    setBackground(bg);

    LinearLayout speedCol = new LinearLayout(context);
    speedCol.setOrientation(VERTICAL);
    speedCol.setGravity(Gravity.CENTER_HORIZONTAL);
    mSpeed = text(39, 1f);
    mSpeed.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    mSpeed.setIncludeFontPadding(false);
    speedCol.addView(mSpeed);
    TextView unit = text(10, 0.65f);
    unit.setText("KM/H");
    unit.setLetterSpacing(0.06f);
    unit.setPadding(0, dp(3), 0, 0);
    speedCol.addView(unit);
    addView(speedCol, new LayoutParams(dp(76), ViewGroup.LayoutParams.WRAP_CONTENT));

    View divider = new View(context);
    divider.setBackgroundColor(0x2EFFFFFF);
    LayoutParams divLp = new LayoutParams(Math.max(1, dp(1) / 2), ViewGroup.LayoutParams.MATCH_PARENT);
    divLp.setMargins(dp(9), dp(14), dp(13), dp(14));
    addView(divider, divLp);

    LinearLayout right = new LinearLayout(context);
    right.setOrientation(VERTICAL);
    LinearLayout stats = new LinearLayout(context);
    stats.setOrientation(HORIZONTAL);
    mRose = new Rose(context);
    mHeading = text(17, 1f);
    stats.addView(stat("HEADING", mRose, dp(18), mHeading), new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    ImageView mountain = new ImageView(context);
    mountain.setImageResource(R.drawable.ic_moto_mountain);
    mountain.setColorFilter(0x99FFFFFF);
    mAltitude = text(17, 1f);
    stats.addView(stat("ALTITUDE", mountain, dp(15), mAltitude),
                  new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    right.addView(stats);
    mGps = text(9, 1f);
    mGps.setCompoundDrawablePadding(dp(4));
    mGps.setPadding(dp(6), dp(2), dp(7), dp(2));
    mGps.setBackground(MotoColors.rounded(0x1AFFFFFF, dp(10)));
    LayoutParams gpsLp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    gpsLp.topMargin = dp(8);
    right.addView(mGps, gpsLp);
    addView(right, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
  }

  @NonNull
  private LinearLayout stat(@NonNull String label, @NonNull View icon, int iconSize, @NonNull TextView value)
  {
    LinearLayout col = new LinearLayout(getContext());
    col.setOrientation(VERTICAL);
    TextView l = text(9, 0.6f);
    l.setTypeface(Typeface.DEFAULT_BOLD);
    l.setLetterSpacing(0.08f);
    l.setText(label);
    col.addView(l);
    LinearLayout row = new LinearLayout(getContext());
    row.setOrientation(HORIZONTAL);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.addView(icon, new LayoutParams(iconSize, iconSize));
    value.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    LayoutParams vLp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    vLp.leftMargin = dp(5);
    row.addView(value, vLp);
    LayoutParams rowLp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    rowLp.topMargin = dp(2);
    col.addView(row, rowLp);
    return col;
  }

  /// @param loc the latest fix, or null without one. @param gps chip text, @param gpsTint its colour.
  void update(@Nullable Location loc, @NonNull String gps, int gpsTint)
  {
    boolean fix = loc != null;
    mSpeed.setText(fix ? String.valueOf(loc.hasSpeed() ? Math.round(loc.getSpeed() * 3.6f) : 0) : "--");
    // Bearing is noise while standing still.
    boolean heading = fix && loc.hasBearing() && loc.hasSpeed() && loc.getSpeed() > 1.5f;
    mHeading.setText(heading ? kDirs[Math.round(loc.getBearing() / 45f) % 8] : "—");
    mRose.set(heading, heading ? loc.getBearing() : 0f);
    mAltitude.setText(fix && loc.hasAltitude() ? Math.round(loc.getAltitude()) + " m" : "—");
    mGps.setText(gps);
    mGps.setTextColor(gpsTint);
    Drawable icon = getContext().getDrawable(R.drawable.ic_moto_gps);
    if (icon != null)
    {
      icon = icon.mutate();
      icon.setTint(gpsTint);
      icon.setBounds(0, 0, dp(10), dp(10));
    }
    mGps.setCompoundDrawablesRelative(icon, null, null, null);
  }

  private int dp(float v)
  {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
  }

  @NonNull
  private TextView text(int sp, float alpha)
  {
    TextView t = new TextView(getContext());
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTextColor(Color.WHITE);
    t.setAlpha(alpha);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    return t;
  }

  /// A ring with a red north-pointing needle turned to the heading; just the ring without one.
  private static final class Rose extends View
  {
    private final Paint mRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mNeedle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private boolean mOn;
    private float mDeg;

    Rose(@NonNull Context context)
    {
      super(context);
      mRing.setStyle(Paint.Style.STROKE);
      mRing.setColor(0x59FFFFFF);
      mRing.setStrokeWidth(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1, getResources().getDisplayMetrics()));
    }

    void set(boolean on, float deg)
    {
      if (on == mOn && deg == mDeg)
        return;
      mOn = on;
      mDeg = deg;
      invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas)
    {
      float c = getWidth() / 2f;
      float r = c - mRing.getStrokeWidth();
      canvas.drawCircle(c, c, r, mRing);
      if (!mOn)
        return;
      canvas.save();
      canvas.rotate(mDeg, c, c);
      mPath.reset();
      mPath.moveTo(c, c - r * 0.75f);
      mPath.lineTo(c + r * 0.3f, c + r * 0.1f);
      mPath.lineTo(c - r * 0.3f, c + r * 0.1f);
      mPath.close();
      mNeedle.setColor(0xFFFF5A5A);
      canvas.drawPath(mPath, mNeedle);
      mPath.reset();
      mPath.moveTo(c, c + r * 0.75f);
      mPath.lineTo(c - r * 0.3f, c + r * 0.1f);
      mPath.lineTo(c + r * 0.3f, c + r * 0.1f);
      mPath.close();
      mNeedle.setColor(0x99FFFFFF);
      canvas.drawPath(mPath, mNeedle);
      canvas.restore();
    }
  }
}
