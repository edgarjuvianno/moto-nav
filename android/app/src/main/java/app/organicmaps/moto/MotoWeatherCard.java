package app.organicmaps.moto;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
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

// The phone's forecast as an illustrated card, kept to what a rider reads at a glance: temperature, one line about
// rain, high and low. Tapping it opens the hourly forecast panel. The sky picture shows day or night by itself, so the
// card does not follow the light or dark theme.
final class MotoWeatherCard extends FrameLayout
{
  private final ImageView mSky;
  private final TextView mTemp;
  private final TextView mAge;
  private final TextView mMain;
  private final TextView mRange;

  MotoWeatherCard(@NonNull Context context)
  {
    super(context);
    setOutlineProvider(new ViewOutlineProvider() {
      @Override
      public void getOutline(View view, Outline outline)
      {
        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(16));
      }
    });
    setClipToOutline(true);
    mSky = new ImageView(context);
    mSky.setScaleType(ImageView.ScaleType.CENTER_CROP);
    addView(mSky, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    LinearLayout text = new LinearLayout(context);
    text.setOrientation(LinearLayout.VERTICAL);
    text.setPadding(dp(18), dp(14), dp(18), dp(14));
    mTemp = text(56, Typeface.NORMAL);
    mTemp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    mTemp.setIncludeFontPadding(false);
    text.addView(mTemp);
    mAge = text(14, Typeface.NORMAL);
    mAge.setAlpha(0.9f);
    mAge.setPadding(0, dp(3), 0, 0);
    text.addView(mAge);
    text.addView(new View(context), new LinearLayout.LayoutParams(0, 0, 1f));
    mMain = text(19, Typeface.NORMAL);
    mMain.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    text.addView(mMain);
    mRange = text(13, Typeface.NORMAL);
    mRange.setAlpha(0.9f);
    mRange.setPadding(0, dp(4), 0, 0);
    text.addView(mRange);
    addView(text, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
  }

  private int dp(float v)
  {
    return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
  }

  @NonNull
  private TextView text(int sp, int style)
  {
    TextView t = new TextView(getContext());
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTypeface(Typeface.create(Typeface.DEFAULT, style));
    t.setTextColor(Color.WHITE);
    t.setSingleLine(true);
    t.setEllipsize(TextUtils.TruncateAt.END);
    return t;
  }

  static int rainColor(@NonNull MotoColors c)
  {
    return Color.luminance(c.card) < 0.5f ? 0xFF5EA2FF : 0xFF1E63C8;
  }

  /// @param age "updated 2 h ago" when the forecast is over an hour old, else null.
  void render(@NonNull Messages.Weather w, boolean day, @Nullable String age)
  {
    boolean wetNow = wetNow(w);
    mSky.setImageResource(sky(w.code, wetNow, day));
    mTemp.setText(w.temp + "°");
    mAge.setText(age);
    mAge.setVisibility(age == null ? GONE : VISIBLE);
    mMain.setText(rainLine(w, day));
    mRange.setText(range(w));
    mRange.setVisibility(w.hi == Integer.MIN_VALUE ? GONE : VISIBLE);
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
  static CharSequence rainLine(@NonNull Messages.Weather w, boolean day)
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
      Messages.Weather.Hour next = Forecast.nextRain(w);
      if (next == null)
        return day ? "No rain today" : "No rain tonight";
      head = String.format(Locale.ROOT, "Rain at %02d:00", next.hour);
      tail = next.pop + "% chance";
    }
    if (tail == null)
      return head;
    SpannableStringBuilder s = new SpannableStringBuilder(head);
    int start = s.length();
    s.append(" · ").append(tail);
    s.setSpan(new AbsoluteSizeSpan(16, true), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    s.setSpan(new TypefaceSpan("sans-serif"), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return s;
  }

  /// Six pictures: day or night × clear, cloudy, rain. Storms use rain, fog and snow use cloudy.
  @DrawableRes
  static int sky(int code, boolean wetNow, boolean day)
  {
    String name = Forecast.name(code);
    boolean rain = wetNow || name.equals("Drizzle") || name.equals("Rain") || name.equals("Thunderstorm");
    if (rain)
      return day ? R.drawable.moto_wx_rain_day : R.drawable.moto_wx_rain_night;
    if (code <= 1)
      return day ? R.drawable.moto_wx_sunny_day : R.drawable.moto_wx_clear_night;
    return day ? R.drawable.moto_wx_cloudy_day : R.drawable.moto_wx_cloudy_night;
  }
}
