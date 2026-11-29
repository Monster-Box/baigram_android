package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONObject;
import org.telegram.tgnet.ConnectionsManager;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class ServerConfig {

    public static final int DATACENTER_ID = 2;

    // Default server selected when nothing has been saved yet.
    public static final String DEFAULT_SERVER_ID = "official";

    // Built-in copy of the "baigram" entry from
    // Server_Worker/functions/lib/servers.js. The normal path fetches this over
    // HTTPS, but Android < 7.1 does not trust the worker's Let's Encrypt chain
    // (ISRG Root X1 landed in API 25), so the login screen failed with
    // "certificate not trusted". The fetch still runs first when possible; this
    // is the fallback that keeps old devices working.
    private static final String BUILTIN_PUBKEY = "-----BEGIN RSA PUBLIC KEY-----\n"
            + "MIIBCgKCAQEAyvtCrgb/pUx09Bn4QHy1Fsz3F5EZe24GcjY8KziFzjhTOAkkDHeM\n"
            + "aSBsCfiIChgzU9oJEWP2FPaFa4K2iiRbZNb1SktmA4w4FdNO/uIqo4i1emTrZT6l\n"
            + "pC7sHED+ZKO8Iessoqt3NBE5oApuKbvtRvNRA+xn6EzvdupYzTIrghgaR+CzK1Cs\n"
            + "63TK3uwCG+xWwfdK3U95cAB8U1bFeeE0gWguMT+zcYxFcWQCBxW/BYg2Piuuztie\n"
            + "FJO7wFe6cuX4CaVlTorWet5/JlKzJz3MFGHRQHgRk1bixzFmc4z99UWG6G5Vpxhs\n"
            + "TOlMx6qlFl8TNLPSEaSBPMp5gP1jnAtOtwIDAQAB\n"
            + "-----END RSA PUBLIC KEY-----";

    // Link defaults mirror the worker response for the baigram server.
    public static final String DEFAULT_DEEPLINK = "bai";
    public static final String DEFAULT_DFLINK = "https://mepage.tv11.us/";
    public static final String DEFAULT_WEBSITE = "https://baigram.tv11.us";
    public static final String DEFAULT_CHANGELOG_LINK = "https://baigram.tv11.us/changelog";
    public static final String DEFAULT_ABOUT_TEXT = "Official free messaging app based on [Baigram API](https://baigram.tv11.us/#download) for speed and security.\n\nSource code is available on [GitHub](https://github.com/Monster-Box)";

    /** Built-in config for a known server id, or null. */
    public static ServerConfig builtin(String id) {
        if (id == null) {
            return null;
        }
        if (DEFAULT_SERVER_ID.equalsIgnoreCase(id.trim())) {
            return new ServerConfig(
                    DEFAULT_SERVER_ID, "202.6.204.31", "official", 9442, BUILTIN_PUBKEY,
                    "", 0, DEFAULT_DEEPLINK, DEFAULT_DFLINK, DEFAULT_WEBSITE,
                    DEFAULT_CHANGELOG_LINK, DEFAULT_ABOUT_TEXT);
        }
        return null;
    }

    private static final String REQUEST_URL = "https://server-worker.pages.dev/getserver?id=%s";
    private static final String PREFS_NAME = "serverconf";
    private static final String KEY_ID = "server_id";
    private static final String KEY_IP = "server_ip";
    private static final String KEY_PORT = "server_port";
    private static final String KEY_PUBKEY = "server_pubkey";
    private static final String KEY_NAME = "server_name";
    private static final String KEY_WS_IP = "server_ws_ip";
    private static final String KEY_WS_PORT = "server_ws_port";
    private static final String KEY_DEEPLINK = "server_deeplink";
    private static final String KEY_DFLINK = "server_dflink";
    private static final String KEY_WEBSITE = "server_website";
    private static final String KEY_CHANGELOG = "server_changelog";
    private static final String KEY_ABOUT = "server_about";

    public final String id;
    public final String ip;
    public final String name;
    public final int port;
    public final String pubkey;

    public final String wsIp;
    public final int wsPort;
    public final String deeplink;
    public final String dflink;
    public final String website;
    public final String changelogLink;
    public final String aboutText;

    private ServerConfig(String id, String ip, String name, int port, String pubkey,
                         String wsIp, int wsPort, String deeplink, String dflink,
                         String website, String changelogLink, String aboutText) {
        this.id = id;
        this.ip = ip;
        this.name = name;
        this.port = port;
        this.pubkey = pubkey;
        this.wsIp = wsIp;
        this.wsPort = wsPort;
        this.deeplink = orDefault(deeplink, DEFAULT_DEEPLINK);
        this.dflink = orDefault(dflink, DEFAULT_DFLINK);
        this.website = orDefault(website, DEFAULT_WEBSITE);
        this.changelogLink = orDefault(changelogLink, DEFAULT_CHANGELOG_LINK);
        this.aboutText = orDefault(aboutText, DEFAULT_ABOUT_TEXT);
    }

    public boolean isValid() {
        return !TextUtils.isEmpty(id) && !TextUtils.isEmpty(ip) && port > 0;
    }

    public boolean hasPubKey() {
        return !TextUtils.isEmpty(pubkey) && !"NULL".equals(pubkey);
    }

    /** Host part of the configured display link, e.g. "mepage.tv11.us". */
    public String linkHost() {
        return hostOf(dflink);
    }

    public static String hostOf(String url) {
        if (TextUtils.isEmpty(url)) {
            return "";
        }
        try {
            String host = Uri.parse(url.trim()).getHost();
            if (!TextUtils.isEmpty(host)) {
                return host.toLowerCase();
            }
        } catch (Exception ignore) {
        }
        String value = url.trim();
        int schemeIndex = value.indexOf("://");
        if (schemeIndex >= 0) {
            value = value.substring(schemeIndex + 3);
        }
        int slashIndex = value.indexOf('/');
        if (slashIndex >= 0) {
            value = value.substring(0, slashIndex);
        }
        return value.toLowerCase();
    }

    private static String orDefault(String value, String fallback) {
        return TextUtils.isEmpty(value) || "NULL".equals(value) ? fallback : value;
    }

    public interface Callback {
        void onResult(ServerConfig config);

        void onError(String message);
    }

    public static void fetch(final String id, final Callback callback) {
        Utilities.globalQueue.postRunnable(() -> {
            ServerConfig config = null;
            String error = null;
            try {
                config = request(id);
            } catch (Exception e) {
                error = e.getMessage();
            }
            if (config == null) {
                //fix: known servers must survive an unreachable/ distrusted worker
                config = builtin(id);
            }
            final ServerConfig result = config;
            final String message = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (result != null) {
                    callback.onResult(result);
                } else {
                    callback.onError(message != null ? message : "connection failed");
                }
            });
        });
    }

    private static ServerConfig request(String id) throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(String.format(REQUEST_URL, URLEncoder.encode(id, "UTF-8")));
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            int responseCode = connection.getResponseCode();
            InputStream stream = responseCode >= 200 && responseCode < 300 ? connection.getInputStream() : connection.getErrorStream();
            StringBuilder builder = new StringBuilder();
            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        builder.append(line);
                    }
                }
            }
            JSONObject object = new JSONObject(builder.toString());
            if (object.optInt("code", -1) != 0) {
                throw new Exception(object.optString("msg", "server error"));
            }
            String ip = object.optString("ip");
            int port = object.optInt("port");
            if (TextUtils.isEmpty(ip) || port <= 0) {
                throw new Exception("bad response");
            }
            return new ServerConfig(
                    object.optString("query", id), ip, object.optString("name"), port, object.optString("pubkey"),
                    object.optString("ws_ip"), object.optInt("ws_port"),
                    object.optString("deeplink"), object.optString("dflink"),
                    object.optString("website"), object.optString("changelog_link"),
                    object.optString("about_text"));
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    //fix own prefs file: UserConfig.clearConfig() wipes userconfing at every login
    private static SharedPreferences prefs(int account) {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME + account, Context.MODE_PRIVATE);
    }

    public static void save(int account, ServerConfig config) {
        SharedPreferences.Editor editor = prefs(account).edit();
        if (config == null) {
            editor.remove(KEY_ID).remove(KEY_IP).remove(KEY_PORT).remove(KEY_PUBKEY).remove(KEY_NAME)
                    .remove(KEY_WS_IP).remove(KEY_WS_PORT).remove(KEY_DEEPLINK).remove(KEY_DFLINK)
                    .remove(KEY_WEBSITE).remove(KEY_CHANGELOG).remove(KEY_ABOUT).apply();
            return;
        }
        editor.putString(KEY_ID, config.id)
                .putString(KEY_IP, config.ip)
                .putInt(KEY_PORT, config.port)
                .putString(KEY_PUBKEY, config.pubkey)
                .putString(KEY_NAME, config.name)
                .putString(KEY_WS_IP, config.wsIp)
                .putInt(KEY_WS_PORT, config.wsPort)
                .putString(KEY_DEEPLINK, config.deeplink)
                .putString(KEY_DFLINK, config.dflink)
                .putString(KEY_WEBSITE, config.website)
                .putString(KEY_CHANGELOG, config.changelogLink)
                .putString(KEY_ABOUT, config.aboutText)
                .apply();
    }

    public static ServerConfig read(int account) {
        final ServerConfig saved = readSaved(account);
        //fix: fresh install defaults to the built-in server instead of asking
        return saved != null ? saved : builtin(DEFAULT_SERVER_ID);
    }

    /** Only what the user has actually saved, null on a fresh install. */
    public static ServerConfig readSaved(int account) {
        SharedPreferences preferences = prefs(account);
        String id = preferences.getString(KEY_ID, null);
        String ip = preferences.getString(KEY_IP, null);
        int port = preferences.getInt(KEY_PORT, 0);
        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(ip) || port <= 0) {
            return null;
        }
        return new ServerConfig(id, ip, preferences.getString(KEY_NAME, ""), port, preferences.getString(KEY_PUBKEY, ""),
                preferences.getString(KEY_WS_IP, ""), preferences.getInt(KEY_WS_PORT, 0),
                preferences.getString(KEY_DEEPLINK, DEFAULT_DEEPLINK),
                preferences.getString(KEY_DFLINK, DEFAULT_DFLINK),
                preferences.getString(KEY_WEBSITE, DEFAULT_WEBSITE),
                preferences.getString(KEY_CHANGELOG, DEFAULT_CHANGELOG_LINK),
                preferences.getString(KEY_ABOUT, DEFAULT_ABOUT_TEXT));
    }

    public static void apply(int account, ServerConfig config) {
        if (config == null || !config.isValid()) {
            //fix: keep the address already stored in tgnet, native flag decides if it may connect
            return;
        }
        ConnectionsManager connectionsManager = ConnectionsManager.getInstance(account);
        connectionsManager.setServerPublicKey(config.hasPubKey() ? config.pubkey : "");
        //fix: native keeps only one custom dc, bind whichever dc is current
        final int dcId = connectionsManager.getCurrentDatacenterId() > 0 ? connectionsManager.getCurrentDatacenterId() : DATACENTER_ID;
        connectionsManager.applyDatacenterAddress(dcId, config.ip, config.port);
    }

    public static void applyNewBinding(int account, ServerConfig config) {
        if (config == null || !config.isValid()) {
            return;
        }
        //fix resetKeys would delete the auth key and log the account out on next start
        ConnectionsManager.getInstance(account).cleanup(false);
        apply(account, config);
    }
}
