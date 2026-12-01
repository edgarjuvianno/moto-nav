package app.organicmaps.moto;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;
import androidx.annotation.NonNull;
import id.moto.link.protocol.Forecast;
import id.moto.link.protocol.Messages;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

// Chance of rain for the coming hours: one bar per hour, wet hours in the rain colour, a dashed line at the
// warning threshold and the hour under every third bar.
@SuppressLint("ViewConstructor")
final class MotoRainChart extends View
{
  private final Paint mBar = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mLabel = new Paint(Paint.ANTI_ALIAS_FLAG);
  private List<Messages.Weather.Hour> mHours = Collections.emptyList();
  private int mDry;
  private int mWet;

  MotoRainChart(@NonNull Context context)
  {
    super(context);
    mLine.setStyle(Paint.Style.STROKE);
    mLine.setStrokeWidth(dp(1));
    mLine.setPathEffect(new DashPathEffect(new float[] {dp(3), dp(3)}, 0));
    mLabel.setTextSize(dp(9));
    mLabel.setTextAlign(Paint.Align.CENTER);
  }

  private float dp(float v)
  {
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
  }

  void setColors(int dry, int wet, int dim)
  {
    mDry = dry;
    mWet = wet;
    mLine.setColor(dim);
    mLabel.setColor(dim);
    invalidate();
  }

  void setHours(@NonNull List<Messages.Weather.Hour> hours)
  {
    mHours = hours;
    invalidate();
  }

  @Override
  protected void onDraw(@NonNull Canvas canvas)
  {
    int n = mHours.size();
    if (n == 0)
      return;
    float labelH = dp(12);
    float chartH = getHeight() - labelH;
    float slot = getWidth() / (float) n;
    float gap = Math.max(dp(1.5f), slot * 0.18f);
    float minBar = dp(2);
    for (int i = 0; i < n; ++i)
    {
      Messages.Weather.Hour h = mHours.get(i);
      float top = chartH - Math.max(minBar, chartH * Math.min(100, h.pop) / 100f);
      mBar.setColor(Forecast.isWet(h) ? mWet : mDry);
      float left = i * slot + gap / 2;
      canvas.drawRoundRect(left, top, left + slot - gap, chartH, dp(1.5f), dp(1.5f), mBar);
      if (i % 3 == 0)
        canvas.drawText(String.format(Locale.ROOT, "%02d", h.hour), left + (slot - gap) / 2, getHeight() - dp(1),
                        mLabel);
    }
    float y = chartH * (1 - Forecast.WET_POP / 100f);
    canvas.drawLine(0, y, getWidth(), y, mLine);
  }
}
