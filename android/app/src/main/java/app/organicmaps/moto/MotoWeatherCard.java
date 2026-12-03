package app.organicmaps.moto;

import android.content.Context;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.Rect;
import android.graphics.PixelFormat;
import android.graphics.Path;
import android.graphics.Paint;
import android.graphics.ColorFilter;
import android.graphics.Canvas;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ImageSpan;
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

// The phone's forecast as an illustrated card: temperature, city with high and low, one line about rain and the next
// three hours. The sky picture shows day or night by itself, so the card does not follow the light or dark theme.
// The home screen shows one in the top-right card when idle and one in the side pager while navigating.
final class MotoWeatherCard extends FrameLayout
{
  private static final int kStripHours = 3;
  // Rainy hours only get a light blue drop: the strip is extra info and shouldn't outshine the rain line.
  private static final int kWetDrop = 0xFFA8CCFF;
  // The sky behind the chips is shrunk by this much and stretched back with filtering: a cheap blur.
  private static final int kBlurScale = 24;

  private final ImageView mSky;
  private final TextView mTemp;
  private final TextView mCity;
  private final TextView mAge;
  private final TextView mMain;
  private final TextView[] mHours = new TextView[kStripHours];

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
    mCity = text(16, Typeface.NORMAL);
    mCity.setAlpha(0.9f);
    mCity.setPadding(0, dp(3), 0, 0);
    text.addView(mCity);
    mAge = text(14, Typeface.NORMAL);
    mAge.setAlpha(0.9f);
    text.addView(mAge);
    // Pushes the rain line and the hour strip to the bottom, as in the spec.
    text.addView(new View(context), new LinearLayout.LayoutParams(0, 0, 1f));
    mMain = text(21, Typeface.NORMAL);
    mMain.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    mMain.setPadding(0, dp(8), 0, dp(10));
    text.addView(mMain);
    LinearLayout strip = new LinearLayout(context);
    strip.setOrientation(LinearLayout.HORIZONTAL);
    for (int i = 0; i < kStripHours; ++i)
    {
      TextView h = text(15, Typeface.NORMAL);
      h.setGravity(Gravity.CENTER);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
      if (i > 0)
        lp.leftMargin = dp(8);
      strip.addView(h, lp);
      mHours[i] = h;
    }
    text.addView(strip);
    addView(text, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldw, int oldh)
  {
    super.onSizeChanged(w, h, oldw, oldh);
    post(this::frost);
  }

  /// Gives each hour chip a frosted-glass background: the blurred sky right behind it, lightly tinted.
  private void frost()
  {
    int w = mSky.getWidth();
    int h = mSky.getHeight();
    if (w == 0 || h == 0 || mSky.getDrawable() == null)
      return;
    int sw = Math.max(1, w / kBlurScale);
    int sh = Math.max(1, h / kBlurScale);
    Bitmap small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(small);
    c.scale((float) sw / w, (float) sh / h);
    mSky.draw(c);
    for (TextView t : mHours)
    {
      // Summed by hand: offsetDescendantRectToMyCoords also applies the TextView's own scroll.
      int x = 0;
      int y = 0;
      for (View v = t; v != this && v != null; v = (View) v.getParent())
      {
        x += v.getLeft();
        y += v.getTop();
      }
      t.setBackground(new Frost(small, (float) w / sw, (float) h / sh, x, y, dp(10)));
    }
  }

  /// The blurred sky, positioned so the part behind the chip shows, then a light white veil.
  private static final class Frost extends Drawable
  {
    private final Bitmap mSky;
    private final float mScaleX;
    private final float mScaleY;
    private final int mX;
    private final int mY;
    private final float mRadius;
    private final Paint mPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint mVeil = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mClip = new Path();
    private final RectF mBox = new RectF();

    Frost(Bitmap sky, float scaleX, float scaleY, int x, int y, float radius)
    {
      mSky = sky;
      mScaleX = scaleX;
      mScaleY = scaleY;
      mX = x;
      mY = y;
      mRadius = radius;
      mVeil.setColor(0x26FFFFFF);
    }

    @Override
    public void draw(@NonNull Canvas c)
    {
      Rect b = getBounds();
      mBox.set(b);
      mClip.reset();
      mClip.addRoundRect(mBox, mRadius, mRadius, Path.Direction.CW);
      c.save();
      c.clipPath(mClip);
      c.translate(b.left - mX, b.top - mY);
      c.scale(mScaleX, mScaleY);
      c.drawBitmap(mSky, 0, 0, mPaint);
      c.restore();
      c.drawRoundRect(mBox, mRadius, mRadius, mVeil);
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(@Nullable ColorFilter cf) {}

    @Override
    public int getOpacity()
    {
      return PixelFormat.TRANSLUCENT;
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

  /// @param age "updated 2 h ago" when the forecast could not be refreshed, else null.
  void render(@NonNull Messages.Weather w, boolean day, @Nullable String age)
  {
    boolean wetNow = !w.hours.isEmpty() && Forecast.isWet(w.hours.get(0));
    mSky.setImageResource(sky(w.code, wetNow, day));
    mTemp.setText(w.temp + "°");
    String range = w.hi == Integer.MIN_VALUE ? "" : w.hi + "° / " + w.lo + "°";
    mCity.setText(w.city.isEmpty() ? range : range.isEmpty() ? w.city : w.city + " · " + range);
    mAge.setText(age);
    mAge.setVisibility(age == null ? GONE : VISIBLE);
    mMain.setText(rainLine(w, wetNow, day));
    // Raining now: the strip starts with the current hour, so "Now" is there; otherwise the next three hours.
    int first = wetNow ? 0 : 1;
    for (int i = 0; i < kStripHours; ++i)
    {
      TextView t = mHours[i];
      int index = first + i;
      if (index >= w.hours.size())
      {
        t.setVisibility(INVISIBLE);
        continue;
      }
      Messages.Weather.Hour h = w.hours.get(index);
      boolean wet = Forecast.isWet(h);
      String label = index == 0 ? "Now" : String.format(Locale.ROOT, "%02d:00", h.hour);
      // A raindrop before the percentage, so it reads as chance of rain rather than anything else.
      Drawable drop = getContext().getDrawable(R.drawable.moto_wx_drop).mutate();
      drop.setTint(wet ? kWetDrop : 0xB3FFFFFF);
      int size = Math.round(t.getTextSize() * 0.85f);
      drop.setBounds(0, 0, size, size);
      SpannableStringBuilder s = new SpannableStringBuilder(label).append("   ");
      s.setSpan(new ImageSpan(drop, ImageSpan.ALIGN_BASELINE), s.length() - 1, s.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      int pct = s.length();
      s.append(String.valueOf(h.pop)).append('%');
      s.setSpan(new TypefaceSpan("sans-serif-medium"), pct, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
      t.setText(s);
      t.setVisibility(VISIBLE);
      t.setTextColor(0xE6FFFFFF);
    }
    post(this::frost);
  }

  @NonNull
  private CharSequence rainLine(@NonNull Messages.Weather w, boolean wetNow, boolean day)
  {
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
  private static int sky(int code, boolean wetNow, boolean day)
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
