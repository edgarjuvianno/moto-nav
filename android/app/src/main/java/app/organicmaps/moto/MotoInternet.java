package app.organicmaps.moto;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import androidx.annotation.NonNull;

/// Colour of the phone signal bars: grey when the head unit has no internet, green when it works, orange when the
/// signal is low (0..1 bar).
final class MotoInternet
{
  private static final int kLowSignalBars = 1;

  private MotoInternet() {}

  static boolean isOnline(@NonNull Context context)
  {
    ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
    Network net = cm.getActiveNetwork();
    NetworkCapabilities caps = net == null ? null : cm.getNetworkCapabilities(net);
    return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
  }

  static int barColor(@NonNull Context context, @NonNull MotoColors colors, int signal)
  {
    if (!isOnline(context))
      return colors.textDim;
    return signal <= kLowSignalBars ? colors.warn : colors.ok;
  }
}
