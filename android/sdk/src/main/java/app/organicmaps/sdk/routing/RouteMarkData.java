package app.organicmaps.sdk.routing;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Represents RouteMarkData from core.
 */
// Called from JNI.
@Keep
@SuppressWarnings("unused")
public final class RouteMarkData
{
  @Nullable
  public final String mTitle;
  @Nullable
  public final String mSubtitle;
  public RouteMarkType mPointType;
  public int mIntermediateIndex;
  public final boolean mIsVisible;
  public final boolean mIsMyPosition;
  public final boolean mIsPassed;
  public final double mLat;
  public final double mLon;
  // Icon drawn instead of an intermediate point's number; empty for the number.
  @NonNull
  public final String mSymbol;

  private RouteMarkData(@Nullable String title, @Nullable String subtitle, int pointType, int intermediateIndex,
                        boolean isVisible, boolean isMyPosition, boolean isPassed, double lat, double lon,
                        @NonNull String symbol)
  {
    this(title, subtitle, RouteMarkType.values()[pointType], intermediateIndex, isVisible, isMyPosition, isPassed, lat,
         lon, symbol);
  }

  public RouteMarkData(@Nullable String title, @Nullable String subtitle, RouteMarkType pointType,
                       int intermediateIndex, boolean isVisible, boolean isMyPosition, boolean isPassed, double lat,
                       double lon)
  {
    this(title, subtitle, pointType, intermediateIndex, isVisible, isMyPosition, isPassed, lat, lon, "");
  }

  public RouteMarkData(@Nullable String title, @Nullable String subtitle, RouteMarkType pointType,
                       int intermediateIndex, boolean isVisible, boolean isMyPosition, boolean isPassed, double lat,
                       double lon, @NonNull String symbol)
  {
    mTitle = title;
    mSubtitle = subtitle;
    mPointType = pointType;
    mIntermediateIndex = intermediateIndex;
    mIsVisible = isVisible;
    mIsMyPosition = isMyPosition;
    mIsPassed = isPassed;
    mLat = lat;
    mLon = lon;
    mSymbol = symbol;
  }

  public boolean equals(RouteMarkData other)
  {
    return mTitle != null && other.mTitle != null && mTitle.compareTo(other.mTitle) == 0 && mSubtitle != null
 && other.mSubtitle != null && mSubtitle.compareTo(other.mSubtitle) == 0;
  }
}
