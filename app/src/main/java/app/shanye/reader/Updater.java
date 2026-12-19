package app.shanye.reader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.net.ssl.SSLException;

/** Manual GitHub release checker with zero external dependencies. */
final class Updater {
    static final String REPO = "wyz0903/ReadingMaster";
    static final String LATEST_API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    static final String RELEASES_URL = "https://github.com/" + REPO + "/releases";
    static final int TIMEOUT_MS = 8000;
    private static final int MAX_BODY_BYTES = 512 * 1024;

    private Updater() {}

    static final class Release {
        final String tag;
        final String version;
        final String name;
        final String notes;
        final String htmlUrl;
        final String apkUrl;
        final String apkName;
        final boolean draft;
        final boolean prerelease;

        Release(String tag, String version, String name, String notes,
                String htmlUrl, String apkUrl, String apkName,
                boolean draft, boolean prerelease) {
            this.tag = tag;
            this.version = version;
            this.name = name;
            this.notes = notes;
            this.htmlUrl = htmlUrl;
            this.apkUrl = apkUrl;
            this.apkName = apkName;
            this.draft = draft;
            this.prerelease = prerelease;
        }

        String downloadUrl() {
            return apkUrl != null ? apkUrl : htmlUrl;
        }

        String briefNotes(int maxLength) {
            if (notes == null || notes.isEmpty()) return "";
            String normalized = notes.replace("\r\n", "\n").replace('\r', '\n').trim();
            while (normalized.contains("\n\n\n")) normalized = normalized.replace("\n\n\n", "\n\n");
            if (normalized.length() <= maxLength) return normalized;
            int cut = Math.max(0, maxLength - 1);
            if (cut > 0 && Character.isHighSurrogate(normalized.charAt(cut - 1))) cut--;
            return normalized.substring(0, cut).trim() + "…";
        }
    }

    static Release fetchLatest(String currentVersion) throws IOException {
        return fetchFrom(LATEST_API, currentVersion);
    }

    static Release fetchFrom(String endpoint, String currentVersion) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            String ver = (currentVersion == null || currentVersion.trim().isEmpty()) ? "0" : currentVersion.trim();
            conn.setRequestProperty("User-Agent", "ReadingMaster/" + ver);
            int code = conn.getResponseCode();
            if (code == 404) throw new IOException("尚未找到已发布的版本");
            if (code == 403 || code == 429) throw new IOException("GitHub 请求次数已达上限，请稍后再试");
            if (code < 200 || code >= 300) throw new IOException("服务器返回异常 (" + code + ")");
            try (InputStream in = conn.getInputStream()) {
                return parseRelease(readUtf8(in, MAX_BODY_BYTES));
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String readUtf8(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int total = 0, read;
        while ((read = in.read(buf)) != -1) {
            total += read;
            if (total > limit) throw new IOException("返回数据过大");
            out.write(buf, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    static String normalizeVersion(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1).trim();
        return s;
    }

    static boolean isNewer(String current, String latest) {
        if (parseVersion(latest) == null) return false;
        return compareVersions(latest, current) > 0;
    }

    static int compareVersions(String a, String b) {
        SemVer va = parseVersion(a);
        SemVer vb = parseVersion(b);
        if (va == null && vb == null) return 0;
        if (va == null) return -1;
        if (vb == null) return 1;
        int len = Math.max(va.core.length, vb.core.length);
        for (int i = 0; i < len; i++) {
            int pa = i < va.core.length ? va.core[i] : 0;
            int pb = i < vb.core.length ? vb.core[i] : 0;
            if (pa != pb) return Integer.compare(pa, pb);
        }
        if (va.pre.length == 0 && vb.pre.length == 0) return 0;
        if (va.pre.length == 0) return 1;
        if (vb.pre.length == 0) return -1;
        int preLen = Math.min(va.pre.length, vb.pre.length);
        for (int i = 0; i < preLen; i++) {
            int cmp = comparePrePart(va.pre[i], vb.pre[i]);
            if (cmp != 0) return cmp;
        }
        return Integer.compare(va.pre.length, vb.pre.length);
    }

    private static int comparePrePart(String a, String b) {
        boolean numA = isDigits(a);
        boolean numB = isDigits(b);
        if (numA && numB) {
            if (a.length() != b.length()) {
                String sa = stripLeadingZeros(a);
                String sb = stripLeadingZeros(b);
                if (sa.length() != sb.length()) return Integer.compare(sa.length(), sb.length());
                return sa.compareTo(sb);
            }
            return a.compareTo(b);
        }
        if (numA) return -1;
        if (numB) return 1;
        return a.compareTo(b);
    }

    private static boolean isDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static String stripLeadingZeros(String s) {
        int i = 0;
        while (i < s.length() - 1 && s.charAt(i) == '0') i++;
        return s.substring(i);
    }

    private static final class SemVer {
        final int[] core;
        final String[] pre;
        SemVer(int[] core, String[] pre) { this.core = core; this.pre = pre; }
    }

    private static SemVer parseVersion(String raw) {
        String s = normalizeVersion(raw);
        if (s.isEmpty()) return null;
        int plus = s.indexOf('+');
        if (plus >= 0) s = s.substring(0, plus);
        String prePart = "";
        int dash = s.indexOf('-');
        if (dash >= 0) {
            prePart = s.substring(dash + 1);
            s = s.substring(0, dash);
        }
        if (s.isEmpty()) return null;
        String[] parts = s.split("\\.", -1);
        int[] core = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            if (!isDigits(parts[i])) return null;
            try {
                core[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        String[] pre = prePart.isEmpty() ? new String[0] : prePart.split("\\.", -1);
        return new SemVer(core, pre);
    }

    private static final String VERSION = "[vV]?[0-9]+(?:\\.[0-9]+){1,3}(?:-[0-9a-zA-Z.-]+)?(?:\\+[0-9a-zA-Z.-]+)?";

    static String safeHttpsUrl(String url) {
        if (RELEASES_URL.equals(url)) return url;
        if (url == null || url.length() > 300 || !url.startsWith(RELEASES_URL + "/")) return null;
        String path = url.substring(RELEASES_URL.length());
        return path.matches("/tag/" + VERSION) ||
            path.matches("/download/" + VERSION + "/ReadingMaster-" + VERSION + "-android\\.apk") ? url : null;
    }

    static Release parseRelease(String json) throws IOException {
        if (json == null || json.trim().isEmpty()) throw new IOException("更新信息为空");
        Object parsed = new Json(json).parse();
        if (!(parsed instanceof Map<?, ?> map)) throw new IOException("更新信息格式无效");
        String tag = str(map.get("tag_name"));
        String version = normalizeVersion(tag);
        if (tag.length() > 80 || !tag.matches(VERSION) || parseVersion(version) == null) throw new IOException("无法识别最新版本号");
        String name = str(map.get("name"));
        String notes = str(map.get("body"));
        String htmlUrl = safeHttpsUrl(str(map.get("html_url")));
        if (!(RELEASES_URL + "/tag/" + tag).equals(htmlUrl)) htmlUrl = RELEASES_URL;
        boolean draft = bool(map.get("draft"));
        boolean prerelease = bool(map.get("prerelease"));
        String apkUrl = null;
        String apkName = null;
        String expected = "ReadingMaster-" + version + "-android.apk";
        Object assetsObj = map.get("assets");
        if (assetsObj instanceof List<?> assets) {
            for (Object item : assets) {
                if (!(item instanceof Map<?, ?> asset)) continue;
                String aName = str(asset.get("name"));
                if (!expected.equals(aName)) continue;
                String aUrl = str(asset.get("browser_download_url"));
                if ((RELEASES_URL + "/download/" + tag + "/" + expected).equals(aUrl)) {
                    apkUrl = aUrl;
                    apkName = aName;
                    break;
                }
            }
        }
        return new Release(tag, version, name, notes, htmlUrl, apkUrl, apkName, draft, prerelease);
    }

    private static String str(Object value) {
        return value instanceof String s ? s : "";
    }

    private static boolean bool(Object value) {
        return value instanceof Boolean b && b;
    }

    static String describeError(Throwable error) {
        if (error instanceof UnknownHostException || error instanceof ConnectException)
            return "无法连接网络，请检查网络后重试";
        if (error instanceof SocketTimeoutException)
            return "连接超时，请稍后重试";
        if (error instanceof SSLException)
            return "安全连接失败，请检查系统时间或网络";
        if (error instanceof IOException) {
            String msg = error.getMessage();
            if (msg != null && !msg.trim().isEmpty() && containsCjk(msg)) return msg.trim();
        }
        return "检查更新失败，请稍后重试";
    }

    private static boolean containsCjk(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x4e00 && c <= 0x9fff) return true;
        }
        return false;
    }

    /** Minimal RFC 8259 JSON parser so unit tests run on pure JVM without Android stubs. */
    private static final class Json {
        private final String s;
        private int pos;

        Json(String s) { this.s = s; }

        Object parse() throws IOException {
            skipWs();
            Object v = value(0);
            skipWs();
            if (pos != s.length()) throw new IOException("更新信息解析失败");
            return v;
        }

        private Object value(int depth) throws IOException {
            if (depth > 32) throw new IOException("更新信息嵌套过深");
            skipWs();
            if (pos >= s.length()) throw new IOException("更新信息不完整");
            char c = s.charAt(pos);
            return switch (c) {
                case '{' -> object(depth);
                case '[' -> array(depth);
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Map<String, Object> object(int depth) throws IOException {
            pos++;
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (pos < s.length() && s.charAt(pos) == '}') { pos++; return map; }
            while (true) {
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != '"') throw new IOException("JSON 键格式错误");
                String key = string();
                skipWs();
                if (pos >= s.length() || s.charAt(pos) != ':') throw new IOException("JSON 缺少冒号");
                pos++;
                map.put(key, value(depth+1));
                skipWs();
                if (pos >= s.length()) throw new IOException("JSON 对象未闭合");
                char next = s.charAt(pos++);
                if (next == '}') return map;
                if (next != ',') throw new IOException("JSON 对象缺少逗号");
            }
        }

        private List<Object> array(int depth) throws IOException {
            pos++;
            List<Object> list = new ArrayList<>();
            skipWs();
            if (pos < s.length() && s.charAt(pos) == ']') { pos++; return list; }
            while (true) {
                list.add(value(depth+1));
                skipWs();
                if (pos >= s.length()) throw new IOException("JSON 数组未闭合");
                char next = s.charAt(pos++);
                if (next == ']') return list;
                if (next != ',') throw new IOException("JSON 数组缺少逗号");
            }
        }

        private String string() throws IOException {
            pos++;
            StringBuilder out = new StringBuilder();
            while (pos < s.length()) {
                char c = s.charAt(pos++);
                if (c == '"') return out.toString();
                if (c == '\\') {
                    if (pos >= s.length()) throw new IOException("JSON 转义不完整");
                    char esc = s.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> out.append(esc);
                        case 'b' -> out.append('\b');
                        case 'f' -> out.append('\f');
                        case 'n' -> out.append('\n');
                        case 'r' -> out.append('\r');
                        case 't' -> out.append('\t');
                        case 'u' -> {
                            if (pos + 4 > s.length()) throw new IOException("JSON Unicode 转义不完整");
                            try {
                                out.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            } catch (NumberFormatException ex) {
                                throw new IOException("JSON Unicode 转义无效");
                            }
                            pos += 4;
                        }
                        default -> throw new IOException("JSON 转义字符无效");
                    }
                } else {
                    out.append(c);
                }
            }
            throw new IOException("JSON 字符串未闭合");
        }

        private Object literal(String word, Object value) throws IOException {
            if (!s.startsWith(word, pos)) throw new IOException("JSON 字面量无效");
            pos += word.length();
            return value;
        }

        private Number number() throws IOException {
            int start = pos;
            if (pos < s.length() && s.charAt(pos) == '-') pos++;
            int digits = pos;
            while (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9') pos++;
            if (pos == digits) throw new IOException("JSON 数字无效");
            boolean floating = false;
            if (pos < s.length() && s.charAt(pos) == '.') {
                floating = true;
                pos++;
                int frac = pos;
                while (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9') pos++;
                if (pos == frac) throw new IOException("JSON 小数无效");
            }
            if (pos < s.length() && (s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                floating = true;
                pos++;
                if (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) pos++;
                int exp = pos;
                while (pos < s.length() && s.charAt(pos) >= '0' && s.charAt(pos) <= '9') pos++;
                if (pos == exp) throw new IOException("JSON 指数无效");
            }
            String token = s.substring(start, pos);
            try {
                return floating ? Double.valueOf(token) : Long.valueOf(token);
            } catch (NumberFormatException ex) {
                return Double.valueOf(token);
            }
        }

        private void skipWs() {
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') pos++;
                else break;
            }
        }
    }
}
