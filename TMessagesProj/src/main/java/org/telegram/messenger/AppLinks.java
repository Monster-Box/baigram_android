package org.telegram.messenger;

import android.net.Uri;
import android.text.TextUtils;

import java.util.regex.Pattern;

// Central place for every server-configured link value: display link (dflink),
// deep link scheme (deeplink) and the website/ changelog / about text.
// Everything is read per account from ServerConfig, so switching server on one
// account never leaks into another.
public class AppLinks {

    public static final String FALLBACK_HOST = "t.me";
    public static final String FALLBACK_SCHEME = "tg";

    private static ServerConfig config(int account) {
        try {
            return ServerConfig.read(account);
        } catch (Exception e) {
            return null;
        }
    }

    public static String host(int account) {
        final String configured = configuredHost(account);
        return configured != null ? configured : FALLBACK_HOST;
    }

    public static String host() {
        return host(UserConfig.selectedAccount);
    }

    /** null when the account has no server link configured. */
    public static String configuredHost(int account) {
        final ServerConfig serverConfig = config(account);
        if (serverConfig == null) {
            return null;
        }
        final String host = serverConfig.linkHost();
        return TextUtils.isEmpty(host) ? null : host;
    }

    public static String scheme(int account) {
        final ServerConfig serverConfig = config(account);
        String scheme = serverConfig != null ? serverConfig.deeplink : null;
        if (TextUtils.isEmpty(scheme)) {
            return FALLBACK_SCHEME;
        }
        scheme = scheme.trim();
        while (scheme.endsWith("/")) {
            scheme = scheme.substring(0, scheme.length() - 1);
        }
        if (scheme.endsWith(":")) {
            scheme = scheme.substring(0, scheme.length() - 1);
        }
        return TextUtils.isEmpty(scheme) ? FALLBACK_SCHEME : scheme;
    }

    public static String scheme() {
        return scheme(UserConfig.selectedAccount);
    }

    public static String url(int account, String path) {
        final String host = host(account);
        if (TextUtils.isEmpty(path)) {
            return "https://" + host + "/";
        }
        return "https://" + host + "/" + path;
    }

    public static String url(String path) {
        return url(UserConfig.selectedAccount, path);
    }

    public static String website(int account) {
        final ServerConfig serverConfig = config(account);
        return serverConfig != null ? serverConfig.website : ServerConfig.DEFAULT_WEBSITE;
    }

    public static String website() {
        return website(UserConfig.selectedAccount);
    }

    public static String changelog(int account) {
        final ServerConfig serverConfig = config(account);
        return serverConfig != null ? serverConfig.changelogLink : ServerConfig.DEFAULT_CHANGELOG_LINK;
    }

    public static String changelog() {
        return changelog(UserConfig.selectedAccount);
    }

    public static String aboutText(int account) {
        final ServerConfig serverConfig = config(account);
        return serverConfig != null ? serverConfig.aboutText : ServerConfig.DEFAULT_ABOUT_TEXT;
    }

    public static String aboutText() {
        return aboutText(UserConfig.selectedAccount);
    }

    private static final Pattern MARKDOWN_LINK = Pattern.compile("\\[([^\\]]+)\\]\\(([^)]+)\\)");

    /** about_text with [label](url) flattened to "label (url)" for plain dialogs. */
    public static CharSequence aboutTextFormatted(int account) {
        final String text = aboutText(account);
        if (TextUtils.isEmpty(text)) {
            return "";
        }
        return MARKDOWN_LINK.matcher(text).replaceAll("$1 ($2)");
    }

    public static CharSequence aboutTextFormatted() {
        return aboutTextFormatted(UserConfig.selectedAccount);
    }

    public static boolean isDeeplinkScheme(String scheme, int account) {
        return !TextUtils.isEmpty(scheme) && scheme.equalsIgnoreCase(scheme(account));
    }

    public static boolean isDeeplinkScheme(String scheme) {
        return isDeeplinkScheme(scheme, UserConfig.selectedAccount);
    }

    public static boolean isLinkHost(String host, int account) {
        if (TextUtils.isEmpty(host)) {
            return false;
        }
        return host.equalsIgnoreCase(host(account));
    }

    public static boolean isLinkHost(String host) {
        return isLinkHost(host, UserConfig.selectedAccount);
    }

    /** Rewrites the configured scheme to "tg" so the existing handlers keep working. */
    public static Uri normalizeUri(Uri uri, int account) {
        if (uri == null) {
            return null;
        }
        if (!isDeeplinkScheme(uri.getScheme(), account)) {
            return uri;
        }
        try {
            return uri.buildUpon().scheme(FALLBACK_SCHEME).build();
        } catch (Exception ignore) {
            return uri;
        }
    }

    public static Uri normalizeUri(Uri uri) {
        return normalizeUri(uri, UserConfig.selectedAccount);
    }

    public static String normalizeUrl(String url, int account) {
        if (TextUtils.isEmpty(url)) {
            return url;
        }
        final String scheme = scheme(account);
        if (FALLBACK_SCHEME.equalsIgnoreCase(scheme)) {
            return url;
        }
        final String lower = url.toLowerCase();
        final String schemeLower = scheme.toLowerCase();
        if (lower.startsWith(schemeLower + "://")) {
            return FALLBACK_SCHEME + "://" + url.substring(scheme.length() + 3);
        }
        if (lower.startsWith(schemeLower + ":")) {
            return FALLBACK_SCHEME + ":" + url.substring(scheme.length() + 1);
        }
        return url;
    }

    public static String normalizeUrl(String url) {
        return normalizeUrl(url, UserConfig.selectedAccount);
    }
}
