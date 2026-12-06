package com.yd.smssync.common;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从短信正文里抠验证码。
 * 尽量宽松：数字、字母数字混合、带空格/短横线的都认，宁可多认也不漏。
 */
public class OTP {

    /** 常见关键词：中文各家写法 + 英文 */
    private static final Pattern KW = Pattern.compile(
            "(验证码|验证编码|校验码|校验编码|验证号码|确认码|确认编码|动态码|动态密码|动态口令|"
                    + "激活码|授权码|登录码|安全码|随机码|短信密码|口令|提取码|邀请码|"
                    + "code|otp|passcode|password|verification|verify|token|pin)",
            Pattern.CASE_INSENSITIVE);

    /** 触发"像验证码"判断的上下文词 */
    private static final Pattern CTX = Pattern.compile(
            "(有效|过期|失效|分钟内|小时内|请勿|勿泄露|勿告诉|不要告诉|保密|"
                    + "valid|expire|minute|min\\b|do not share|don't share)",
            Pattern.CASE_INSENSITIVE);

    /** 连续的数字或字母数字组合 */
    private static final Pattern TOKEN = Pattern.compile("(?<![A-Za-z0-9])([A-Za-z0-9]{4,12})(?![A-Za-z0-9])");

    /** 用空格/短横线分段的数字，如 123-456、1234 5678 */
    private static final Pattern SPLIT = Pattern.compile("(?<!\\d)(\\d{3,5})[\\s\\-·—]{1,2}(\\d{3,5})(?!\\d)");

    /** 纯数字 */
    private static final Pattern PURE_NUM = Pattern.compile("\\d+");

    private static final String[] NOISE = {
            "http", "https", "www", "com", "cn", "net", "org", "html", "shtml",
            "android", "apple", "huawei", "miui", "sms", "tel", "id", "app", "www"
    };

    /** 命中关键词，或正文里有"验证码味"的短消息，都算验证码短信 */
    public static boolean isOtp(String body) {
        if (body == null || body.isEmpty()) return false;
        if (KW.matcher(body).find()) return true;
        // 没关键词：短消息 + 上下文词 + 有像验证码的串，也算
        if (body.length() <= 200 && CTX.matcher(body).find()) {
            return extract(body) != null;
        }
        return false;
    }

    /** 提取验证码，取不到返回 null */
    public static String extract(String body) {
        if (body == null || body.isEmpty()) return null;

        // 1) 关键词后面 40 字符内
        String s = nearKeyword(body, true, 40);
        if (s != null) return s;

        // 2) 关键词前面 30 字符内
        s = nearKeyword(body, false, 30);
        if (s != null) return s;

        // 3) 没有关键词：整条找最像验证码的（仅当有上下文词或消息很短）
        boolean ctx = CTX.matcher(body).find();
        if (ctx || body.length() <= 60) {
            return bestIn(body, 0, body.length(), true);
        }
        return null;
    }

    /** 在关键词附近找 */
    private static String nearKeyword(String body, boolean after, int span) {
        Matcher kw = KW.matcher(body);
        while (kw.find()) {
            int a, b;
            if (after) {
                a = kw.end();
                b = Math.min(body.length(), a + span);
            } else {
                a = Math.max(0, kw.start() - span);
                b = kw.start();
            }
            if (a >= b) continue;
            String hit = bestIn(body, a, b, false);
            if (hit != null) return hit;
        }
        return null;
    }

    /** 在 [a,b) 区间里挑一个最像验证码的串 */
    private static String bestIn(String body, int a, int b, boolean strict) {
        String seg = body.substring(a, b);

        // 先看带分隔符的（123-456 / 1234 5678）
        Matcher sp = SPLIT.matcher(seg);
        String splitHit = null;
        while (sp.find()) {
            String joined = sp.group(1) + sp.group(2);
            if (plausible(joined)) splitHit = joined;
        }
        if (splitHit != null) return splitHit;

        Matcher m = TOKEN.matcher(seg);
        String best = null;
        int bestScore = -1;
        while (m.find()) {
            String g = m.group(1);
            if (!plausible(g)) continue;
            int score = score(g);
            if (score > bestScore) {
                bestScore = score;
                best = g;
            }
        }
        if (best != null) return best;
        if (strict) return null;
        return null;
    }

    /** 越像验证码分越高 */
    private static int score(String g) {
        boolean hasDigit = false, hasAlpha = false;
        for (int i = 0; i < g.length(); i++) {
            char c = g.charAt(i);
            if (c >= '0' && c <= '9') hasDigit = true;
            else hasAlpha = true;
        }
        int sc = 0;
        if (hasDigit && hasAlpha) sc += 3;        // 混合的最像
        if (!hasAlpha) sc += 1;
        if (g.length() >= 6) sc += 1;
        if (g.length() == 4) sc -= 1;
        return sc;
    }

    private static boolean plausible(String g) {
        if (g == null) return false;
        int n = g.length();
        if (n < 4 || n > 12) return false;

        String lower = g.toLowerCase();
        for (String bad : NOISE) {
            if (lower.equals(bad) || lower.contains(bad)) return false;
        }

        boolean hasDigit = false, hasAlpha = false;
        int digitCount = 0;
        for (int i = 0; i < n; i++) {
            char c = g.charAt(i);
            if (c >= '0' && c <= '9') { hasDigit = true; digitCount++; }
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) hasAlpha = true;
            else return false;
        }
        if (!hasDigit) return false;              // 纯字母不是验证码

        // 纯数字的额外过滤
        if (!hasAlpha) {
            if (digitCount == 11 && g.startsWith("1")) return false;   // 手机号
            if (digitCount == 8 && g.startsWith("20")) return false;    // 日期 20251207
            if (digitCount >= 13) return false;                          // 时间戳之类
            if (digitCount == 6 && (g.startsWith("19") || g.startsWith("20"))) return false;
        }
        return true;
    }
}