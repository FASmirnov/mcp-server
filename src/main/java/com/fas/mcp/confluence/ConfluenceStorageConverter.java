package com.company.fas.mcp.confluence;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Converts Confluence Storage Format (XHTML with {@code ac:}/{@code ri:} macros) to Markdown.
 *
 * <p>Supported: headings, paragraphs, ordered/unordered lists, tables, links, emphasis,
 * inline code, code blocks, blockquotes, horizontal rules, images, task lists,
 * Confluence links and structured macros (rendered in a readable form).
 * Unknown elements are rendered through their children so no content is lost.
 */
public final class ConfluenceStorageConverter {

    private static final int MAX_LIST_DEPTH = 8;
    private static final Pattern CDATA_SECTION = Pattern.compile("<!" + "\\[CDATA\\[(.*?)" + "]]>", Pattern.DOTALL);

    private ConfluenceStorageConverter() {
    }

    /**
     * Converts an XHTML Storage Format fragment into Markdown.
     * Returns an empty string for blank input.
     */
    public static String toMarkdown(String xhtml) {
        if (xhtml == null || xhtml.isBlank()) {
            return "";
        }
        // The HTML parser used by jsoup drops CDATA sections, so they are escaped into plain text first.
        String prepared = CDATA_SECTION.matcher(xhtml).replaceAll(
                matcher -> escapeHtml(matcher.group(1)));
        Document document = Jsoup.parseBodyFragment(prepared, "");
        document.outputSettings().prettyPrint(false);
        StringBuilder out = new StringBuilder();
        renderChildren(document.body(), out, 0);
        return normalize(out.toString());
    }

    private static void renderChildren(Element parent, StringBuilder out, int listDepth) {
        for (Node node : parent.childNodes()) {
            renderNode(node, out, listDepth);
        }
    }

    private static void renderNode(Node node, StringBuilder out, int listDepth) {
        if (node instanceof TextNode textNode) {
            String text = textNode.text();
            if (!text.isBlank()) {
                out.append(escapeInline(text));
            } else if (!text.isEmpty() && out.length() > 0) {
                out.append(' ');
            }
            return;
        }
        if (!(node instanceof Element element)) {
            return;
        }

        String tag = element.tagName().toLowerCase();
        switch (tag) {
            case "h1", "h2", "h3", "h4", "h5", "h6" -> {
                int level = Integer.parseInt(tag.substring(1));
                out.append("\n\n").append("#".repeat(level)).append(' ');
                renderChildren(element, out, listDepth);
                out.append("\n\n");
            }
            case "p" -> {
                out.append("\n\n");
                renderChildren(element, out, listDepth);
                out.append("\n\n");
            }
            case "br" -> out.append("  \n");
            case "hr" -> out.append("\n\n---\n\n");
            case "strong", "b" -> {
                out.append("**");
                renderChildren(element, out, listDepth);
                out.append("**");
            }
            case "em", "i" -> {
                out.append("*");
                renderChildren(element, out, listDepth);
                out.append("*");
            }
            case "del", "s", "strike" -> {
                out.append("~~");
                renderChildren(element, out, listDepth);
                out.append("~~");
            }
            case "code" -> {
                if (!"pre".equalsIgnoreCase(element.parent() == null ? "" : element.parent().tagName())) {
                    out.append('`');
                    renderChildren(element, out, listDepth);
                    out.append('`');
                } else {
                    renderChildren(element, out, listDepth);
                }
            }
            case "pre" -> {
                out.append("\n\n```\n");
                String text = element.wholeText();
                out.append(text.replace("```", "'''").stripTrailing());
                out.append("\n```\n\n");
            }
            case "blockquote" -> {
                out.append("\n\n");
                StringBuilder inner = new StringBuilder();
                renderChildren(element, inner, listDepth);
                for (String line : normalize(inner.toString()).split("\n")) {
                    out.append("> ").append(line).append('\n');
                }
                out.append('\n');
            }
            case "ul", "ol" -> {
                if (listDepth >= MAX_LIST_DEPTH) {
                    renderChildren(element, out, listDepth);
                    return;
                }
                out.append('\n');
                renderList(element, out, listDepth + 1, "ol".equals(tag));
                out.append('\n');
            }
            case "li" -> {
                out.append('\n');
                renderChildren(element, out, listDepth);
            }
            case "a" -> renderLink(element, out, listDepth);
            case "img" -> {
                String src = element.attr("src");
                String alt = element.attr("alt");
                if (!src.isBlank()) {
                    out.append("![").append(alt).append("](").append(src).append(')');
                } else if (!alt.isBlank()) {
                    out.append(alt);
                }
            }
            case "table" -> renderTable(element, out, listDepth);
            case "tr", "td", "th", "thead", "tbody", "tfoot" -> renderChildren(element, out, listDepth);
            case "ac:structured-macro" -> renderMacro(element, out, listDepth);
            case "ac:link" -> renderConfluenceLink(element, out, listDepth);
            case "ac:image" -> renderImage(element, out);
            case "ac:task-list" -> renderTaskList(element, out);
            case "ac:task" -> renderChildren(element, out, listDepth);
            case "ac:task-body" -> {
                out.append(' ');
                renderChildren(element, out, listDepth);
            }
            case "ac:plain-text-body", "ac:rich-text-body", "ac:parameter" -> renderChildren(element, out, listDepth);
            case "ac:placeholder" -> out.append("[placeholder]");
            case "ri:page" -> out.append(element.attr("ri:content-title"));
            case "ri:user" -> out.append('@').append(element.attr("ri:username"));
            case "ri:attachment" -> out.append(element.attr("ri:filename"));
            case "script", "style" -> {
                // Storage format may contain these; they are not page content for an AI agent.
            }
            default -> renderChildren(element, out, listDepth);
        }
    }

    private static void renderList(Element list, StringBuilder out, int depth, boolean ordered) {
        int index = 1;
        for (Element item : list.children()) {
            if (!"li".equalsIgnoreCase(item.tagName())) {
                continue;
            }
            out.append("  ".repeat(depth - 1));
            out.append(ordered ? (index++) + ". " : "- ");
            StringBuilder itemContent = new StringBuilder();
            for (Node child : item.childNodes()) {
                if (child instanceof Element childElement
                        && ("ul".equalsIgnoreCase(childElement.tagName()) || "ol".equalsIgnoreCase(childElement.tagName()))) {
                    renderList(childElement, itemContent, depth + 1, "ol".equalsIgnoreCase(childElement.tagName()));
                } else {
                    renderNode(child, itemContent, depth);
                }
            }
            out.append(normalize(itemContent.toString()).replace("\n", "\n" + "  ".repeat(depth)));
            out.append('\n');
        }
    }

    private static void renderLink(Element link, StringBuilder out, int listDepth) {
        String href = link.attr("href");
        StringBuilder text = new StringBuilder();
        renderChildren(link, text, listDepth);
        String label = normalize(text.toString()).strip();
        if (href.isBlank()) {
            out.append(label);
            return;
        }
        if (label.isBlank()) {
            label = href;
        }
        out.append('[').append(label).append("](").append(href).append(')');
    }

    private static void renderConfluenceLink(Element link, StringBuilder out, int listDepth) {
        Element page = link.selectFirst("ri\\:page");
        Element user = link.selectFirst("ri\\:user");
        Element attachment = link.selectFirst("ri\\:attachment");
        StringBuilder text = new StringBuilder();
        renderChildren(link.selectFirst("ac\\:link-body") != null ? link.selectFirst("ac\\:link-body") : link, text, listDepth);
        String label = normalize(text.toString()).strip();
        String target = null;
        if (page != null) {
            target = page.attr("ri:content-title");
            if (label.isBlank()) {
                label = target;
            }
        } else if (user != null) {
            target = "@" + user.attr("ri:username");
            if (label.isBlank()) {
                label = target;
            }
        } else if (attachment != null) {
            target = attachment.attr("ri:filename");
            if (label.isBlank()) {
                label = target;
            }
        }
        if (target == null) {
            out.append(label);
            return;
        }
        out.append('[').append(label).append("](").append(target).append(')');
    }

    private static void renderImage(Element image, StringBuilder out) {
        Element attachment = image.selectFirst("ri\\:attachment");
        Element url = image.selectFirst("ri\\:url");
        String alt = image.attr("ac:alt");
        String source = null;
        if (attachment != null) {
            source = attachment.attr("ri:filename");
        } else if (url != null) {
            source = url.attr("ri:value");
        }
        if (source == null || source.isBlank()) {
            return;
        }
        if (alt.isBlank()) {
            alt = source;
        }
        out.append("![").append(alt).append("](").append(source).append(')');
    }

    private static void renderTaskList(Element taskList, StringBuilder out) {
        out.append('\n');
        for (Element task : taskList.select("ac\\:task")) {
            Element status = task.selectFirst("ac\\:task-status");
            Element body = task.selectFirst("ac\\:task-body");
            boolean complete = status != null && "complete".equalsIgnoreCase(status.text().trim());
            out.append("- [").append(complete ? 'x' : ' ').append("] ");
            if (body != null) {
                out.append(normalize(body.text()).strip());
            }
            out.append('\n');
        }
        out.append('\n');
    }

    private static void renderMacro(Element macro, StringBuilder out, int listDepth) {
        String name = macro.attr("ac:name");
        Element richBody = macro.selectFirst("ac\\:rich-text-body");
        Element plainBody = macro.selectFirst("ac\\:plain-text-body");

        switch (name == null ? "" : name.toLowerCase()) {
            case "code" -> {
                if (plainBody != null) {
                    String language = parameterValue(macro, "language");
                    out.append("\n\n```").append(language).append('\n');
                    out.append(plainBody.wholeText().replace("```", "'''").stripTrailing());
                    out.append("\n```\n\n");
                }
            }
            case "noformat" -> {
                if (plainBody != null) {
                    out.append("\n\n```\n").append(plainBody.wholeText().stripTrailing()).append("\n```\n\n");
                }
            }
            case "info", "note", "warning", "tip", "panel" -> {
                out.append("\n\n> **").append(name.toUpperCase()).append(":** ");
                StringBuilder inner = new StringBuilder();
                if (richBody != null) {
                    renderChildren(richBody, inner, listDepth);
                }
                String text = normalize(inner.toString()).strip();
                out.append(text.replace("\n", "\n> ")).append("\n\n");
            }
            case "toc" -> out.append("\n\n_Table of contents_\n\n");
            case "expand" -> {
                String title = parameterValue(macro, "title");
                out.append("\n\n**").append(title.isBlank() ? "Details" : title).append("**\n\n");
                if (richBody != null) {
                    renderChildren(richBody, out, listDepth);
                }
            }
            case "jira" -> {
                String key = parameterValue(macro, "key");
                String jql = parameterValue(macro, "jqlQuery");
                out.append("\n\n[Jira] ");
                if (!key.isBlank()) {
                    out.append(key);
                } else if (!jql.isBlank()) {
                    out.append("JQL: ").append(jql);
                }
                out.append("\n\n");
            }
            default -> {
                if (richBody != null) {
                    out.append("\n\n");
                    renderChildren(richBody, out, listDepth);
                    out.append("\n\n");
                } else if (plainBody != null) {
                    out.append("\n\n").append(plainBody.wholeText()).append("\n\n");
                } else if (name != null && !name.isBlank()) {
                    out.append("\n\n[").append(name).append("]\n\n");
                }
            }
        }
    }

    private static String parameterValue(Element macro, String parameterName) {
        for (Element parameter : macro.select("ac\\:parameter")) {
            if (parameterName.equalsIgnoreCase(parameter.attr("ac:name"))) {
                return normalize(parameter.text()).strip();
            }
        }
        return "";
    }

    private static void renderTable(Element table, StringBuilder out, int listDepth) {
        List<List<String>> rows = new ArrayList<>();
        for (Element row : table.select("tr")) {
            List<String> cells = new ArrayList<>();
            for (Element cell : row.children()) {
                if (!"td".equalsIgnoreCase(cell.tagName()) && !"th".equalsIgnoreCase(cell.tagName())) {
                    continue;
                }
                StringBuilder cellText = new StringBuilder();
                renderChildren(cell, cellText, listDepth);
                cells.add(normalize(cellText.toString()).replace("\n", " ").replace("|", "\\|").strip());
            }
            if (!cells.isEmpty()) {
                rows.add(cells);
            }
        }
        if (rows.isEmpty()) {
            return;
        }
        int columns = rows.stream().mapToInt(List::size).max().orElse(0);
        out.append("\n\n");
        appendTableRow(out, rows.get(0), columns);
        List<String> separator = new ArrayList<>();
        for (int i = 0; i < columns; i++) {
            separator.add("---");
        }
        appendTableRow(out, separator, columns);
        for (int i = 1; i < rows.size(); i++) {
            appendTableRow(out, rows.get(i), columns);
        }
        out.append('\n');
    }

    private static void appendTableRow(StringBuilder out, List<String> cells, int columns) {
        out.append('|');
        for (int i = 0; i < columns; i++) {
            out.append(' ').append(i < cells.size() ? cells.get(i) : "").append(" |");
        }
        out.append('\n');
    }

    private static String escapeInline(String text) {
        return text;
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String normalize(String markdown) {
        String result = markdown.replace("\r\n", "\n").replace('\r', '\n');
        result = result.replaceAll("[ \\t]+\n", "\n");
        result = result.replaceAll("\n{3,}", "\n\n");
        return result.strip();
    }
}
