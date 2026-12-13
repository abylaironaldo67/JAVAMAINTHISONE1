import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MarkdownConverter {
    private static final Pattern HEADING = Pattern.compile("^\\s*(#{1,6})\\s+(\\S.*?)\\s*$");
    private static final Pattern HORIZONTAL_RULE = Pattern.compile("^\\s*([-*_])(\\s*\\1){2,}\\s*$");
    private static final Pattern UNORDERED_ITEM = Pattern.compile("^\\s*[-*]\\s+(\\S.*?)\\s*$");
    private static final Pattern ORDERED_ITEM = Pattern.compile("^\\s*\\d+\\.\\s+(\\S.*?)\\s*$");

    public static String convert(String markdown) {
        return buildDocument(convertBody(markdown));
    }

    public static List<String> convertBody(String markdown) {
        List<String> lines = splitLines(markdown);
        List<String> html = new ArrayList<>();
        int i = 0;
        while (i < lines.size()) {
            String line = lines.get(i);
            if (isBlank(line)) {
                i++;
            } else if (isFence(line)) {
                i = parseCodeBlock(lines, i, html);
            } else if (isHeading(line)) {
                html.add(renderHeading(line));
                i++;
            } else if (isHorizontalRule(line)) {
                html.add("<hr>");
                i++;
            } else if (isBlockquote(line)) {
                i = parseBlockquote(lines, i, html);
            } else if (isUnorderedItem(line) || isOrderedItem(line)) {
                i = parseList(lines, i, html);
            } else {
                i = parseParagraph(lines, i, html);
            }
        }
        return html;
    }

    public static String buildDocument(List<String> bodyLines) {
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html>\n");
        sb.append("<html>\n");
        sb.append("<head><meta charset=\"UTF-8\"><title>Converted Document</title></head>\n");
        sb.append("<body>\n");
        for (String line : bodyLines) {
            sb.append(line).append('\n');
        }
        sb.append("</body>\n");
        sb.append("</html>\n");
        return sb.toString();
    }

    static List<String> splitLines(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        List<String> lines = new ArrayList<>();
        for (String line : normalized.split("\n", -1)) {
            lines.add(line);
        }
        return lines;
    }

    static boolean isBlank(String line) {
        return line.trim().isEmpty();
    }

    static boolean isFence(String line) {
        return line.trim().startsWith("```");
    }

    static boolean isHeading(String line) {
        return HEADING.matcher(line).matches();
    }

    static boolean isHorizontalRule(String line) {
        return HORIZONTAL_RULE.matcher(line).matches();
    }

    static boolean isBlockquote(String line) {
        return line.trim().startsWith(">");
    }

    static boolean isUnorderedItem(String line) {
        return !isHorizontalRule(line) && UNORDERED_ITEM.matcher(line).matches();
    }

    static boolean isOrderedItem(String line) {
        return ORDERED_ITEM.matcher(line).matches();
    }

    static boolean isBlockStart(String line) {
        return isFence(line) || isHeading(line) || isHorizontalRule(line)
                || isBlockquote(line) || isUnorderedItem(line) || isOrderedItem(line);
    }

    static String renderHeading(String line) {
        Matcher m = HEADING.matcher(line);
        m.matches();
        int level = m.group(1).length();
        return "<h" + level + ">" + InlineParser.parse(m.group(2)) + "</h" + level + ">";
    }

    static int parseCodeBlock(List<String> lines, int start, List<String> html) {
        List<String> codeLines = new ArrayList<>();
        int i = start + 1;
        while (i < lines.size() && !isFence(lines.get(i))) {
            codeLines.add(InlineParser.escapeHtml(lines.get(i)));
            i++;
        }
        boolean closed = i < lines.size();
        if (!closed) {
            while (!codeLines.isEmpty() && codeLines.get(codeLines.size() - 1).isEmpty()) {
                codeLines.remove(codeLines.size() - 1);
            }
        }
        html.add("<pre><code>" + String.join("\n", codeLines) + "</code></pre>");
        return closed ? i + 1 : i;
    }

    static int parseBlockquote(List<String> lines, int start, List<String> html) {
        List<String> paragraphs = new ArrayList<>();
        List<String> current = new ArrayList<>();
        int i = start;
        while (i < lines.size() && isBlockquote(lines.get(i))) {
            String content = stripQuoteMarker(lines.get(i));
            if (content.isEmpty()) {
                flushParagraph(current, paragraphs);
            } else {
                current.add(content);
            }
            i++;
        }
        flushParagraph(current, paragraphs);

        StringBuilder sb = new StringBuilder("<blockquote>");
        for (String p : paragraphs) {
            sb.append("<p>").append(p).append("</p>");
        }
        sb.append("</blockquote>");
        html.add(sb.toString());
        return i;
    }

    static String stripQuoteMarker(String line) {
        String s = line.trim().substring(1);
        return s.trim();
    }

    private static void flushParagraph(List<String> current, List<String> paragraphs) {
        if (!current.isEmpty()) {
            paragraphs.add(InlineParser.parse(String.join(" ", current)));
            current.clear();
        }
    }

    static int parseList(List<String> lines, int start, List<String> html) {
        boolean ordered = isOrderedItem(lines.get(start));
        char marker = lines.get(start).trim().charAt(0);
        String tag = ordered ? "ol" : "ul";
        html.add("<" + tag + ">");
        int i = start;
        while (true) {
            int next = skipBlankLines(lines, i);
            if (next >= lines.size() || !isSameListKind(lines.get(next), ordered, marker)) {
                break;
            }
            html.add("  <li>" + InlineParser.parse(extractListText(lines.get(next), ordered)) + "</li>");
            i = next + 1;
        }
        html.add("</" + tag + ">");
        return i;
    }

    static int skipBlankLines(List<String> lines, int from) {
        int i = from;
        while (i < lines.size() && isBlank(lines.get(i))) {
            i++;
        }
        return i;
    }

    static boolean isSameListKind(String line, boolean ordered, char marker) {
        if (ordered) {
            return isOrderedItem(line);
        }
        return isUnorderedItem(line) && line.trim().charAt(0) == marker;
    }

    static String extractListText(String line, boolean ordered) {
        Matcher m = (ordered ? ORDERED_ITEM : UNORDERED_ITEM).matcher(line);
        m.matches();
        return m.group(1);
    }

    static int parseParagraph(List<String> lines, int start, List<String> html) {
        List<String> parts = new ArrayList<>();
        int i = start;
        while (i < lines.size() && !isBlank(lines.get(i)) && (i == start || !isBlockStart(lines.get(i)))) {
            parts.add(lines.get(i).trim());
            i++;
        }
        html.add("<p>" + InlineParser.parse(String.join(" ", parts)) + "</p>");
        return i;
    }
}
