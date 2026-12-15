package stu.edu.vn.improveyoureng.data.remote;

import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

final class DeviceNetwork {
    static boolean isConnected(ConnectivityManager connectivity) {
        var network = connectivity.getActiveNetwork();
        NetworkCapabilities capabilities = network == null ? null : connectivity.getNetworkCapabilities(network);
        return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
