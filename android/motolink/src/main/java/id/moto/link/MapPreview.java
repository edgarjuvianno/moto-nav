package id.moto.link;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/// A small map around a point with a pin on it, drawn from OpenStreetMap tiles. Shows a plain backdrop until the
/// tiles arrive or when there is no internet.
final class MapPreview extends View
{
  private static final String TAG = "MotoLink";
  private static final int ZOOM = 16;
  private static final int TILE = 256;
  private static final int TIMEOUT_MS = 8_000;

  private final double mLat;
  private final double mLon;
  private final int mBackdrop;
  private final int mPinColor;
  private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final RectF mClip = new RectF();
  private final Path mClipPath = new Path();
  private Bitmap mMap;
  private boolean mLoading;

  MapPreview(Context context, double lat, double lon, int backdrop, int pinColor)
  {
    super(context);
    mLat = lat;
    mLon = lon;
    mBackdrop = backdrop;
    mPinColor = pinColor;
  }

  private float dp(float v)
  {
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldw, int oldh)
  {
    super.onSizeChanged(w, h, oldw, oldh);
    mClip.set(0, 0, w, h);
    mClipPath.reset();
    mClipPath.addRoundRect(mClip, dp(16), dp(16), Path.Direction.CW);
    if (w > 0 && h > 0 && mMap == null && !mLoading)
    {
      mLoading = true;
      new Thread(() -> {
        Bitmap b = render(w, h);
        post(() -> {
          mMap = b;
          invalidate();
        });
      }, "map-preview").start();
    }
  }

  @Override
  protected void onDraw(Canvas canvas)
  {
    canvas.save();
    canvas.clipPath(mClipPath);
    if (mMap != null)
      canvas.drawBitmap(mMap, 0, 0, mPaint);
    else
      canvas.drawColor(mBackdrop);
    canvas.restore();
    drawPin(canvas, getWidth() / 2f, getHeight() / 2f);
    if (mMap != null)
    {
      mPaint.setTextSize(dp(10));
      mPaint.setColor(0x99000000);
      String credit = "© OpenStreetMap";
      float tw = mPaint.measureText(credit);
      float pad = dp(4);
      canvas.drawRect(getWidth() - tw - 2 * pad - dp(6), getHeight() - dp(16) - dp(6), getWidth() - dp(6),
                      getHeight() - dp(6), mPaint);
      mPaint.setColor(Color.WHITE);
      canvas.drawText(credit, getWidth() - tw - pad - dp(6), getHeight() - dp(10), mPaint);
    }
  }

  /// A teardrop pin whose tip sits on the point.
  private void drawPin(Canvas canvas, float x, float y)
  {
    float r = dp(11);
    float cy = y - r * 2.1f;
    Path pin = new Path();
    pin.moveTo(x, y);
    pin.lineTo(x - r * 0.75f, cy + r * 0.6f);
    pin.lineTo(x + r * 0.75f, cy + r * 0.6f);
    pin.close();
    mPaint.setStyle(Paint.Style.FILL);
    mPaint.setColor(mPinColor);
    canvas.drawPath(pin, mPaint);
    canvas.drawCircle(x, cy, r, mPaint);
    mPaint.setColor(Color.WHITE);
    canvas.drawCircle(x, cy, r * 0.42f, mPaint);
  }

  /// Stitches the tiles around the point into a bitmap of the view's size, or null on any failure.
  private Bitmap render(int w, int h)
  {
    double scale = TILE * Math.pow(2, ZOOM);
    double px = (mLon + 180) / 360 * scale;
    double sin = Math.sin(Math.toRadians(mLat));
    double py = (0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI)) * scale;
    // Tiles are 256 px; draw them at the screen density so streets keep a readable size.
    float density = getResources().getDisplayMetrics().density;
    double left = px - w / 2.0 / density;
    double top = py - h / 2.0 / density;
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(out);
    c.drawColor(mBackdrop);
    c.scale(density, density);
    int max = 1 << ZOOM;
    try
    {
      for (int tx = (int) Math.floor(left / TILE); tx * TILE < left + w / density; ++tx)
        for (int ty = (int) Math.floor(top / TILE); ty * TILE < top + h / density; ++ty)
        {
          if (ty < 0 || ty >= max)
            continue;
          Bitmap tile = fetch(((tx % max) + max) % max, ty);
          if (tile == null)
            return null;
          c.drawBitmap(tile, (float) (tx * TILE - left), (float) (ty * TILE - top), null);
          tile.recycle();
        }
    }
    catch (IOException e)
    {
      Log.w(TAG, "Map preview unavailable: " + e.getMessage());
      return null;
    }
    return out;
  }

  private static Bitmap fetch(int x, int y) throws IOException
  {
    URL url = new URL("https://tile.openstreetmap.org/" + ZOOM + "/" + x + "/" + y + ".png");
    HttpURLConnection c = (HttpURLConnection) url.openConnection();
    c.setConnectTimeout(TIMEOUT_MS);
    c.setReadTimeout(TIMEOUT_MS);
    // The OSM tile policy asks for an identifying user agent.
    c.setRequestProperty("User-Agent", "RYDNEX-LINK/" + BuildConfig.VERSION_NAME + " (Android)");
    try (InputStream in = c.getInputStream())
    {
      return BitmapFactory.decodeStream(in);
    }
    finally
    {
      c.disconnect();
    }
  }
}
