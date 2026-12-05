package app.organicmaps.moto;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import app.organicmaps.R;
import id.moto.link.protocol.Forecast;
import id.moto.link.protocol.Messages;
import java.util.Locale;

// The phone's forecast, one layout in both modes (spec home-cards.html): temperature, "condition · H L", the rain
// line, and a small sky icon on the right, on a sky gradient for the condition and day / night. Navigation only scales
// it down. White on sky in light and dark themes. Tapping it opens the forecast panel.
final class MotoWeatherCard extends FrameLayout
{
  /// From this chance of rain an hour counts as likely rain: "Rain from", the highlighted panel hour.
  static final int kRainPop = 40;

  private final boolean mNav;
  private final ImageView mSky;
  private final LinearLayout mRow;
  private final TextView mTemp;
  private final TextView mLine1;
  private final TextView mLine2;
  /// Loading placeholder or "No weather"; replaces the row.
  private final LinearLayout mState;
  private final ImageView mStateIcon;
  private final TextView mStateTitle;
  private final TextView mStateText;
  private final View mBar1;
  private final View mBar2;

  /// @param nav the shorter card under the direction card while navigating.
  MotoWeatherCard(@NonNull Context context, boolean nav)
  {
    super(context);
    mNav = nav;
    setOutlineProvider(new ViewOutlineProvider() {
      @Override
      public void getOutline(View view, Outline outline)
      {
        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(24));
      }
    });
    setClipToOutline(true);

    mRow = new LinearLayout(context);
    mRow.setOrientation(LinearLayout.HORIZONTAL);
    mRow.setGravity(Gravity.CENTER_VERTICAL);
    mRow.setPadding(dp(nav ? 12 : 14), 0, dp(nav ? 12 : 14), 0);
    mTemp = text(nav ? 30 : 37);
    mTemp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    mTemp.setIncludeFontPadding(false);
    mRow.addView(mTemp);
    LinearLayout col = new LinearLayout(context);
    col.setOrientation(LinearLayout.VERTICAL);
    mLine1 = text(nav ? 11 : 14);
    mLine1.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    col.addView(mLine1);
    mLine2 = text(nav ? 10 : 13);
    mLine2.setCompoundDrawablePadding(dp(4));
    LinearLayout.LayoutParams l2 =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    l2.topMargin = dp(nav ? 1 : 3);
    col.addView(mLine2, l2);
    LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    colLp.leftMargin = dp(nav ? 9 : 12);
    mRow.addView(col, colLp);
    mSky = new ImageView(context);
    mSky.setScaleType(ImageView.ScaleType.FIT_CENTER);
    LinearLayout.LayoutParams skyLp = new LinearLayout.LayoutParams(dp(nav ? 30 : 37), dp(nav ? 30 : 37));
    skyLp.leftMargin = dp(6);
    mRow.addView(mSky, skyLp);
    addView(mRow, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    mState = new LinearLayout(context);
    mState.setOrientation(LinearLayout.HORIZONTAL);
    mState.setGravity(Gravity.CENTER_VERTICAL);
    mState.setPadding(dp(nav ? 12 : 14), 0, dp(nav ? 12 : 14), 0);
    mStateIcon = new ImageView(context);
    mStateIcon.setImageResource(R.drawable.ic_moto_cloud_off);
    mStateIcon.setAlpha(0.55f);
    mState.addView(mStateIcon, new LinearLayout.LayoutParams(dp(22), dp(22)));
    mBar1 = new View(context);
    mBar1.setBackground(MotoColors.rounded(0x24FFFFFF, dp(8)));
    mState.addView(mBar1, new LinearLayout.LayoutParams(dp(nav ? 36 : 52), dp(nav ? 26 : 36)));
    LinearLayout stateCol = new LinearLayout(context);
    stateCol.setOrientation(LinearLayout.VERTICAL);
    mStateTitle = text(nav ? 11 : 13);
    mStateTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    stateCol.addView(mStateTitle);
    mStateText = text(nav ? 10 : 11);
    mStateText.setAlpha(0.75f);
    stateCol.addView(mStateText);
    mBar2 = new View(context);
    mBar2.setBackground(MotoColors.rounded(0x24FFFFFF, dp(5)));
    stateCol.addView(mBar2, new LinearLayout.LayoutParams(dp(110), dp(9)));
    LinearLayout.LayoutParams stateColLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    stateColLp.leftMargin = dp(nav ? 9 : 12);
    mState.addView(stateCol, stateColLp);
    mState.setVisibility(GONE);
    addView(mState, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
  }

  private int dp(float v)
  {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
  }

  @NonNull
  private TextView text(int sp)
  {
    TextView t = new TextView(getContext());
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTextColor(Color.WHITE);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    return t;
  }

  static int rainColor(@NonNull MotoColors c)
  {
    return Color.luminance(c.card) < 0.5f ? 0xFF5EA2FF : 0xFF1E63C8;
  }

  /// @param age "updated 2 h ago" when the forecast is over an hour old, else null; it takes the H / L place.
  void render(@NonNull Messages.Weather w, boolean day, @Nullable String age)
  {
    showState(false);
    boolean wet = wetNow(w);
    mSky.setImageResource(icon(w.code, wet, day));
    int[] g = skyGradient(w.code, wet, day);
    setBackground(gradient(g[0], g[1]));
    mTemp.setText(w.temp + "°");
    String cond = Forecast.name(w.code);
    String tail = age != null ? age : w.hi == Integer.MIN_VALUE ? null : "H " + w.hi + "° L " + w.lo + "°";
    mLine1.setText(tail == null ? cond : cond + " · " + tail);
    mLine2.setText(rainLine(w));
    Drawable drop = getContext().getDrawable(R.drawable.ic_moto_drop);
    if (drop != null)
    {
      drop = drop.mutate();
      drop.setTint(0xFF7CC0FF);
      int s = dp(mNav ? 10 : 13);
      drop.setBounds(0, 0, s, s);
    }
    mLine2.setCompoundDrawablesRelative(drop, null, null, null);
  }

  /// Phone linked, first forecast not in yet.
  void renderLoading()
  {
    showState(true);
    setBackground(gradient(0xFF24345E, 0xFF121A33));
    mStateIcon.setVisibility(GONE);
    mBar1.setVisibility(VISIBLE);
    mBar2.setVisibility(VISIBLE);
    mStateTitle.setVisibility(GONE);
    mStateText.setText("Getting weather…");
    ((LinearLayout.LayoutParams) mStateText.getLayoutParams()).bottomMargin = dp(4);
  }

  /// No forecast at all: "No weather" and why.
  void renderNone(@NonNull String why)
  {
    showState(true);
    setBackground(gradient(0xFF2B3446, 0xFF1A202B));
    mStateIcon.setVisibility(VISIBLE);
    mBar1.setVisibility(GONE);
    mBar2.setVisibility(GONE);
    mStateTitle.setVisibility(VISIBLE);
    mStateTitle.setText("No weather");
    mStateText.setText(why);
  }

  private void showState(boolean state)
  {
    mState.setVisibility(state ? VISIBLE : GONE);
    mRow.setVisibility(state ? GONE : VISIBLE);
  }

  @NonNull
  private GradientDrawable gradient(int top, int bottom)
  {
    GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {top, bottom});
    g.setCornerRadius(dp(24));
    return g;
  }

  static boolean wetNow(@NonNull Messages.Weather w)
  {
    return !w.hours.isEmpty() && Forecast.isWet(w.hours.get(0));
  }

  @NonNull
  static String range(@NonNull Messages.Weather w)
  {
    return w.hi == Integer.MIN_VALUE ? "" : "H " + w.hi + "°  ·  L " + w.lo + "°";
  }

  @NonNull
  static CharSequence rainLine(@NonNull Messages.Weather w)
  {
    boolean wetNow = wetNow(w);
    String head;
    String tail = null;
    if (wetNow)
    {
      head = "Raining now";
      for (Messages.Weather.Hour h : w.hours)
        if (!Forecast.isWet(h))
        {
          tail = String.format(Locale.ROOT, "stops ~%02d:00", h.hour);
          break;
        }
    }
    else
    {
      // Same threshold as the weather panel's highlighted hour.
      Messages.Weather.Hour first = null;
      int max = 0;
      for (Messages.Weather.Hour h : w.hours)
      {
        max = Math.max(max, h.pop);
        if (first == null && h.pop >= kRainPop)
          first = h;
      }
      if (first != null)
      {
        head = String.format(Locale.ROOT, "Rain from %02d:00", first.hour);
        tail = first.pop + "%";
      }
      else if (max > 10)
      {
        head = "Low chance of rain";
        tail = max + "%";
      }
      else
        return "Dry next hours";
    }
    if (tail == null)
      return head;
    SpannableStringBuilder s = new SpannableStringBuilder(head);
    int start = s.length();
    s.append(" · ").append(tail);
    s.setSpan(new android.text.style.RelativeSizeSpan(0.85f), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    s.setSpan(new TypefaceSpan("sans-serif"), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return s;
  }

  private static boolean isRain(int code, boolean wetNow)
  {
    String name = Forecast.name(code);
    return wetNow || name.equals("Drizzle") || name.equals("Rain") || name.equals("Thunderstorm");
  }

  /// Day or night × clear, cloudy, rain. Storms use rain, fog and snow use cloudy.
  @DrawableRes
  static int icon(int code, boolean wetNow, boolean day)
  {
    if (isRain(code, wetNow))
      return R.drawable.moto_wx_icon_rain;
    if (code <= 1)
      return day ? R.drawable.moto_wx_icon_sun : R.drawable.moto_wx_icon_moon;
    return day ? R.drawable.moto_wx_icon_cloud_day : R.drawable.moto_wx_icon_cloud_night;
  }

  /// Card gradient, dark enough everywhere for white text.
  @NonNull
  static int[] skyGradient(int code, boolean wetNow, boolean day)
  {
    if (isRain(code, wetNow))
      return day ? new int[] {0xFF56677F, 0xFF323E4E} : new int[] {0xFF2A3343, 0xFF151A24};
    if (code <= 1)
      return day ? new int[] {0xFF3D86D1, 0xFF2462AE} : new int[] {0xFF24345E, 0xFF121A33};
    return day ? new int[] {0xFF6A82A3, 0xFF465B78} : new int[] {0xFF2F3B55, 0xFF171E2E};
  }
}
