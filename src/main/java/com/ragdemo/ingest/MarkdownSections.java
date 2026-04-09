package com.ragdemo.ingest;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Markdown ATX 标题（{@code #}…{@code ######}）分段，并计算 {@code heading_path}（{@code >} 连接），供上下文抬头展示。
 */
public final class MarkdownSections {

    private static final Pattern HEADING = Pattern.compile("(?m)^(#{1,6})\\s+(.+?)\\s*$");

    private MarkdownSections() {}

    public record Section(String headingPath, String body) {}

    public static List<Section> split(String markdown) {
        Matcher m = HEADING.matcher(markdown);
        List<Integer> headStarts = new ArrayList<>();
        List<Integer> headEnds = new ArrayList<>();
        List<Integer> levels = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        while (m.find()) {
            headStarts.add(m.start());
            headEnds.add(m.end());
            levels.add(m.group(1).length());
            titles.add(m.group(2).trim());
        }
        if (headStarts.isEmpty()) {
            if (markdown.isBlank()) {
                return List.of();
            }
            return List.of(new Section(null, markdown.trim()));
        }
        List<Section> out = new ArrayList<>();
        if (headStarts.get(0) > 0) {
            String pre = markdown.substring(0, headStarts.get(0)).trim();
            if (!pre.isBlank()) {
                out.add(new Section(null, pre));
            }
        }
        List<String> stack = new ArrayList<>();
        for (int i = 0; i < headStarts.size(); i++) {
            int lvl = levels.get(i);
            while (stack.size() >= lvl) {
                stack.remove(stack.size() - 1);
            }
            stack.add(titles.get(i));
            String path = String.join(" > ", stack);
            int bodyStart = headEnds.get(i);
            int bodyEnd = i + 1 < headStarts.size() ? headStarts.get(i + 1) : markdown.length();
            String body = markdown.substring(bodyStart, bodyEnd).trim();
            if (!body.isBlank()) {
                out.add(new Section(path, body));
            }
        }
        return out;
    }
}
