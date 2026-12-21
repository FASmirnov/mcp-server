package com.fas.mcp.desktop;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.prefs.Preferences;

/**
 * UI localization backed by {@code i18n/ui_*.properties} bundles.
 *
 * <p>The effective locale is the user's explicit choice (Russian/English) or the system
 * locale when the choice is {@link Choice#SYSTEM}. Only {@code ru} and {@code en} bundles
 * exist; any other system language falls back to English.
 */
final class UiText {

    private static final String PREF_NODE = "/com/fas/mcp/ui";
    private static final String LEGACY_PREF_NODE = "/com/company/fas/mcp/ui";
    private static final String PREF_LOCALE = "locale";
    private static final ResourceBundle.Control NO_DEFAULT_FALLBACK =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private UiText() {
    }

    enum Choice {
        SYSTEM,
        RU,
        EN;

        static Choice fromTag(String tag) {
            return switch (tag == null ? "" : tag) {
                case "ru" -> RU;
                case "en" -> EN;
                default -> SYSTEM;
            };
        }

        String tag() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    static Choice preference() {
        String tag = Preferences.userRoot().node(PREF_NODE).get(PREF_LOCALE, null);
        if (tag == null) {
            tag = Preferences.userRoot().node(LEGACY_PREF_NODE).get(PREF_LOCALE, "system");
        }
        return Choice.fromTag(tag);
    }

    static void setPreference(Choice choice) {
        Preferences.userRoot().node(PREF_NODE).put(PREF_LOCALE, choice.tag());
    }

    static Locale locale() {
        return switch (preference()) {
            case RU -> Locale.forLanguageTag("ru");
            case EN -> Locale.ENGLISH;
            case SYSTEM -> Locale.getDefault();
        };
    }

    static String t(String key) {
        return bundle().getString(key);
    }

    static String t(String key, Object... args) {
        return MessageFormat.format(t(key), args);
    }

    private static ResourceBundle bundle() {
        return bundleFor(locale());
    }

    static ResourceBundle bundleFor(Locale locale) {
        try {
            return ResourceBundle.getBundle("i18n.ui", locale, UiText.class.getClassLoader(), NO_DEFAULT_FALLBACK);
        } catch (MissingResourceException e) {
            return ResourceBundle.getBundle("i18n.ui", Locale.ENGLISH, UiText.class.getClassLoader(), NO_DEFAULT_FALLBACK);
        }
    }
}
