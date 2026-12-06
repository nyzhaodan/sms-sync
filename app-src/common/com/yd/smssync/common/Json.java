package com.yd.smssync.common;

/** 极简 JSON：只需要在自家两个 App 之间读写扁平对象，不引依赖。 */
public class Json {

    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 取字符串字段，不存在返回 null */
    public static String str(String json, String key) {
        if (json == null) return null;
        String p = "\"" + key + "\"";
        int i = json.indexOf(p);
        if (i < 0) return null;
        i = json.indexOf(':', i + p.length());
        if (i < 0) return null;
        i++;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        if (i >= json.length()) return null;
        char c = json.charAt(i);
        if (c == '"') {
            StringBuilder sb = new StringBuilder();
            i++;
            while (i < json.length()) {
                char ch = json.charAt(i);
                if (ch == '\\') {
                    i++;
                    if (i >= json.length()) break;
                    char e = json.charAt(i);
                    switch (e) {
                        case 'n': sb.append('\n'); break;
                        case 't': sb.append('\t'); break;
                        case 'r': sb.append('\r'); break;
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'u':
                            if (i + 4 < json.length()) {
                                try {
                                    sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                                    i += 4;
                                } catch (Exception ignored) { }
                            }
                            break;
                        default: sb.append(e);
                    }
                } else if (ch == '"') {
                    break;
                } else {
                    sb.append(ch);
                }
                i++;
            }
            return sb.toString();
        }
        if (c == 'n') return null;
        int j = i;
        while (j < json.length() && "-+.0123456789eEtruefals".indexOf(json.charAt(j)) >= 0) j++;
        String v = json.substring(i, j);
        return v.isEmpty() ? null : v;
    }

    public static long num(String json, String key, long def) {
        String s = str(json, key);
        if (s == null) return def;
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return def; }
    }

    public static boolean bool(String json, String key) {
        String s = str(json, key);
        return s != null && (s.equals("true") || s.equals("1"));
    }
}