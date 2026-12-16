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
import android.util.LruCache;
import android.util.TypedValue;
import android.view.View;
import id.moto.link.protocol.Gpx;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/// A small map from MapTiler Streets tiles (OpenStreetMap data): around a point with a pin on it, or fitted
/// to a trip with its line and stops. Shows a plain backdrop under the pin or line until the tiles arrive or
/// when there is no internet. Rendered bitmaps are cached across instances: screens rebuild this view often
/// (language change, tab switch, state updates) and must not refetch tiles or flash the backdrop each time.
final class MapPreview extends View
{
  private static final String TAG = "MotoLink";
  private static final int MAX_ZOOM = 16;
  private static final int MIN_ZOOM = 3;
  private static final int TILE = 256;
  private static final int TIMEOUT_MS = 8_000;
  private static final int VIA = 0xFF2F6BEB;
  private static final int CACHE_KB = 24 * 1024;
  // Keyed by zoom/centre/size/density in onSizeChanged; the bitmap is tiles only (pin/line are drawn live),
  // so identical keys always stitch identical tiles.
  private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(CACHE_KB)
  {
    @Override
    protected int sizeOf(String key, Bitmap value)
    {
      return Math.max(1, value.getByteCount() / 1024);
    }
  };

  private final double mLat;
  private final double mLon;
  private final int mBackdrop;
  private final int mPinColor;
  private final Gpx.Trip mTrip;
  private final int mStartColor;
  // Map centre in world pixels at mZoom.
  private int mZoom = MAX_ZOOM;
  private double mCx;
  private double mCy;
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
    mTrip = null;
    mStartColor = pinColor;
  }

  MapPreview(Context context, Gpx.Trip trip, int backdrop, int stopColor, int startColor)
  {
    super(context);
    mLat = 0;
    mLon = 0;
    mBackdrop = backdrop;
    mPinColor = stopColor;
    mTrip = trip;
    mStartColor = startColor;
  }

  private static double worldX(double lon, int zoom)
  {
    return (lon + 180) / 360 * TILE * Math.pow(2, zoom);
  }

  private static double worldY(double lat, int zoom)
  {
    double sin = Math.sin(Math.toRadians(lat));
    return (0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI)) * TILE * Math.pow(2, zoom);
  }

  private float screenX(double lon)
  {
    return (float) ((worldX(lon, mZoom) - mCx) * density() + getWidth() / 2.0);
  }

  private float screenY(double lat)
  {
    return (float) ((worldY(lat, mZoom) - mCy) * density() + getHeight() / 2.0);
  }

  /// Screen pixels per tile pixel: less than the density, so tiles one zoom deeper stay sharp; labels are a bit
  /// smaller than at full density but still readable.
  private float density()
  {
    return Math.max(1f, getResources().getDisplayMetrics().density / 1.5f);
  }

  /// The closest zoom that fits the whole trip line with a margin, centred on it.
  private void fit(int w, int h)
  {
    if (mTrip == null)
    {
      mZoom = MAX_ZOOM;
      mCx = worldX(mLon, mZoom);
      mCy = worldY(mLat, mZoom);
      return;
    }
    double[] line = mTrip.line;
    double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;
    for (int i = 0; i + 1 < line.length; i += 2)
    {
      minLat = Math.min(minLat, line[i]);
      maxLat = Math.max(maxLat, line[i]);
      minLon = Math.min(minLon, line[i + 1]);
      maxLon = Math.max(maxLon, line[i + 1]);
    }
    double fw = (w - 2 * dp(24)) / density();
    double fh = (h - 2 * dp(24)) / density();
    mZoom = MAX_ZOOM;
    while (mZoom > MIN_ZOOM
           && (worldX(maxLon, mZoom) - worldX(minLon, mZoom) > fw || worldY(minLat, mZoom) - worldY(maxLat, mZoom) > fh))
      mZoom--;
    mCx = (worldX(minLon, mZoom) + worldX(maxLon, mZoom)) / 2;
    mCy = (worldY(minLat, mZoom) + worldY(maxLat, mZoom)) / 2;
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
    fit(w, h);
    if (w > 0 && h > 0 && mMap == null && !mLoading)
    {
      String key = mZoom + ":" + Math.round(mCx) + ":" + Math.round(mCy) + ":" + w + "x" + h + ":"
          + Math.round(density() * 100);
      Bitmap cached = CACHE.get(key);
      if (cached != null)
      {
        mMap = cached;
        return;
      }
      mLoading = true;
      new Thread(() -> {
        Bitmap b = render(w, h);
        post(() -> {
          if (b != null)
            CACHE.put(key, b);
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
    if (mTrip == null)
      drawPin(canvas, getWidth() / 2f, getHeight() / 2f);
    else
      drawTrip(canvas);
    if (mMap != null)
    {
      mPaint.setTextSize(dp(10));
      mPaint.setColor(0x99000000);
      String credit = "© MapTiler © OpenStreetMap";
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

  /// The line with a white casing, then start, stops and small via dots.
  private void drawTrip(Canvas canvas)
  {
    double[] line = mTrip.line;
    Path path = new Path();
    for (int i = 0; i + 1 < line.length; i += 2)
    {
      float x = screenX(line[i + 1]);
      float y = screenY(line[i]);
      if (i == 0)
        path.moveTo(x, y);
      else
        path.lineTo(x, y);
    }
    mPaint.setStyle(Paint.Style.STROKE);
    mPaint.setStrokeCap(Paint.Cap.ROUND);
    mPaint.setStrokeJoin(Paint.Join.ROUND);
    mPaint.setStrokeWidth(dp(7));
    mPaint.setColor(Color.WHITE);
    canvas.drawPath(path, mPaint);
    mPaint.setStrokeWidth(dp(4));
    mPaint.setColor(VIA);
    canvas.drawPath(path, mPaint);
    mPaint.setStyle(Paint.Style.FILL);
    java.util.List<Gpx.Point> pts = mTrip.points;
    for (int i = 0; i < pts.size(); i++)
    {
      Gpx.Point p = pts.get(i);
      boolean end = i == 0 || i == pts.size() - 1;
      float r = dp(end ? 7 : p.via ? 3 : 5.5f);
      float x = screenX(p.lon);
      float y = screenY(p.lat);
      mPaint.setColor(Color.WHITE);
      canvas.drawCircle(x, y, r + dp(2), mPaint);
      mPaint.setColor(i == 0 ? mStartColor : p.via ? VIA : mPinColor);
      canvas.drawCircle(x, y, r, mPaint);
    }
  }

  /// Stitches the tiles around the point into a bitmap of the view's size, or null on any failure.
  private Bitmap render(int w, int h)
  {
    float density = density();
    int zoom = mZoom;
    double left = mCx - w / 2.0 / density;
    double top = mCy - h / 2.0 / density;
    Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(out);
    c.drawColor(mBackdrop);
    c.scale(density, density);
    int max = 1 << zoom;
    try
    {
      for (int tx = (int) Math.floor(left / TILE); tx * TILE < left + w / density; ++tx)
        for (int ty = (int) Math.floor(top / TILE); ty * TILE < top + h / density; ++ty)
        {
          if (ty < 0 || ty >= max)
            continue;
          Bitmap tile = fetch(zoom, ((tx % max) + max) % max, ty);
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

  private static Bitmap fetch(int zoom, int x, int y) throws IOException
  {
    URL url = new URL("https://api.maptiler.com/maps/streets-v2/" + zoom + "/" + x + "/" + y
        + ".png?key=" + BuildConfig.MAPTILER_API_KEY);
    HttpURLConnection c = (HttpURLConnection) url.openConnection();
    c.setConnectTimeout(TIMEOUT_MS);
    c.setReadTimeout(TIMEOUT_MS);
    // MapTiler asks apps to identify themselves.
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
