package com.company.fas.mcp.desktop;

import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class UiTextTest {

    @Test
    void ruAndEnBundlesHaveIdenticalKeys() {
        Set<String> ruKeys = keys("ru");
        Set<String> enKeys = keys("en");
        assertEquals(enKeys, ruKeys);
        assertFalse(ruKeys.isEmpty());
    }

    @Test
    void everyValueIsNonBlank() {
        ResourceBundle ru = ResourceBundle.getBundle("i18n.ui", Locale.forLanguageTag("ru"));
        ResourceBundle en = ResourceBundle.getBundle("i18n.ui", Locale.ENGLISH);
        for (String key : keys("ru")) {
            assertFalse(ru.getString(key).isBlank(), "ru:" + key);
            assertFalse(en.getString(key).isBlank(), "en:" + key);
        }
    }

    @Test
    void unsupportedLocaleFallsBackToEnglish() {
        assertEquals("Add", UiText.bundleFor(Locale.GERMAN).getString("ui.add"));
        assertEquals("Добавить", UiText.bundleFor(Locale.forLanguageTag("ru")).getString("ui.add"));
        assertEquals("Add", UiText.bundleFor(Locale.ENGLISH).getString("ui.add"));
    }

    private static Set<String> keys(String language) {
        ResourceBundle bundle = ResourceBundle.getBundle("i18n.ui", Locale.forLanguageTag(language));
        return new TreeSet<>(bundle.keySet());
    }
}
