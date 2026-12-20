package com.company.fas.mcp.confluence;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfluenceStorageConverterTest {

    @Test
    void convertsHeadingsAndParagraphs() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<h1>Заголовок</h1><p>Текст параграфа.</p><h3>Подзаголовок</h3>");

        assertTrue(markdown.contains("# Заголовок"), markdown);
        assertTrue(markdown.contains("Текст параграфа."), markdown);
        assertTrue(markdown.contains("### Подзаголовок"), markdown);
    }

    @Test
    void convertsInlineFormatting() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<p><strong>жирный</strong>, <em>курсив</em>, <code>код</code>, <del>удалено</del></p>");

        assertTrue(markdown.contains("**жирный**"), markdown);
        assertTrue(markdown.contains("*курсив*"), markdown);
        assertTrue(markdown.contains("`код`"), markdown);
        assertTrue(markdown.contains("~~удалено~~"), markdown);
    }

    @Test
    void convertsUnorderedAndOrderedLists() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<ul><li>Первый</li><li>Второй<ul><li>Вложенный</li></ul></li></ul><ol><li>Раз</li><li>Два</li></ol>");

        assertTrue(markdown.contains("- Первый"), markdown);
        assertTrue(markdown.contains("- Второй"), markdown);
        assertTrue(markdown.contains("  - Вложенный"), markdown);
        assertTrue(markdown.contains("1. Раз"), markdown);
        assertTrue(markdown.contains("2. Два"), markdown);
    }

    @Test
    void convertsTables() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<table><tbody><tr><th>Функция</th><th>Приоритет</th></tr>"
                        + "<tr><td>Профиль</td><td>Высокий</td></tr></tbody></table>");

        assertTrue(markdown.contains("| Функция | Приоритет |"), markdown);
        assertTrue(markdown.contains("| --- | --- |"), markdown);
        assertTrue(markdown.contains("| Профиль | Высокий |"), markdown);
    }

    @Test
    void convertsLinksAndImages() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<p><a href=\"https://example.local/spec\">Спецификация</a></p>"
                        + "<p><img src=\"https://example.local/diagram.png\" alt=\"Схема\"/></p>");

        assertTrue(markdown.contains("[Спецификация](https://example.local/spec)"), markdown);
        assertTrue(markdown.contains("![Схема](https://example.local/diagram.png)"), markdown);
    }

    @Test
    void convertsCodeMacro() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<ac:structured-macro ac:name=\"code\"><ac:parameter ac:name=\"language\">json</ac:parameter>"
                        + "<ac:plain-text-body><![CDATA[{\"a\": 1}]]></ac:plain-text-body></ac:structured-macro>");

        assertTrue(markdown.contains("```json"), markdown);
        assertTrue(markdown.contains("{\"a\": 1}"), markdown);
    }

    @Test
    void convertsInfoAndNoteMacros() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<ac:structured-macro ac:name=\"info\"><ac:rich-text-body><p>Важно знать</p></ac:rich-text-body></ac:structured-macro>");

        assertTrue(markdown.contains("INFO"), markdown);
        assertTrue(markdown.contains("Важно знать"), markdown);
    }

    @Test
    void convertsTaskList() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<ac:task-list><ac:task><ac:task-status>complete</ac:task-status>"
                        + "<ac:task-body>Готово</ac:task-body></ac:task>"
                        + "<ac:task><ac:task-status>incomplete</ac:task-status>"
                        + "<ac:task-body>В работе</ac:task-body></ac:task></ac:task-list>");

        assertTrue(markdown.contains("- [x] Готово"), markdown);
        assertTrue(markdown.contains("- [ ] В работе"), markdown);
    }

    @Test
    void convertsConfluenceLinks() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<p><ac:link><ri:page ri:content-title=\"Глоссарий\"/></ac:link></p>");

        assertTrue(markdown.contains("[Глоссарий](Глоссарий)"), markdown);
    }

    @Test
    void convertsBlockquoteAndRule() {
        String markdown = ConfluenceStorageConverter.toMarkdown("<blockquote><p>Цитата</p></blockquote><hr/>");

        assertTrue(markdown.contains("> Цитата"), markdown);
        assertTrue(markdown.contains("---"), markdown);
    }

    @Test
    void handlesUnknownElementsWithoutLosingText() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<div><custom-tag>Важный текст</custom-tag></div>");

        assertTrue(markdown.contains("Важный текст"), markdown);
    }

    @Test
    void handlesEmptyInput() {
        assertEquals("", ConfluenceStorageConverter.toMarkdown(null));
        assertEquals("", ConfluenceStorageConverter.toMarkdown(""));
        assertEquals("", ConfluenceStorageConverter.toMarkdown("   "));
    }

    @Test
    void doesNotLoseMacroName() {
        String markdown = ConfluenceStorageConverter.toMarkdown(
                "<ac:structured-macro ac:name=\"custom-macro\"></ac:structured-macro>");
        assertTrue(markdown.contains("custom-macro"), markdown);
    }

    @Test
    void doesNotDuplicateListContent() {
        String markdown = ConfluenceStorageConverter.toMarkdown("<ul><li>Один</li></ul>");
        assertEquals(1, markdown.split("Один", -1).length - 1, markdown);
        assertFalse(markdown.contains("- - "), markdown);
    }
}
