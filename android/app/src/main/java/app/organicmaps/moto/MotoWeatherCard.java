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

// The phone's forecast as an illustrated card, kept to what a rider reads at a glance: temperature, one line about
// rain, high and low. Tapping it opens the hourly forecast panel. The sky picture shows day or night by itself, so the
// card does not follow the light or dark theme.
final class MotoWeatherCard extends FrameLayout
{
  /// From this chance of rain an hour counts as likely rain: "Rain from", the highlighted panel hour.
  static final int kRainPop = 40;

  private final ImageView mSky;
  private final TextView mTemp;
  private final TextView mAge;
  private final TextView mMain;
  private final TextView mRange;
  private final boolean mCompact;

  MotoWeatherCard(@NonNull Context context)
  {
    this(context, false);
  }

  /// @param compact the version inside the music card: the normal card background with the sky as a small rounded
  /// tile on the left, so it doesn't read as a card inside a card. Colours then come from setColors().
  MotoWeatherCard(@NonNull Context context, boolean compact)
  {
    super(context);
    mCompact = compact;
    mSky = new ImageView(context);
    mSky.setScaleType(ImageView.ScaleType.CENTER_CROP);
    mTemp = text(compact ? 40 : 48, Typeface.NORMAL);
    mTemp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    mTemp.setIncludeFontPadding(false);
    mAge = text(compact ? 12 : 14, Typeface.NORMAL);
    mAge.setAlpha(0.9f);
    mAge.setPadding(0, dp(3), 0, 0);
    mMain = text(compact ? 17 : 19, Typeface.NORMAL);
    mMain.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    // One line that shrinks rather than running under the rain picture on the right. Not setSingleLine: its
    // horizontal scrolling gives auto-size unlimited width, so it would never shrink.
    mMain.setMaxLines(1);
    if (!compact)
    {
      mMain.setPadding(0, 0, dp(72), 0);
      mMain.setEllipsize(null);
      mMain.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> fitMain());
    }
    mRange = text(compact ? 15 : 13, Typeface.NORMAL);
    mRange.setAlpha(0.9f);

    if (compact)
    {
      // Two aligned rows: sky tile, temperature and high/low stacked on the right; then the rain line full width.
      LinearLayout col = new LinearLayout(context);
      col.setOrientation(LinearLayout.VERTICAL);
      LinearLayout top = new LinearLayout(context);
      top.setOrientation(LinearLayout.HORIZONTAL);
      top.setGravity(Gravity.CENTER_VERTICAL);
      mSky.setOutlineProvider(rounded(12));
      mSky.setClipToOutline(true);
      // The pictures put the sun, cloud or moon on the right: crop to that side rather than the middle.
      mSky.setScaleType(ImageView.ScaleType.MATRIX);
      mSky.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> cropRight());
      top.addView(mSky, new LinearLayout.LayoutParams(dp(56), dp(56)));
      LinearLayout.LayoutParams tempLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
      tempLp.leftMargin = dp(14);
      top.addView(mTemp, tempLp);
      mRange.setSingleLine(false);
      mRange.setMaxLines(2);
      mRange.setGravity(Gravity.END);
      mRange.setLineSpacing(dp(2), 1f);
      top.addView(mRange);
      col.addView(top);
      LinearLayout.LayoutParams mainLp =
          new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      mainLp.topMargin = dp(12);
      col.addView(mMain, mainLp);
      col.addView(mAge);
      addView(col, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                                    Gravity.CENTER_VERTICAL));
      return;
    }
    LinearLayout text = new LinearLayout(context);
    text.setOrientation(LinearLayout.VERTICAL);
    text.addView(mTemp);
    text.addView(mAge);
    text.addView(new View(context), new LinearLayout.LayoutParams(0, 0, 1f));
    // Auto-size needs a fixed height.
    text.addView(mMain, compact ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                ViewGroup.LayoutParams.WRAP_CONTENT)
                                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)));
    mRange.setPadding(0, dp(4), 0, 0);
    text.addView(mRange);
    setOutlineProvider(rounded(16));
    setClipToOutline(true);
    addView(mSky, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    text.setPadding(dp(20), dp(16), dp(20), dp(14));
    addView(text, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
  }


  private void cropRight()
  {
    android.graphics.drawable.Drawable d = mSky.getDrawable();
    int w = mSky.getWidth();
    int h = mSky.getHeight();
    if (d == null || w == 0 || h == 0 || d.getIntrinsicHeight() <= 0)
      return;
    float scale = Math.max((float) h / d.getIntrinsicHeight(), (float) w / d.getIntrinsicWidth());
    android.graphics.Matrix m = new android.graphics.Matrix();
    m.setScale(scale, scale);
    m.postTranslate(w - d.getIntrinsicWidth() * scale, 0);
    mSky.setImageMatrix(m);
  }

  /// Theme colours for the compact version; the full card stays white on its sky picture.
  void setColors(@NonNull MotoColors c)
  {
    mTemp.setTextColor(c.text);
    mMain.setTextColor(c.text);
    mAge.setTextColor(c.textDim);
    mRange.setTextColor(c.textDim);
  }

  @NonNull
  private ViewOutlineProvider rounded(int radiusDp)
  {
    return new ViewOutlineProvider() {
      @Override
      public void getOutline(View view, Outline outline)
      {
        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(radiusDp));
      }
    };
  }

  // Shrinks the summary from 19 sp down to 13 sp until it fits beside the rain picture.
  private void fitMain()
  {
    int room = mMain.getWidth() - mMain.getPaddingLeft() - mMain.getPaddingRight();
    if (room <= 0)
      return;
    CharSequence text = mMain.getText();
    for (int sp = 19; sp >= 13; sp--)
    {
      mMain.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp);
      if (android.text.Layout.getDesiredWidth(text, mMain.getPaint()) <= room)
        return;
    }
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
    if (mSky.getScaleType() == ImageView.ScaleType.MATRIX)
      cropRight();
    mTemp.setText(w.temp + "°");
    mAge.setText(age);
    mAge.setVisibility(age == null ? GONE : VISIBLE);
    mMain.setText(rainLine(w));
    if (!mCompact)
      mMain.post(this::fitMain);
    mRange.setText(!mCompact || w.hi == Integer.MIN_VALUE ? range(w) : "H " + w.hi + "°\nL " + w.lo + "°");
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
    // Relative, so it shrinks with the auto-sized line.
    s.setSpan(new android.text.style.RelativeSizeSpan(0.85f), start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
