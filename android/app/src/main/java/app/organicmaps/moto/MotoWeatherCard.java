package app.organicmaps.moto;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import id.moto.link.protocol.Forecast;
import id.moto.link.protocol.Messages;

// The phone's forecast as a card: conditions, city with high and low, a 12-hour rain chart, the next rain and a
// GPS line. The home screen shows one in the top-right card when idle and one in the side pager while navigating.
final class MotoWeatherCard extends LinearLayout
{
  private final TextView mIcon;
  private final TextView mTemp;
  private final TextView mUnit;
  private final TextView mDesc;
  private final TextView mRange;
  private final MotoRainChart mChart;
  private final TextView mRain;
  private final TextView mGps;
  private MotoColors mColors;

  MotoWeatherCard(@NonNull Context context)
  {
    super(context);
    setOrientation(VERTICAL);
    Typeface condensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    LinearLayout top = new LinearLayout(context);
    top.setOrientation(HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);
    mIcon = text(30, false);
    top.addView(mIcon);
    mTemp = text(46, true);
    mTemp.setTypeface(condensed);
    mTemp.setIncludeFontPadding(false);
    mTemp.setPadding(dp(8), 0, 0, 0);
    top.addView(mTemp);
    mUnit = text(16, true);
    mUnit.setTypeface(condensed);
    mUnit.setText("°C");
    mUnit.setPadding(dp(1), 0, dp(10), dp(20));
    top.addView(mUnit);
    LinearLayout desc = new LinearLayout(context);
    desc.setOrientation(VERTICAL);
    mDesc = text(15, true);
    mDesc.setSingleLine(true);
    mDesc.setEllipsize(TextUtils.TruncateAt.END);
    desc.addView(mDesc);
    mRange = text(13, false);
    mRange.setSingleLine(true);
    mRange.setEllipsize(TextUtils.TruncateAt.END);
    desc.addView(mRange);
    top.addView(desc, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    addView(top, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    mChart = new MotoRainChart(context);
    LayoutParams chartLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
    chartLp.topMargin = dp(6);
    addView(mChart, chartLp);
    LinearLayout foot = new LinearLayout(context);
    foot.setOrientation(HORIZONTAL);
    foot.setGravity(Gravity.CENTER_VERTICAL);
    mRain = text(13, true);
    mRain.setSingleLine(true);
    mRain.setEllipsize(TextUtils.TruncateAt.END);
    foot.addView(mRain, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    mGps = text(12, true);
    foot.addView(mGps);
    LayoutParams footLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    footLp.topMargin = dp(4);
    addView(foot, footLp);
  }

  private int dp(float v)
  {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
  }

  @NonNull
  private TextView text(int sp, boolean bold)
  {
    TextView t = new TextView(getContext());
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    if (bold)
      t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    return t;
  }

  static int rainColor(@NonNull MotoColors c)
  {
    return Color.luminance(c.card) < 0.5f ? 0xFF5EA2FF : 0xFF1E63C8;
  }

  void setColors(@NonNull MotoColors c)
  {
    mColors = c;
    mTemp.setTextColor(c.text);
    mUnit.setTextColor(c.text);
    mDesc.setTextColor(c.text);
    mRange.setTextColor(c.textDim);
    mChart.setColors(c.surfaceHigh, rainColor(c), c.textDim);
  }

  void render(@NonNull Messages.Weather w)
  {
    mIcon.setText(Forecast.emoji(w.code));
    mTemp.setText(String.valueOf(w.temp));
    // Condition names like "Thunderstorm" fill the line, so the city goes with the high and low.
    mDesc.setText(Forecast.name(w.code));
    String range = w.hi == Integer.MIN_VALUE ? "" : "H " + w.hi + "° · L " + w.lo + "°";
    mRange.setText(w.city.isEmpty() ? range : range.isEmpty() ? w.city : w.city + " · " + range);
    mChart.setHours(w.hours);
    String rain = Forecast.rainHint(w);
    mRain.setText(rain.isEmpty() ? "No rain in the next hours" : rain);
    if (mColors != null)
      mRain.setTextColor(rain.isEmpty() ? mColors.textDim : rainColor(mColors));
  }

  void setGps(@NonNull String text, int color)
  {
    mGps.setText(text);
    mGps.setTextColor(color);
  }
}
