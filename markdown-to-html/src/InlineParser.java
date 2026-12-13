import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class InlineParser {
    private static final char TOKEN_START = '\u0001';
    private static final char TOKEN_END = '\u0002';

    private static final Pattern CODE_SPAN = Pattern.compile("`([^`\\n]+)`");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]\\n]+)\\]\\(([^)\\s]+)\\)");
    private static final Pattern BOLD_ITALIC = Pattern.compile("\\*\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*\\*");
    private static final Pattern BOLD = Pattern.compile("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*");
    private static final Pattern ITALIC = Pattern.compile("(?<!\\*)\\*(?![\\s*])(.+?)(?<![\\s*])\\*(?!\\*)");
    private static final Pattern TOKEN = Pattern.compile(TOKEN_START + "(\\d+)" + TOKEN_END);

    public static String escapeHtml(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '&') {
                sb.append("&amp;");
            } else if (c == '<') {
                sb.append("&lt;");
            } else if (c == '>') {
                sb.append("&gt;");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String parse(String text) {
        List<String> store = new ArrayList<>();
        String result = text.replace(String.valueOf(TOKEN_START), "")
                            .replace(String.valueOf(TOKEN_END), "");
        result = protectCodeSpans(result, store);
        result = escapeHtml(result);
        result = convertLinks(result, store);
        result = convertEmphasis(result);
        return restoreTokens(result, store);
    }

    static String protectCodeSpans(String text, List<String> store) {
        Matcher m = CODE_SPAN.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String html = "<code>" + escapeHtml(m.group(1)) + "</code>";
            m.appendReplacement(sb, Matcher.quoteReplacement(stash(store, html)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String convertLinks(String text, List<String> store) {
        Matcher m = LINK.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String url = m.group(2).replace("\"", "&quot;");
            String openTag = stash(store, "<a href=\"" + url + "\">");
            String replacement = openTag + m.group(1) + "</a>";
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String convertEmphasis(String text) {
        String result = BOLD_ITALIC.matcher(text).replaceAll("<strong><em>$1</em></strong>");
        result = BOLD.matcher(result).replaceAll("<strong>$1</strong>");
        result = ITALIC.matcher(result).replaceAll("<em>$1</em>");
        return result;
    }

    static String restoreTokens(String text, List<String> store) {
        Matcher m = TOKEN.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            int index = Integer.parseInt(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(store.get(index)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String stash(List<String> store, String html) {
        store.add(html);
        return TOKEN_START + String.valueOf(store.size() - 1) + TOKEN_END;
    }
}
