package cn.qaiu.parser.impl;

import cn.qaiu.WebClientVertxInit;
import cn.qaiu.entity.FileInfo;
import cn.qaiu.entity.ShareLinkInfo;
import cn.qaiu.parser.FolderPaging;
import cn.qaiu.parser.PanBase;
import cn.qaiu.util.*;
import io.netty.handler.codec.http.cookie.DefaultCookie;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.MultiMap;
import io.vertx.core.Promise;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.net.ProxyOptions;
import io.vertx.core.net.ProxyType;
import io.vertx.ext.web.client.HttpResponse;
import io.vertx.ext.web.client.WebClient;
import io.vertx.ext.web.client.WebClientOptions;
import io.vertx.ext.web.client.WebClientSession;
import org.openjdk.nashorn.api.scripting.ScriptObjectMirror;

import javax.script.ScriptException;
import java.io.ByteArrayInputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * 蓝奏云解析工具
 *
 * @author QAIU
 */
public class LzTool extends PanBase {

    private final WebClientSession webClientSession;

    /**
     * 没有原始分享页主机时才使用（目录内文件 ID、shareKey 占位）。
     * 与 PanDomainTemplate.LZ 标准模板一致：{@code https://w1.lanzn.com/{shareKey}}。
     * 已有分享页不要改写到 wwww.lanzoux.com，部分出口连四个 w 的域名会超时。
     */
    public static final String SHARE_URL_PREFIX = "https://w1.lanzn.com/";
    /** 页面 URL 解析失败时的源站兜底，与 {@link #SHARE_URL_PREFIX} 同主机。 */
    private static final String SHARE_ORIGIN = "https://w1.lanzn.com";
    /**
     * 目录 filemoreajax.php 换域顺序。个性域名上会立刻返回「已超时」。
     * wwww 只放最后，避免单一主机超时直接失败。
     * 文件 ajax 走 {@link #FILE_AJAX_FALLBACK_ORIGINS}，不要把 apifile 混进目录列表。
     */
    static final List<String> AJAX_FALLBACK_ORIGINS = List.of(
            "https://w1.lanzn.com",
            "https://www.lanzoux.com",
            "https://wwww.lanzoux.com"
    );
    /**
     * 文件页 iframe / 密码页里的 ajaxfile.php 经常是绝对地址
     * {@code https://apifile.lanzouw.com/ajaxfile.php?file=…}。
     * 相对路径打到页面源站或 w1/www 会空响应。apifile 放在文件 ajax 兜底的最前，
     * 页面源站空响应后立刻换过去，不在四 w 上耗光超时。
     */
    static final String APIFILE_ORIGIN = "https://apifile.lanzouw.com";
    static final List<String> FILE_AJAX_FALLBACK_ORIGINS = List.of(
            APIFILE_ORIGIN,
            "https://w1.lanzn.com",
            "https://www.lanzoux.com",
            "https://wwww.lanzoux.com"
    );
    /** filemoreajax.php 每页条数（含 id=-1 占位项），不足即最后一页。 */
    static final int LZ_FOLDER_PAGE_SIZE = 50;
    /** 目录页不渲染的占位项 id。 */
    static final String LZ_PLACEHOLDER_ID = "-1";
    /** 同一组 t/k 两次 filemoreajax 间隔不足约 1.5 秒时返回 zt=4「请刷新，重试」。 */
    static final int LZ_ZT_REFRESH = 4;
    static final long LZ_PAGE_INTERVAL_MS = 1500;
    /** zt=4 时同页重试的等待时间：实测多数 2 秒内恢复，个别需要约 5 秒。 */
    static final long[] LZ_REFRESH_RETRY_DELAYS_MS = {2000, 5000};
    static final int LZ_REFRESH_RETRIES = LZ_REFRESH_RETRY_DELAYS_MS.length;
    /** 无游标时从第 1 页顺序翻的最大页数，保证一次请求能在路由超时（默认 15 秒）内完成。 */
    static final int LZ_MAX_WALK_PAGES = 6;
    /** 分享页 / ajax 请求超时 */
    private static final long REQUEST_TIMEOUT = 8000;
    /** 下载域跳转与二次验证超时，链路更长 */
    private static final long DOWNLOAD_TIMEOUT = 10000;
    private static final Pattern IFRAME_FN = Pattern.compile(
            "src\\s*=\\s*[\"'](/fn\\?[^\"'\\s>]+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_WP_SIGN = Pattern.compile("wp_sign\\s*=\\s*'([^']+)'");
    private static final Pattern P_AJAXDATA = Pattern.compile("ajaxdata\\s*=\\s*'([^']+)'");
    private static final Pattern P_WEBSIGN = Pattern.compile("'websign'\\s*:\\s*'([^']*)'");
    private static final Pattern P_WEBPAGE = Pattern.compile("[?&]webpage=([^&\"'\\s#]+)");
    /**
     * 页面脚本里的绝对 ajax，例如 https://apifile.lanzouw.com/ajaxfile.php?file=123。
     * 文件名有 ajaxm / ajaxfile / ajaxfiles 三种，2026-11 起文件页 iframe 改用 ajaxfiles.php。
     */
    private static final Pattern P_AJAX_ABSOLUTE = Pattern.compile(
            "['\"]((?:https?:)?//[^'\"\\s<>]+/ajax(?:m|files?)\\.php\\?file=\\d+)['\"]",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern P_AJAX_PATH = Pattern.compile("(?:['\"/]|^)(ajax(?:m|files?)\\.php\\?file=\\d+)");
    private static final Pattern P_SIGN = Pattern.compile("'sign'\\s*:\\s*'([^']+)'");
    private static final Pattern P_ISNGIS = Pattern.compile("var\\s+isngis\\s*=\\s*'([^']+)'");
    private static final Pattern P_VERIFY_FILE = Pattern.compile("'file'\\s*:\\s*'([^']+)'");
    /** 蓝奏「取消分享 / 地址错误」提示页 */
    private static final Pattern P_OFF_MSG = Pattern.compile("class=\"off1\"></div>\\s*</div>\\s*([^<]{2,80})<");
    /** ESA 反爬挑战页特征 */
    private static final String ARG1_MARK = "var arg1='";
    /**
     * 目录列表 ajax：旧页面是相对地址 {@code /filemoreajax.php?file=N}，
     * 2026-12 起部分页面（含密码目录页）改为跨站绝对地址
     * {@code https://apifile2.woozooo.com/ajaxfolder.php?file=N}。两种都识别，单双引号均可。
     */
    private static final Pattern P_FILEMORE = Pattern.compile(
            "url\\s*:\\s*['\"]((?:(?:https?:)?//[^'\"\\s<>]+)?/(?:filemoreajax|ajaxfolder)\\.php\\?file=\\d+)['\"]"
                    + "[\\s\\S]*?data\\s*:\\s*\\{([^}]+)\\}");
    /** 目录列表走 ajaxfolder.php 时的跨站接口主机，游标续页拿不到页面里的绝对地址时用它兜底。 */
    static final String FOLDER_APIFILE_ORIGIN = "https://apifile2.woozooo.com";
    /** 风控提示页隐藏块里的访问 IP 标记，如 {@code folder66477ufolder66477ip203.0.113.8}。前面不能是字母，避免命中 zip 等单词。 */
    private static final Pattern P_RISK_IP = Pattern.compile("(?<![A-Za-z])ip\\d");
    private static final Pattern P_DATA_KV = Pattern.compile("'(\\w+)'\\s*:\\s*('(?:\\\\'|[^'])*'|\\d+|\\w+)");
    /** CDN 直链里的 yyyy/mm/dd 分享日期 */
    private static final Pattern P_URL_DATE = Pattern.compile("\\d{4}/\\d{1,2}/\\d{1,2}");
    private static final Pattern P_INLINE_SCRIPT =
            Pattern.compile("(?is)<script(?![^>]*\\bsrc\\s*=)[^>]*>(.*?)</script>");
    private static final Pattern P_FI_NAME =
            Pattern.compile("padding: 56px 0px 20px 0px;\">(.*?)<|filenajax\">(.*?)<"
                    + "|class=\"b\"><span>(.*?)</span>");
    private static final Pattern P_FI_SIZE =
            Pattern.compile(">文件大小：</span>(.*?)<br>|\"n_filesize\">大小：(.*?)</div>"
                    + "|文件大小：</div><div class=\"fileinforight\">(.*?)</div>");
    private static final Pattern P_FI_AUTHOR =
            Pattern.compile(">分享用户：</span><font>(.*?)</font>|获取<span>(.*?)</span>的文件|\"user-name\">(.*?)</"
                    + "|分享用户：</div>[\\s\\S]{0,400}?<font[^>]*>(.*?)</font>");
    private static final Pattern P_FI_DESC =
            Pattern.compile("(?s)文件描述：</span><br>(.*?)</td>|class=\"n_box_des\">(.*?)</div>");
    private static final Pattern P_FI_ID = Pattern.compile("\\?f=(.*?)&|fid = (.*?);");
    private static final Pattern P_FI_TIME = Pattern.compile(">上传时间：</span>(.*?)<");
    /** 分享页导航头，只读共享；需要改写时先 addAll 到新 MultiMap。 */
    private static final MultiMap PAGE_HEADERS = HeaderUtils.parseHeaders("""
        Accept: text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7
        Accept-Encoding: identity
        Accept-Language: zh-CN,zh;q=0.9,en;q=0.8,en-GB;q=0.7,en-US;q=0.6
        Cache-Control: max-age=0
        DNT: 1
        Priority: u=0, i
        Sec-CH-UA: "Chromium";v="134", "Not:A-Brand";v="24", "Google Chrome";v="134"
        Sec-CH-UA-Mobile: ?0
        Sec-CH-UA-Platform: "Windows"
        Sec-Fetch-Dest: document
        Sec-Fetch-Mode: navigate
        Sec-Fetch-Site: cross-site
        Sec-Fetch-User: ?1
        Upgrade-Insecure-Requests: 1
        User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36
        """);

    private static final String DOWN_AJAX_HEADERS = """
            Accept: application/json, text/javascript, */*; q=0.01
            Accept-Encoding: identity
            Accept-Language: zh-CN,zh;q=0.9,en;q=0.8,en-GB;q=0.7,en-US;q=0.6
            Cache-Control: no-cache
            Content-Type: application/x-www-form-urlencoded
            Pragma: no-cache
            Sec-Fetch-Dest: empty
            Sec-Fetch-Mode: cors
            Sec-Fetch-Site: same-origin
            User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36
            X-Requested-With: XMLHttpRequest
            sec-ch-ua: "Chromium";v="134", "Not:A-Brand";v="24", "Google Chrome";v="134"
            sec-ch-ua-mobile: ?0
            sec-ch-ua-platform: "Windows"
            """;

    private static final String VERIFY_AJAX_HEADERS = """
            Accept: application/json, text/javascript, */*; q=0.01
            Accept-Encoding: identity
            Accept-Language: zh-CN,zh;q=0.9
            Content-Type: application/x-www-form-urlencoded
            Sec-Fetch-Dest: empty
            Sec-Fetch-Mode: cors
            Sec-Fetch-Site: same-origin
            X-Requested-With: XMLHttpRequest
            """;

    public LzTool() {
        super();
        this.webClientSession = WebClientSession.create(createLzClient(null));
    }

    public LzTool(ShareLinkInfo shareLinkInfo) {
        super(shareLinkInfo);
        this.webClientSession = WebClientSession.create(createLzClient(shareLinkInfo));
    }

    /**
     * ESA 对 gzip 响应常见不带可识别的 Content-Encoding，需客户端自动解压；
     * 开源版没有 createBaseClientOptions，这里按 PanBase 同样规则带上 proxy，避免绕过全局代理。
     */
    private static WebClient createLzClient(ShareLinkInfo shareLinkInfo) {
        WebClientOptions opts = new WebClientOptions()
                .setConnectTimeout(10000)
                .setFollowRedirects(false)
                .setDecompressionSupported(true)
                .setUserAgentEnabled(false)
                .setIdleTimeout(12);
        if (shareLinkInfo != null && shareLinkInfo.getOtherParam().containsKey("proxy")) {
            JsonObject proxy = (JsonObject) shareLinkInfo.getOtherParam().get("proxy");
            if (proxy != null && proxy.getString("host") != null && proxy.getInteger("port") != null) {
                ProxyOptions proxyOptions = new ProxyOptions()
                        .setType(ProxyType.valueOf(proxy.getString("type", "http").toUpperCase()))
                        .setHost(proxy.getString("host"))
                        .setPort(proxy.getInteger("port"));
                String username = proxy.getString("username");
                if (username != null && !username.isEmpty()) {
                    proxyOptions.setUsername(username);
                }
                String password = proxy.getString("password");
                if (password != null && !password.isEmpty()) {
                    proxyOptions.setPassword(password);
                }
                opts.setProxyOptions(proxyOptions);
            }
        }
        if (opts.getConnectTimeout() <= 0) {
            opts.setConnectTimeout(10000);
        }
        return WebClient.create(WebClientVertxInit.get(), opts);
    }

    /**
     * Vert.x decompressionSupported 可能已经解压，但响应头仍带 gzip；
     * 再走 PanBase.asText 会二次解压得到乱码，iframe / down_p 都匹配不到。
     */
    @Override
    protected String asText(HttpResponse<?> res) {
        try {
            Object raw = res.body();
            if (raw instanceof Buffer body && body.length() > 0) {
                int i = 0;
                int len = body.length();
                while (i < len) {
                    byte c = body.getByte(i);
                    if (c != ' ' && c != '\n' && c != '\r' && c != '\t') {
                        if (c == '<' || c == '{' || c == '[') {
                            return body.toString();
                        }
                        if ((c & 0xff) == 0x1f && i + 1 < len && (body.getByte(i + 1) & 0xff) == 0x8b) {
                            return gunzipUtf8(body);
                        }
                        break;
                    }
                    i++;
                }
            }
        } catch (Exception ignored) {
        }
        return super.asText(res);
    }

    private static String gunzipUtf8(Buffer body) {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(body.getBytes()))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return body.toString();
        }
    }

    @Override
    protected JsonObject asJson(HttpResponse<?> res) {
        JsonObject parsed = parseLzJson(asText(res));
        if (parsed != null) {
            return parsed;
        }
        return super.asJson(res);
    }

    /** ajax 常被标成 gzip/text/json，body 可能已解压或为空，不能直接 bodyAsJsonObject。 */
    private static JsonObject parseLzJson(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        int start = t.indexOf('{');
        if (start < 0) {
            return null;
        }
        try {
            return new JsonObject(t.substring(start));
        } catch (Exception e) {
            return null;
        }
    }

    private static String jsonString(JsonObject json, String key) {
        Object v = json.getValue(key);
        if (v == null) {
            return null;
        }
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "0".equals(s) || "null".equalsIgnoreCase(s)) {
            return null;
        }
        return s;
    }

    /** 目录文件下载接口会先用 shareKey="-" 占位，不能当成真实分享路径。 */
    private static boolean isPlaceholderShare(String u) {
        if (u == null || u.isBlank()) {
            return true;
        }
        String path = lzSharePath(u);
        return path.isEmpty() || "-".equals(path);
    }

    /**
     * 分享页 / 目录页 GET 保留原始主机和路径。
     * 只有分享路径缺失（空链接、shareKey 占位）时才落到 {@link #SHARE_URL_PREFIX}。
     */
    static String resolveSharePageUrl(String shareUrl, String standardUrl, String shareKey) {
        String u = shareUrl;
        if (isPlaceholderShare(u)) {
            u = standardUrl;
        }
        if (isPlaceholderShare(u)) {
            return canonicalShareUrl(shareKey, null);
        }
        int q = u.indexOf('?');
        String query = null;
        if (q > 0) {
            query = u.substring(q + 1);
            u = u.substring(0, q);
        }
        int schemeEnd = u.indexOf("://");
        if (schemeEnd < 0) {
            return appendWebpage(u, query);
        }
        int pathStart = u.indexOf('/', schemeEnd + 3);
        if (pathStart < 0) {
            String base = u.endsWith("/") ? u : u + "/";
            if (shareKey == null || shareKey.isBlank() || "-".equals(shareKey)) {
                return appendWebpage(base, query);
            }
            return appendWebpage(base + shareKey, query);
        }
        return appendWebpage(u, query);
    }

    /**
     * 提取码：优先用调用方单独传入的 sharePassword；为空时从分享链接查询串里的 {@code pwd=} 取。
     * 蓝奏模板的 KEY 是 {@code (?<KEY>.+)}，整串粘贴 {@code .../b00yaejvte?pwd=1234} 时不会拆出提取码。
     */
    private String sharePassword() {
        String pwd = shareLinkInfo.getSharePassword();
        if (pwd != null && !pwd.isBlank() && !"-".equals(pwd)) {
            return pwd;
        }
        String fromUrl = pwdFromQuery(shareLinkInfo.getShareUrl());
        if (fromUrl == null) {
            fromUrl = pwdFromQuery(shareLinkInfo.getStandardUrl());
        }
        return fromUrl;
    }

    static String pwdFromQuery(String url) {
        if (url == null) {
            return null;
        }
        int q = url.indexOf('?');
        if (q < 0) {
            return null;
        }
        String query = url.substring(q + 1);
        int hash = query.indexOf('#');
        if (hash >= 0) {
            query = query.substring(0, hash);
        }
        for (String part : query.split("&")) {
            if (part.startsWith("pwd=") && part.length() > 4) {
                try {
                    return java.net.URLDecoder.decode(part.substring(4), java.nio.charset.StandardCharsets.UTF_8);
                } catch (IllegalArgumentException e) {
                    return part.substring(4);
                }
            }
        }
        return null;
    }

    private String resolveShareUrl() {
        return resolveSharePageUrl(
                shareLinkInfo.getShareUrl(),
                shareLinkInfo.getStandardUrl(),
                shareLinkInfo.getShareKey());
    }

    /** 无原始主机时用标准下载域拼分享路径，不再写死 wwww.lanzoux.com。 */
    private static String canonicalShareUrl(String shareKey, String query) {
        if (shareKey == null || shareKey.isBlank() || "-".equals(shareKey)) {
            return appendWebpage(SHARE_URL_PREFIX, query);
        }
        return appendWebpage(SHARE_URL_PREFIX + shareKey, query);
    }

    /**
     * 目录内文件页主机：沿用已有分享主机，否则用 {@link #SHARE_URL_PREFIX}。
     */
    static String sharePageHostBase(String shareUrl, String standardUrl) {
        String u = !isPlaceholderShare(shareUrl) ? shareUrl : standardUrl;
        if (!isPlaceholderShare(u)) {
            String origin = normalizeOrigin(originOf(u, SHARE_ORIGIN));
            return origin + "/";
        }
        return SHARE_URL_PREFIX;
    }

    /**
     * 目录 filemore 的 POST 主机顺序：分享页源站优先（普通节点通常可用），
     * 然后是稳定下载域。wwww.lanzoux.com 固定排在最后。
     */
    static List<String> ajaxOrigins(String pageUrl) {
        List<String> origins = new ArrayList<>();
        addAjaxOrigin(origins, normalizeOrigin(originOf(pageUrl, "")));
        for (String candidate : AJAX_FALLBACK_ORIGINS) {
            addAjaxOrigin(origins, candidate);
        }
        return origins;
    }

    /**
     * 文件 ajax 主机顺序。页面里若写出绝对 ajax URL，该主机最先尝试；
     * 否则先打页面源站。空响应后再试 {@link #APIFILE_ORIGIN}，四 w 仍在最后。
     *
     * @param ajaxTarget {@link #fileAjaxTarget} 的返回值，绝对 URL 或相对路径；可为 null
     */
    static List<String> fileAjaxOrigins(String pageUrl, String ajaxTarget) {
        List<String> origins = new ArrayList<>();
        addAjaxOrigin(origins, originFromAjaxTarget(ajaxTarget));
        addAjaxOrigin(origins, normalizeOrigin(originOf(pageUrl, "")));
        for (String candidate : FILE_AJAX_FALLBACK_ORIGINS) {
            addAjaxOrigin(origins, candidate);
        }
        return origins;
    }

    /**
     * 从分享页或 iframe HTML 取出文件 ajax 地址。
     * 绝对 URL（含协议相对 {@code //host/...}）原样返回；否则返回以 {@code /} 开头的相对路径。
     */
    static String fileAjaxTarget(String html) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        Matcher abs = P_AJAX_ABSOLUTE.matcher(html);
        if (abs.find()) {
            String url = abs.group(1);
            if (url.startsWith("//")) {
                url = "https:" + url;
            }
            return url;
        }
        Matcher ajax = P_AJAX_PATH.matcher(html);
        if (!ajax.find()) {
            return null;
        }
        return "/" + ajax.group(1);
    }

    /** 分享页 / iframe 里的文件 ajax 表单；提取不到时返回 null。 */
    static Map<String, String> fileAjaxForm(String html, String pwd) {
        AjaxCall call = extractAjaxFromHtml(html, pwd);
        return call == null ? null : call.form();
    }

    /**
     * 文件 ajax 头。官方页把下载 POST 打到 apifile / apifile2 等跨站主机，
     * 浏览器会带 Origin 且 Sec-Fetch-Site=cross-site；写 same-origin 与 Referer 矛盾，部分出口会被 ESA 拦。
     */
    static MultiMap fileAjaxHeaders(String pageUrl, String ajaxTarget) {
        MultiMap headers = HeaderUtils.parseHeaders(DOWN_AJAX_HEADERS);
        String page = pageUrl == null ? "" : pageUrl.trim();
        if (!page.isEmpty()) {
            headers.set("referer", page);
        }
        String pageOrigin = normalizeOrigin(originOf(page, ""));
        String ajaxOrigin = originFromAjaxTarget(ajaxTarget);
        if (ajaxOrigin.isEmpty()) {
            ajaxOrigin = pageOrigin;
        }
        if (!pageOrigin.isEmpty()) {
            headers.set("origin", pageOrigin);
        }
        if (!ajaxOrigin.isEmpty() && !ajaxOrigin.equalsIgnoreCase(pageOrigin)) {
            headers.set("Sec-Fetch-Site", "cross-site");
        } else {
            headers.set("Sec-Fetch-Site", "same-origin");
        }
        return headers;
    }

    private static void addAjaxOrigin(List<String> origins, String origin) {
        if (origin != null && origin.contains("://") && !origins.contains(origin)) {
            origins.add(origin);
        }
    }

    private static String originFromAjaxTarget(String ajaxTarget) {
        if (ajaxTarget == null) {
            return "";
        }
        if (ajaxTarget.startsWith("http://") || ajaxTarget.startsWith("https://")) {
            return normalizeOrigin(originOf(ajaxTarget, ""));
        }
        return "";
    }

    private static String normalizeOrigin(String origin) {
        if (origin == null) {
            return "";
        }
        String o = origin.trim();
        while (o.endsWith("/")) {
            o = o.substring(0, o.length() - 1);
        }
        return o;
    }

    /**
     * 个性域名常见 {@code inf=已超时}，或响应根本不是 JSON。这类结果说明当前主机不可用，应换下一个域名。
     * 密码错误、分享失效等业务错误不换域名。
     */
    static boolean ajaxResponseShouldFallback(String text) {
        if (text == null || text.isBlank()) {
            return true;
        }
        JsonObject json = parseLzJson(text);
        if (json == null) {
            return true;
        }
        Integer zt = jsonInt(json, "zt");
        if (zt != null && zt == 1) {
            return false;
        }
        String info = ajaxInfoText(json);
        return info != null && info.contains("超时");
    }

    private static Integer jsonInt(JsonObject json, String key) {
        Object v = json.getValue(key);
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v instanceof CharSequence) {
            try {
                return Integer.parseInt(v.toString().trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String ajaxInfoText(JsonObject json) {
        for (String key : new String[]{"inf", "info"}) {
            Object v = json.getValue(key);
            if (v instanceof CharSequence) {
                String s = v.toString().trim();
                if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                    return s;
                }
            }
        }
        return null;
    }

    /** 目录文件 ID 可能带 webpage=，必须保留；pwd 走独立字段，不拼进 URL。 */
    private static String appendWebpage(String url, String query) {
        if (query == null || query.isBlank()) {
            return url;
        }
        for (String part : query.split("&")) {
            if (part.startsWith("webpage=")) {
                return url + "?" + part;
            }
        }
        return url;
    }

    public Future<String> parse() {
        String sUrl = resolveShareUrl();
        final String pwd = sharePassword();

        getWithArg1Retry(sUrl, PAGE_HEADERS)
                .onSuccess(html -> doParser(html, pwd, sUrl))
                .onFailure(handleFail(sUrl));
        return promise.future();
    }

    private void doParser(String html, String pwd, String sUrl) {
        if (isLzFolderShare(sUrl, html)) {
            fail("该链接为蓝奏云目录分享，请使用目录解析接口");
            return;
        }
        setFileInfo(html, shareLinkInfo);
        Matcher matcher = IFRAME_FN.matcher(html);
        if (!matcher.find()) {
            if (html.contains("down_p") || html.contains("id=\"pwd\"") || html.contains("id='pwd'")) {
                if (pwd == null || pwd.isBlank()) {
                    fail("需要访问密码");
                    return;
                }
                if (!postAjaxFromHtml(sUrl, html, pwd)) {
                    fail("密码页未找到下载参数，可能密码错误或分享已失效");
                }
            } else {
                Matcher offMatcher = P_OFF_MSG.matcher(html);
                if (offMatcher.find()) {
                    fail(offMatcher.group(1).trim());
                } else {
                    fail("未找到下载入口，可能被风控拦截或分享已失效");
                }
            }
            return;
        }
        String iframePath = matcher.group(1);
        String absoluteURI = joinUrl(originOf(sUrl, SHARE_ORIGIN) + "/", iframePath);
        getWithArg1Retry(absoluteURI, PAGE_HEADERS)
                .onSuccess(iframeHtml -> {
                    if (!postAjaxFromHtml(absoluteURI, iframeHtml, null)) {
                        fail(absoluteURI + " -> " + sUrl + ": 获取失败0, 可能分享已失效");
                    }
                })
                .onFailure(handleFail(absoluteURI));
    }

    private Future<String> getWithArg1Retry(String url, MultiMap headers) {
        return sendWithArg1Retry(url,
                () -> webClientSession.getAbs(url).timeout(REQUEST_TIMEOUT).putHeaders(headers).send());
    }

    private Future<String> postFormWithArg1Retry(String url, MultiMap headers, MultiMap form) {
        return sendWithArg1Retry(url,
                () -> webClientSession.postAbs(url).timeout(REQUEST_TIMEOUT).putHeaders(headers).sendForm(form));
    }

    /** ESA 挑战页只需算出 acw_sc__v2 后原样重放一次，各解析步骤共用。 */
    private Future<String> sendWithArg1Retry(String url, Supplier<Future<HttpResponse<Buffer>>> sender) {
        return sender.get().map(this::asText).compose(html -> {
            if (html == null || !html.contains(ARG1_MARK)) {
                return Future.succeededFuture(html);
            }
            if (!applyArg1Cookie(html, url)) {
                return Future.failedFuture("蓝奏云反爬 arg1 Cookie 解析失败，页面内容异常");
            }
            return sender.get().map(this::asText).compose(retried ->
                    retried != null && retried.contains(ARG1_MARK)
                            ? Future.failedFuture("蓝奏云反爬校验失败，请稍后重试")
                            : Future.succeededFuture(retried));
        });
    }

    private boolean applyArg1Cookie(String html, String url) {
        int beginIndex = html.indexOf("arg1='") + 6;
        int endIndex = html.indexOf("';", beginIndex);
        if (beginIndex < 6 || endIndex == -1 || endIndex <= beginIndex) {
            return false;
        }
        String arg1 = html.substring(beginIndex, endIndex);
        putSessionCookie("acw_sc__v2", AcwScV2Generator.acwScV2Simple(arg1), url, null);
        return true;
    }

    private String getJsByPwd(String pwd, String html, String subText) {
        String jsText = getJsText(html);

        if (jsText == null) {
            throw new RuntimeException("获取失败1, 可能分享已失效");
        }
        jsText = jsText.replace("document.getElementById('pwd').value", "\"" + pwd + "\"");
        int i = jsText.indexOf(subText);
        if (i > 0) {
            jsText = jsText.substring(0, i);
        }
        return jsText;
    }

    private boolean postAjaxFromHtml(String referer, String html, String pwd) {
        AjaxCall call = extractAjaxFromHtml(html, pwd);
        if (call == null) {
            return false;
        }
        getDownURL(referer, call);
        return true;
    }

    /** 页面里提取出的 ajax 调用。absoluteUrl 非空时优先打该主机。 */
    private record AjaxCall(String path, Map<String, String> form, String absoluteUrl) {
        private AjaxCall(String path, Map<String, String> form) {
            this(path, form, null);
        }

        MultiMap toForm() {
            MultiMap m = MultiMap.caseInsensitiveMultiMap();
            form.forEach(m::set);
            return m;
        }
    }

    private static AjaxCall extractAjaxFromHtml(String html, String pwd) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        String target = fileAjaxTarget(html);
        if (target == null) {
            return null;
        }
        String absolute = target.startsWith("http://") || target.startsWith("https://") ? target : null;
        String ajaxPath = absolute == null ? target : pathOfAbsolute(absolute);
        Map<String, String> data = new LinkedHashMap<>();
        data.put("action", "downprocess");
        Matcher wp = P_WP_SIGN.matcher(html);
        Matcher ad = P_AJAXDATA.matcher(html);
        Matcher isngis = P_ISNGIS.matcher(html);
        String lastIsngis = null;
        while (isngis.find()) {
            if (!isngis.group(1).isEmpty()) {
                lastIsngis = isngis.group(1);
            }
        }
        if (wp.find()) {
            data.put("sign", wp.group(1));
            if (ad.find()) {
                data.put("websignkey", ad.group(1));
                data.put("signs", ad.group(1));
            }
            data.put("websign", "");
            Matcher ws = P_WEBSIGN.matcher(html);
            if (ws.find()) {
                data.put("websign", ws.group(1));
            }
            data.put("kd", "1");
            data.put("ves", "1");
            if (pwd != null && !pwd.isEmpty()) {
                data.put("p", pwd);
            }
        } else if (lastIsngis != null) {
            data.put("sign", lastIsngis);
            data.put("kd", "1");
            if (pwd != null && !pwd.isEmpty()) {
                data.put("p", pwd);
            }
        } else {
            List<String> signs = new ArrayList<>();
            Matcher sm = P_SIGN.matcher(html);
            while (sm.find()) {
                signs.add(sm.group(1));
            }
            if (signs.isEmpty()) {
                return null;
            }
            data.put("sign", signs.size() > 1 ? signs.get(1) : signs.get(0));
            if (pwd != null && !pwd.isEmpty()) {
                data.put("p", pwd);
            }
            data.put("kd", "1");
            Matcher ad2 = P_AJAXDATA.matcher(html);
            if (ad2.find()) {
                data.put("websignkey", ad2.group(1));
                data.put("signs", ad2.group(1));
            }
        }
        return new AjaxCall(ajaxPath, data, absolute);
    }

    private static String pathOfAbsolute(String url) {
        try {
            URL u = new URL(url);
            String path = u.getPath() == null ? "" : u.getPath();
            if (u.getQuery() != null && !u.getQuery().isEmpty()) {
                path = path + "?" + u.getQuery();
            }
            if (!path.startsWith("/")) {
                path = "/" + path;
            }
            return path;
        } catch (Exception e) {
            return url;
        }
    }

    private static AjaxCall extractFolderAjax(String html, String pwd) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        Matcher block = P_FILEMORE.matcher(html);
        if (!block.find()) {
            return null;
        }
        Map<String, String> data = new LinkedHashMap<>();
        Matcher kv = P_DATA_KV.matcher(block.group(2));
        while (kv.find()) {
            String key = kv.group(1);
            String raw = kv.group(2);
            if ("pwd".equals(key)) {
                data.put(key, pwd == null ? "" : pwd);
                continue;
            }
            if ("pg".equals(key) || "pgs".equals(key)) {
                data.put("pg", "1");
                continue;
            }
            data.put(key, resolveJsValue(html, raw));
        }
        if (!data.containsKey("fid") || !data.containsKey("t") || !data.containsKey("k")) {
            return null;
        }
        if (pwd != null && !pwd.isEmpty()) {
            data.put("pwd", pwd);
        }
        return folderAjaxCall(block.group(1), data);
    }

    /**
     * 页面给出的目录 ajax 地址拆成相对路径和绝对地址。绝对地址（含协议相对 {@code //host/...}）
     * 记到 absoluteUrl，POST 时优先打该主机；path 始终是相对路径，游标只保存相对路径。
     */
    private static AjaxCall folderAjaxCall(String target, Map<String, String> data) {
        String url = target;
        if (url.startsWith("//")) {
            url = "https:" + url;
        }
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return new AjaxCall(pathOfAbsolute(url), data, url);
        }
        return new AjaxCall(url.startsWith("/") ? url : "/" + url, data);
    }

    static Map<String, String> folderAjaxForm(String html, String pwd) {
        AjaxCall call = extractFolderAjax(html, pwd);
        return call == null ? null : call.form();
    }

    static String folderAjaxPath(String html, String pwd) {
        AjaxCall call = extractFolderAjax(html, pwd);
        return call == null ? null : call.path();
    }

    private static String resolveJsValue(String html, String raw) {
        if (raw == null) {
            return "";
        }
        if (raw.length() >= 2 && raw.charAt(0) == '\'' && raw.charAt(raw.length() - 1) == '\'') {
            return raw.substring(1, raw.length() - 1);
        }
        if (raw.matches("\\d+")) {
            return raw;
        }
        Matcher m = Pattern.compile("var\\s+" + Pattern.quote(raw) + "\\s*=\\s*'([^']*)'").matcher(html);
        if (m.find()) {
            return m.group(1);
        }
        if ("pgs".equals(raw)) {
            return "1";
        }
        return raw;
    }

    private String getJsText(String html) {
        if (html == null || html.isEmpty()) {
            return null;
        }
        Matcher m = P_INLINE_SCRIPT.matcher(html);
        String lastAjax = null;
        while (m.find()) {
            String body = m.group(1).replaceAll("<!--.*?-->", "").trim();
            if (body.isEmpty()) {
                continue;
            }
            if (body.contains("$.ajax") || body.contains("down_p") || body.contains("wp_sign")
                    || body.contains("ajaxdata") || body.contains("filemoreajax")) {
                lastAjax = body;
            }
        }
        if (lastAjax != null) {
            return lastAjax;
        }
        String jsTagStart = "<script type=\"text/javascript\">";
        int index = html.lastIndexOf(jsTagStart);
        if (index == -1) {
            return null;
        }
        int startPos = index + jsTagStart.length();
        int endPos = html.indexOf("</script>", startPos);
        if (endPos < 0) {
            return null;
        }
        String fallback = html.substring(startPos, endPos).replaceAll("<!--.*-->", "");
        if (fallback.contains("$.ajax") || fallback.contains("wp_sign") || fallback.contains("down_p")
                || fallback.contains("ajaxdata") || fallback.contains("filemoreajax")) {
            return fallback;
        }
        return null;
    }

    private void getDownURL(String referer, AjaxCall call) {
        // 文件 ajax 优先用页面里的绝对地址（常见 apifile / apifile2）。
        // 页面源站空响应再换 FILE_AJAX_FALLBACK_ORIGINS，wwww 仍在最后。
        // iframe / 分享页的 Referer 保持原主机，不把页面 GET 改写到 wwww。
        String page = referer != null && !referer.isBlank() ? referer : resolveShareUrl();
        String target = call.absoluteUrl() != null ? call.absoluteUrl() : call.path();
        MultiMap headers = fileAjaxHeaders(page, target);
        postAjaxAt(fileAjaxOrigins(page, target), 0, call, headers, this::handleAjaxDownResponse, null);
    }

    /**
     * 依次向 {@link #ajaxOrigins} 发 POST。连接失败或「已超时」换下一个主机；
     * wwww.lanzoux.com 只在最后尝试。业务错误（密码、失效）立即返回。
     */
    private void postAjaxWithFallback(String pageUrl, AjaxCall call, MultiMap headers,
                                       Handler<String> onBody, Handler<Throwable> onFailure) {
        postAjaxAt(ajaxOrigins(pageUrl), 0, call, headers, onBody, onFailure);
    }

    private void postFolderAjaxWithFallback(String pageUrl, AjaxCall call,
                                            Handler<String> onBody, Handler<Throwable> onFailure) {
        postFolderAjaxAt(folderAjaxOrigins(pageUrl, call.path(), call.absoluteUrl()), 0, pageUrl, call,
                onBody, onFailure);
    }

    /**
     * 与 {@link #postAjaxAt} 相同的换域逻辑，但每个主机单独设置请求头，并且 ajaxfolder.php
     * 在备用域名上回 407 时改试旧的 filemoreajax.php（同一表单，分享页源站仍可用）。
     */
    private void postFolderAjaxAt(List<String> origins, int index, String pageUrl, AjaxCall call,
                                  Handler<String> onBody, Handler<Throwable> onFailure) {
        if (index >= origins.size()) {
            onFailure.handle(new RuntimeException("蓝奏 ajax 全部域名均失败"));
            return;
        }
        String origin = origins.get(index);
        boolean hasNext = index + 1 < origins.size();
        MultiMap headers = folderAjaxHeaders(pageUrl, origin);
        postFolderAjaxUrl(joinUrl(origin + "/", call.path()), headers, call, true).onSuccess(text -> {
            if (hasNext && ajaxResponseShouldFallback(text)) {
                log.warn("蓝奏目录 ajax {} 不可用，改试下一域名", origin);
                postFolderAjaxAt(origins, index + 1, pageUrl, call, onBody, onFailure);
                return;
            }
            onBody.handle(text);
        }).onFailure(err -> {
            if (hasNext) {
                log.warn("蓝奏目录 ajax {} 请求失败: {}，改试下一域名", origin, err.getMessage());
                postFolderAjaxAt(origins, index + 1, pageUrl, call, onBody, onFailure);
                return;
            }
            onFailure.handle(err);
        });
    }

    private Future<String> postFolderAjaxUrl(String url, MultiMap headers, AjaxCall call, boolean legacyRetry) {
        return postFormWithArg1Retry(url, headers, call.toForm()).compose(text -> {
            String legacy = legacyRetry ? legacyFolderAjaxUrl(url) : null;
            if (legacy != null && ajaxResponseShouldFallback(text)) {
                log.debug("蓝奏目录 ajax {} 不可用，改试 {}", url, legacy);
                return postFolderAjaxUrl(legacy, headers, call, false);
            }
            return Future.succeededFuture(text);
        }).recover(err -> {
            String legacy = legacyRetry ? legacyFolderAjaxUrl(url) : null;
            if (legacy == null) {
                return Future.failedFuture(err);
            }
            return postFolderAjaxUrl(legacy, headers, call, false);
        });
    }

    /** ajaxfolder.php 请求地址换成同主机的 filemoreajax.php；不是 ajaxfolder 时返回 null。 */
    static String legacyFolderAjaxUrl(String url) {
        if (url == null || !url.contains("/ajaxfolder.php")) {
            return null;
        }
        return url.replace("/ajaxfolder.php", "/filemoreajax.php");
    }

    private void postAjaxAt(List<String> origins, int index, AjaxCall call, MultiMap headers,
                             Handler<String> onBody, Handler<Throwable> onFailure) {
        if (index >= origins.size()) {
            String msg = "蓝奏 ajax 全部域名均失败";
            if (onFailure != null) {
                onFailure.handle(new RuntimeException(msg));
            } else {
                fail(msg);
            }
            return;
        }
        String url = joinUrl(origins.get(index) + "/", call.path());
        boolean hasNext = index + 1 < origins.size();
        postFormWithArg1Retry(url, headers, call.toForm())
                .onSuccess(text -> {
                    if (hasNext && ajaxResponseShouldFallback(text)) {
                        log.warn("蓝奏 ajax {} 不可用，改试下一域名", url);
                        postAjaxAt(origins, index + 1, call, headers, onBody, onFailure);
                        return;
                    }
                    onBody.handle(text);
                })
                .onFailure(err -> {
                    if (hasNext) {
                        log.warn("蓝奏 ajax {} 请求失败: {}，改试下一域名", url, err.getMessage());
                        postAjaxAt(origins, index + 1, call, headers, onBody, onFailure);
                        return;
                    }
                    if (onFailure != null) {
                        onFailure.handle(err);
                    } else {
                        handleFail(url).handle(err);
                    }
                });
    }

    private void handleAjaxDownResponse(String text) {
        JsonObject urlJson = parseLzJson(text);
        if (urlJson == null) {
            String preview = text == null ? "空响应" : text.substring(0, Math.min(200, text.length()));
            fail("ajax 返回非JSON: " + preview);
            return;
        }
        Object infVal = urlJson.getValue("inf");
        String name = infVal instanceof CharSequence ? infVal.toString() : null;
        Integer zt = urlJson.getInteger("zt");
        if (zt == null || zt != 1) {
            fail(name != null ? name : String.valueOf(infVal));
            return;
        }
        if (name != null) {
            Object fi = shareLinkInfo.getOtherParam().get("fileInfo");
            if (fi instanceof FileInfo fileInfo) {
                fileInfo.setFileName(name);
            }
        }
        String dom = jsonString(urlJson, "dom");
        String token = jsonString(urlJson, "url");
        if (dom == null || token == null) {
            fail("ajax 未返回下载地址");
            return;
        }
        String downUrl = dom + "/file/" + token;
        followFileUrl(downUrl, false);
    }

    /**
     * 中间链：部分出口仍 302；多数（含机房 IP）固定出「验证并下载」页。
     * dmpdmp 等下载域仍会出 arg1 挑战（Windows UA 更常见），必须算 acw_sc__v2 再请求。
     * 必须等约 2s 后 POST /file/ajax.php el=2 拿 CDN 直链；立刻 POST 会 ?SignError。
     * 中间页不能当成功结果返回——用户侧裸打开永远是验证 HTML。
     */
    private void followFileUrl(String downUrl, boolean arg1Retried) {
        String host = hostOf(downUrl);
        String parent = registrableDomain(host);
        putSessionCookie("down_ip", "1", downUrl, parent != null ? parent : "lanrar.com");
        if (parent != null) {
            DefaultCookie parentCookie = new DefaultCookie("down_ip", "1");
            parentCookie.setDomain(parent);
            parentCookie.setPath("/");
            webClientSession.cookieStore().put(parentCookie);
        }

        String origin = originOf(downUrl, "https://developer2.lanrar.com");
        MultiMap h = lanrarPageHeaders(origin);
        webClientSession.getAbs(downUrl).timeout(DOWNLOAD_TIMEOUT).putHeaders(h).send()
                .onSuccess(res -> {
                    String location = firstHttpLocation(res);
                    if (isIosInstallRedirect(location)) {
                        log.warn("下载域按 iOS 在线安装跳转，忽略 plist: {}", location);
                    } else if (isDirectLink(location)) {
                        completeDownloadLink(location);
                        return;
                    }
                    String html = asText(res);
                    if (html != null && html.contains(ARG1_MARK)) {
                        if (!arg1Retried && applyArg1Cookie(html, downUrl)) {
                            followFileUrl(downUrl, true);
                            return;
                        }
                        fail("蓝奏下载域反爬校验失败，请稍后重试");
                        return;
                    }
                    if (html != null && html.contains("down_r") && html.contains("ajax.php")) {
                        postVerifyAjax(downUrl, origin, html, 0);
                        return;
                    }
                    log.warn("下载域未出验证页也未跳转 status={} host={}", res.statusCode(), host);
                    fail("蓝奏下载域未返回直链，请稍后重试");
                })
                .onFailure(t -> {
                    log.warn("下载域请求失败: {}", t.getMessage());
                    fail("蓝奏下载域请求失败: " + t.getMessage());
                });
    }

    private void postVerifyAjax(String downUrl, String origin, String html, int attempt) {
        Matcher file = P_VERIFY_FILE.matcher(html);
        Matcher sign = P_SIGN.matcher(html);
        if (!file.find() || !sign.find()) {
            fail("蓝奏验证页缺少 file/sign");
            return;
        }
        MultiMap form = MultiMap.caseInsensitiveMultiMap();
        form.add("file", file.group(1));
        form.add("el", "2");
        form.add("sign", sign.group(1));
        String ajaxUrl = origin + "/file/ajax.php";
        MultiMap h = lanrarAjaxHeaders(downUrl);
        h.set("Origin", origin);
        // 验证页 loading ~2s；过早 POST → zt=1 但 url=?SignError
        long delay = attempt == 0 ? 2200 : 2000;
        WebClientVertxInit.get().setTimer(delay, id ->
                webClientSession.postAbs(ajaxUrl).timeout(DOWNLOAD_TIMEOUT).putHeaders(h).sendForm(form)
                        .onSuccess(res -> {
                            JsonObject json = parseLzJson(asText(res));
                            String url = json == null ? null : jsonString(json, "url");
                            if (isDirectLink(url)) {
                                completeDownloadLink(url);
                                return;
                            }
                            log.warn("验证 ajax 未返回直链 attempt={} url={}", attempt, url);
                            if (attempt < 1) {
                                retryVerifyWithFreshPage(downUrl, origin, attempt);
                                return;
                            }
                            fail("蓝奏二次验证未返回直链");
                        })
                        .onFailure(t -> {
                            log.warn("验证 ajax 失败 attempt={}: {}", attempt, t.getMessage());
                            if (attempt < 1) {
                                retryVerifyWithFreshPage(downUrl, origin, attempt);
                                return;
                            }
                            fail("蓝奏二次验证请求失败: " + t.getMessage());
                        }));
    }

    /** SignError / 请求失败都要重新拉验证页换新 file/sign，复用旧 sign 必然再失败。 */
    private void retryVerifyWithFreshPage(String downUrl, String origin, int attempt) {
        webClientSession.getAbs(downUrl).timeout(DOWNLOAD_TIMEOUT).putHeaders(lanrarPageHeaders(origin)).send()
                .onSuccess(res -> {
                    String html = asText(res);
                    if (html != null && html.contains("down_r")) {
                        postVerifyAjax(downUrl, origin, html, attempt + 1);
                    } else {
                        fail("蓝奏二次验证失败");
                    }
                })
                .onFailure(t -> fail("蓝奏二次验证刷新失败: " + t.getMessage()));
    }

    private void completeDownloadLink(String location) {
        if (isIntermediateLanrar(location) || isIosInstallRedirect(location)) {
            fail("蓝奏未解析到 CDN 直链");
            return;
        }
        completeWithShareDate(location);
    }

    private static boolean isIntermediateLanrar(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String u = url.toLowerCase();
        return u.contains("lanrar.com/file/") || (u.contains("/file/?") && u.contains("lanrar"));
    }

    /** Mac/iOS UA 会把 ipa 当成「Safari 在线安装」，302 到 itms-services/plist，不是直链。 */
    private static boolean isIosInstallRedirect(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String u = url.toLowerCase();
        return u.startsWith("itms-services:") || u.startsWith("itms:")
                || u.contains(".plist")
                || u.contains("ipa.lanrar.com");
    }

    /** 最后一步 GET 用完整浏览器导航头，裸 curl / 无 UA 会固定落到验证页。 */
    private static MultiMap lanrarPageHeaders(String referer) {
        MultiMap h = MultiMap.caseInsensitiveMultiMap();
        h.addAll(PAGE_HEADERS);
        h.set("referer", referer);
        return h;
    }

    private static MultiMap lanrarAjaxHeaders(String referer) {
        MultiMap h = HeaderUtils.parseHeaders(VERIFY_AJAX_HEADERS);
        h.set("referer", referer);
        copyHeader(h, "User-Agent", "User-Agent");
        copyHeader(h, "Sec-CH-UA", "sec-ch-ua");
        copyHeader(h, "Sec-CH-UA-Mobile", "sec-ch-ua-mobile");
        copyHeader(h, "Sec-CH-UA-Platform", "sec-ch-ua-platform");
        return h;
    }

    private static void copyHeader(MultiMap target, String from, String to) {
        String v = PAGE_HEADERS.get(from);
        if (v != null && !v.isBlank()) {
            target.set(to, v);
        }
    }

    private static String firstHttpLocation(HttpResponse<?> res) {
        String loc = res.headers().get("Location");
        if (loc == null) {
            loc = res.headers().get("location");
        }
        return loc;
    }

    private static boolean isDirectLink(String url) {
        if (url == null || url.isBlank() || url.contains("SignError") || url.contains("/file/?")) {
            return false;
        }
        if (isIosInstallRedirect(url)) {
            return false;
        }
        return url.startsWith("http://") || url.startsWith("https://");
    }

    private void putSessionCookie(String name, String value, String url, String fallbackDomain) {
        DefaultCookie hostCookie = new DefaultCookie(name, value);
        hostCookie.setPath("/");
        hostCookie.setSecure(false);
        hostCookie.setHttpOnly(false);
        webClientSession.cookieStore().put(hostCookie);
        String host = null;
        try {
            host = new URL(url).getHost();
        } catch (Exception ignored) {}
        if (host == null || host.isBlank()) {
            host = fallbackDomain;
        }
        if (host != null && host.startsWith(".")) {
            host = host.substring(1);
        }
        if (host != null && !host.isBlank()) {
            DefaultCookie domainCookie = new DefaultCookie(name, value);
            domainCookie.setDomain(host);
            domainCookie.setPath("/");
            domainCookie.setSecure(false);
            domainCookie.setHttpOnly(false);
            webClientSession.cookieStore().put(domainCookie);
        }
    }

    private static String originOf(String url, String fallback) {
        try {
            URL u = new URL(url);
            return u.getProtocol() + "://" + u.getHost() + (u.getPort() == -1 ? "" : ":" + u.getPort());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String hostOf(String url) {
        try {
            return new URL(url).getHost();
        } catch (Exception e) {
            return null;
        }
    }

    /** u1305138.dmpdmp.com → dmpdmp.com；developer2.lanrar.com → lanrar.com */
    private static String registrableDomain(String host) {
        if (host == null || host.isBlank()) {
            return null;
        }
        int last = host.lastIndexOf('.');
        if (last <= 0) {
            return host;
        }
        int prev = host.lastIndexOf('.', last - 1);
        return prev >= 0 ? host.substring(prev + 1) : host;
    }

    private static String joinUrl(String base, String path) {
        if (path == null || path.isBlank()) {
            return base;
        }
        if (path.startsWith("http://") || path.startsWith("https://")) {
            return path;
        }
        if (base.endsWith("/") && path.startsWith("/")) {
            return base.substring(0, base.length() - 1) + path;
        }
        if (!base.endsWith("/") && !path.startsWith("/")) {
            return base + "/" + path;
        }
        return base + path;
    }

    private void completeWithShareDate(String downloadUrl) {
        // 分享时间 提取url中的时间戳格式：lanzoui.com/abc/abc/yyyy/mm/dd/
        Matcher matcher = P_URL_DATE.matcher(downloadUrl);
        if (matcher.find() && shareLinkInfo.getOtherParam().get("fileInfo") instanceof FileInfo fileInfo) {
            fileInfo.setCreateTime(matcher.group().replace("/", "-"));
        }
        complete(downloadUrl);
    }

    /** 目录分享页和 filemoreajax.php 都用移动端 UA。文件页仍走桌面 UA，才能拿到 iframe。 */
    private static MultiMap folderPageHeaders(String referer) {
        MultiMap headers = folderListHeaders(referer);
        headers.set("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
        headers.set("Accept-Encoding", "identity");
        return headers;
    }

    /** 目录列表 filemoreajax.php 用移动端 UA。 */
    private static MultiMap folderListHeaders(String referer) {
        MultiMap headers = MultiMap.caseInsensitiveMultiMap();
        headers.set("User-Agent", "Mozilla/5.0 (Linux; Android 6.0; Nexus 5 Build/MRA58N) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/111.0.0.0 Mobile Safari/537.36");
        headers.set("referer", referer);
        headers.set("sec-ch-ua-platform", "Android");
        headers.set("Accept-Language", "zh-CN,zh;q=0.8,zh-TW;q=0.7,zh-HK;q=0.5,en-US;q=0.3,en;q=0.2");
        headers.set("sec-ch-ua-mobile", "?1");
        return headers;
    }


    @Override
    public Future<List<FileInfo>> parseFileList() {
        Promise<List<FileInfo>> listPromise = Promise.promise();

        final String sUrl = resolveShareUrl();
        final String pwd = sharePassword();
        final int page;
        try {
            page = FolderPaging.pageOrFirst(shareLinkInfo);
        } catch (IllegalArgumentException e) {
            listPromise.fail(baseMsg() + e.getMessage());
            return listPromise.future();
        }

        LzFolderCursor cursor = page > 1
                ? LzFolderCursor.decode(FolderPaging.cursor(shareLinkInfo), shareLinkInfo.getShareKey(), page)
                : null;
        if (cursor == null) {
            if (page > LZ_MAX_WALK_PAGES) {
                listPromise.fail(baseMsg() + walkLimitMessage(page));
                return listPromise.future();
            }
            loadFolderPage(sUrl, pwd, page, listPromise);
            return listPromise.future();
        }
        if (cursor.webpage != null) {
            shareLinkInfo.getOtherParam().put("webpage", cursor.webpage);
        }
        AjaxCall call = new AjaxCall(cursor.path, cursor.formFor(pwd, page));
        postFolderPage(sUrl, call, page, 0, reply -> {
            if (reply.zt() == 1) {
                finishFolderPage(call, page, reply, listPromise);
            } else if (reply.zt() == 2) {
                finishEmptyFolderPage(page, listPromise);
            } else if (reply.zt() == LZ_ZT_REFRESH) {
                fallbackFromCursor(sUrl, pwd, page, reply.info(), listPromise);
            } else {
                listPromise.tryFail(baseMsg() + "蓝奏云目录第 " + page + " 页获取失败: " + reply.info());
            }
        }, err -> fallbackFromCursor(sUrl, pwd, page, err.getMessage(), listPromise));
        return listPromise.future();
    }

    /** 游标过期（令牌约 10 分钟）或被拒：页码不大时整段重翻，否则让调用方从第 1 页重新加载。 */
    private void fallbackFromCursor(String sUrl, String pwd, int page, String reason,
                                    Promise<List<FileInfo>> listPromise) {
        log.debug("蓝奏目录游标不可用 page={} reason={}", page, reason);
        if (page > LZ_MAX_WALK_PAGES) {
            listPromise.tryFail(baseMsg() + "蓝奏云目录分页游标已失效（" + reason + "），请从第 1 页重新加载");
            return;
        }
        loadFolderPage(sUrl, pwd, page, listPromise);
    }

    private static String walkLimitMessage(int page) {
        return "蓝奏云目录需按顺序翻页：第 " + page + " 页请带上一页返回的 nextCursor 请求"
                + "（无游标最多直接取到第 " + LZ_MAX_WALK_PAGES + " 页）";
    }

    private void loadFolderPage(String sUrl, String pwd, int page, Promise<List<FileInfo>> listPromise) {
        // 目录页用移动端 UA。桌面 Chrome 访问旧目录（如 /b66477）常返回空白风控页，
        // 页面里没有 filemoreajax，随后会被误报成「获取失败1，可能分享已失效」。
        getWithArg1Retry(sUrl, folderPageHeaders(sUrl))
                .onSuccess(html -> handleFileListParse(html, pwd, sUrl, page, listPromise))
                .onFailure(listPromise::fail);
    }

    private void handleFileListParse(String html, String pwd, String sUrl, int page,
                                     Promise<List<FileInfo>> listPromise) {
        if (!isLzFolderShare(sUrl, html)) {
            listPromise.fail(baseMsg() + "该链接为蓝奏云文件分享，请使用文件解析接口");
            return;
        }
        if (isAccessRiskPage(html)) {
            listPromise.fail(baseMsg() + "蓝奏云返回了访问风控页，不能据此判断分享已失效，请稍后重试");
            return;
        }
        try {
            String webpage = extractWebpage(sUrl, html);
            if (webpage != null) {
                shareLinkInfo.getOtherParam().put("webpage", webpage);
            }
            AjaxCall call = extractFolderAjax(html, pwd);
            if (call == null) {
                call = folderAjaxFromJs(html, pwd);
            }
            log.debug("解析参数: {}", call.form());

            walkFolderPages(sUrl, call, 1, page, listPromise);
        } catch (ScriptException | NoSuchMethodException | RuntimeException e) {
            listPromise.fail(e);
        }
    }

    /**
     * 同一组 t/k 从第 {@code pg} 页顺序翻到 {@code target} 页。新令牌不能跳页，
     * 两次请求间隔不足约 1.5 秒会返回 zt=4，所以逐页间隔 {@link #LZ_PAGE_INTERVAL_MS}；
     * 次数受 {@link #LZ_MAX_WALK_PAGES} 限制。
     */
    private void walkFolderPages(String sUrl, AjaxCall call, int pg, int target,
                                 Promise<List<FileInfo>> listPromise) {
        postFolderPage(sUrl, call, pg, 0, reply -> {
            if (reply.zt() == 1) {
                if (pg == target) {
                    finishFolderPage(call, target, reply, listPromise);
                } else if (reply.rawCount() < LZ_FOLDER_PAGE_SIZE) {
                    finishEmptyFolderPage(target, listPromise);
                } else {
                    WebClientVertxInit.get().setTimer(LZ_PAGE_INTERVAL_MS,
                            id -> walkFolderPages(sUrl, call, pg + 1, target, listPromise));
                }
                return;
            }
            if (target == 1) {
                listPromise.tryFail(baseMsg() + reply.info());
            } else if (reply.zt() == 2) {
                finishEmptyFolderPage(target, listPromise);
            } else {
                listPromise.tryFail(baseMsg() + "蓝奏云目录第 " + pg + " 页获取失败: " + reply.info()
                        + "；未取到第 " + target + " 页，目录列表不完整，请稍后重试");
            }
        }, listPromise::tryFail);
    }

    /** 取一页；zt=4（请求过快）时同一令牌等一会儿重试，最多 {@link #LZ_REFRESH_RETRIES} 次。 */
    private void postFolderPage(String sUrl, AjaxCall call, int pg, int attempt,
                                Handler<FolderReply> onReply, Handler<Throwable> onFailure) {
        call.form().put("pg", String.valueOf(pg));
        postFolderAjaxWithFallback(sUrl, call, body -> {
            FolderReply reply = FolderReply.parse(body);
            if (reply == null) {
                onFailure.handle(new RuntimeException(baseMsg() + "目录列表返回非JSON"));
                return;
            }
            if (reply.zt() == LZ_ZT_REFRESH && attempt < LZ_REFRESH_RETRIES) {
                long delay = LZ_REFRESH_RETRY_DELAYS_MS[attempt];
                log.debug("蓝奏目录第 {} 页返回 {}，{}ms 后重试", pg, reply.info(), delay);
                WebClientVertxInit.get().setTimer(delay,
                        id -> postFolderPage(sUrl, call, pg, attempt + 1, onReply, onFailure));
                return;
            }
            onReply.handle(reply);
        }, onFailure);
    }

    private void finishEmptyFolderPage(int page, Promise<List<FileInfo>> listPromise) {
        FolderPaging.pageInfo(shareLinkInfo, page, LZ_FOLDER_PAGE_SIZE, false, null, null, null);
        listPromise.tryComplete(new ArrayList<>());
    }

    private void finishFolderPage(AjaxCall call, int page, FolderReply reply, Promise<List<FileInfo>> listPromise) {
        try {
            List<FileInfo> list = toFolderFileInfos(reply.items());
            boolean hasMore = reply.rawCount() >= LZ_FOLDER_PAGE_SIZE;
            String next = hasMore
                    ? LzFolderCursor.encode(shareLinkInfo.getShareKey(), call.path(), call.form(), page + 1,
                    currentWebpage())
                    : null;
            FolderPaging.pageInfo(shareLinkInfo, page, LZ_FOLDER_PAGE_SIZE, hasMore, null, null, next);
            listPromise.tryComplete(list);
        } catch (Exception e) {
            listPromise.tryFail(e);
        }
    }

    /** filemoreajax.php 单页响应；text 不是数组时 items 为空。 */
    record FolderReply(int zt, String info, List<JsonObject> items, int rawCount) {
        static FolderReply parse(String body) {
            JsonObject json = parseLzJson(body);
            if (json == null) {
                return null;
            }
            Integer zt = jsonInt(json, "zt");
            Object info = json.getValue("info");
            List<JsonObject> items = new ArrayList<>();
            Object text = json.getValue("text");
            if (text instanceof JsonArray arr) {
                for (Object o : arr) {
                    if (o instanceof JsonObject item) {
                        items.add(item);
                    }
                }
            }
            return new FolderReply(zt == null ? -1 : zt, info == null ? null : String.valueOf(info),
                    items, items.size());
        }
    }

    /** 正则匹配不到 filemoreajax 块时，回退到执行页面 JS 取参数。 */
    private AjaxCall folderAjaxFromJs(String html, String pwd) throws ScriptException, NoSuchMethodException {
        String jsText = getJsByPwd(pwd, html, "var urls =window.location.href");
        ScriptObjectMirror mirror = JsExecUtils.executeDynamicJs(jsText, "file");
        Map<String, Object> raw = CastUtil.cast(mirror.get("data"));
        Map<String, String> form = new LinkedHashMap<>();
        raw.forEach((k, v) -> form.put(k, String.valueOf(v)));
        Matcher url = P_FILEMORE.matcher(html);
        if (url.find()) {
            return folderAjaxCall(url.group(1), form);
        }
        return new AjaxCall("/filemoreajax.php?file=" + form.get("fid"), form);
    }

    static String folderAjaxAbsoluteUrl(String html, String pwd) {
        AjaxCall call = extractFolderAjax(html, pwd);
        return call == null ? null : call.absoluteUrl();
    }

    /**
     * 目录列表 POST 主机顺序。页面写出跨站绝对地址（ajaxfolder.php）时先打该主机；
     * 游标续页只有相对路径，路径是 ajaxfolder.php 时先打 {@link #FOLDER_APIFILE_ORIGIN}。
     * 之后仍按 {@link #ajaxOrigins} 回退到分享页源站和备用域名。
     */
    static List<String> folderAjaxOrigins(String pageUrl, String path, String absoluteUrl) {
        List<String> origins = new ArrayList<>();
        addAjaxOrigin(origins, originFromAjaxTarget(absoluteUrl));
        if ((path != null && path.contains("ajaxfolder.php"))
                || (absoluteUrl != null && absoluteUrl.contains("ajaxfolder.php"))) {
            addAjaxOrigin(origins, FOLDER_APIFILE_ORIGIN);
        }
        for (String origin : ajaxOrigins(pageUrl)) {
            addAjaxOrigin(origins, origin);
        }
        return origins;
    }

    /** 目录列表请求头：保留移动端 UA，跨站主机补 Origin 与 Sec-Fetch-Site: cross-site。 */
    static MultiMap folderAjaxHeaders(String pageUrl, String ajaxOrigin) {
        MultiMap headers = folderListHeaders(pageUrl);
        String pageOrigin = normalizeOrigin(originOf(pageUrl, ""));
        if (!pageOrigin.isEmpty()) {
            headers.set("origin", pageOrigin);
        }
        String target = ajaxOrigin == null ? "" : normalizeOrigin(ajaxOrigin);
        if (!target.isEmpty() && !pageOrigin.isEmpty() && !target.equalsIgnoreCase(pageOrigin)) {
            headers.set("Sec-Fetch-Site", "cross-site");
        } else {
            headers.set("Sec-Fetch-Site", "same-origin");
        }
        return headers;
    }

    private boolean isLzFolderShare(String sUrl, String html) {
        return isLzFolderUrl(sUrl)
                || isLzFolderUrl(shareLinkInfo.getShareUrl())
                || isLzFolderUrl(shareLinkInfo.getShareKey())
                || isLzFolderHtml(html);
    }

    /** 目录：shareKey 以 b 开头（/b710887、/b0xxx），或 /s/ 自定义目录。没有 /b/ 这种路径。 */
    static boolean isLzFolderUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String path = lzSharePath(url);
        if (path.isEmpty()) {
            return false;
        }
        if (path.startsWith("s/")) {
            return true;
        }
        // 单段路径才是分享 key；/tp/xxx 是手机端文件页
        if (path.indexOf('/') >= 0) {
            return false;
        }
        return path.charAt(0) == 'b' || path.charAt(0) == 'B';
    }

    /**
     * 桌面 UA 下的空白提示页：有 off1，隐藏块里是 folder 编号和访问 IP，没有取消分享文案，
     * 也没有目录参数。这是访问风控，不是分享失效。
     */
    static boolean isAccessRiskPage(String html) {
        if (html == null || html.isBlank()) {
            return false;
        }
        if (html.contains("filemoreajax") || html.contains("ajaxfolder.php") || html.contains(ARG1_MARK)
                || html.contains("id=\"infos\"") || html.contains("id='infos'")) {
            return false;
        }
        if (!html.contains("off1")) {
            return false;
        }
        if (html.contains("取消分享") || html.contains("不存在") || html.contains("地址错误")) {
            return false;
        }
        return html.contains("folder") && P_RISK_IP.matcher(html).find();
    }

    private static boolean isLzFolderHtml(String html) {
        if (html == null || html.isBlank()) {
            return false;
        }
        return html.contains("filemoreajax") || html.contains("id=\"infos\"") || html.contains("id='infos'");
    }

    private static String lzSharePath(String url) {
        String u = url.trim();
        int q = u.indexOf('?');
        if (q >= 0) {
            u = u.substring(0, q);
        }
        int hash = u.indexOf('#');
        if (hash >= 0) {
            u = u.substring(0, hash);
        }
        int schemeEnd = u.indexOf("://");
        if (schemeEnd >= 0) {
            int pathStart = u.indexOf('/', schemeEnd + 3);
            if (pathStart < 0) {
                return "";
            }
            u = u.substring(pathStart + 1);
        } else if (u.indexOf('/') >= 0 && u.indexOf('.') >= 0 && u.indexOf('.') < u.indexOf('/')) {
            u = u.substring(u.indexOf('/') + 1);
        }
        while (u.startsWith("/")) {
            u = u.substring(1);
        }
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    /**
     * 目录页 JS 不渲染 id 为 -1 的占位项（如「***.apk」），这里同样跳过；它仍计入每页 50 条。
     * 同一页里重复的 id 只保留第一条。
     */
    private List<FileInfo> toFolderFileInfos(List<JsonObject> items) {
        List<FileInfo> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonObject fileJson : items) {
            /*
            {
              "icon": "apk",
              "t": 0,
              "id": "iULV2n4361c",
              "name_all": "xx.apk",
              "size": "49.8 M",
              "time": "2021-03-19",
              "duan": "in4361",
              "p_ico": 0
            }
             */
            String id = fileJson.getString("id");
            if (id == null || id.isBlank() || LZ_PLACEHOLDER_ID.equals(id) || !seen.add(id)) {
                continue;
            }
            FileInfo fileInfo = new FileInfo();
            String size = fileJson.getString("size");
            Long sizeNum = FileSizeConverter.convertToBytes(size);
            String panType = shareLinkInfo.getType();
            String fileName = fileJson.getString("name_all");
            // 构建 base64 参数，用于 /v2/redirectUrl 接口
            JsonObject paramJson = new JsonObject()
                    .put("id", id)
                    .put("fileName", fileName)
                    .put("shareKey", shareLinkInfo.getShareKey());
            String webpage = currentWebpage();
            if (webpage != null) {
                paramJson.put("webpage", webpage);
            }
            String param = CommonUtils.urlBase64Encode(paramJson.encode());
            fileInfo.setFileName(fileName)
                    .setFileId(id)
                    .setCreateTime(fileJson.getString("time"))
                    .setFileType(fileJson.getString("icon"))
                    .setSizeStr(fileJson.getString("size"))
                    .setSize(sizeNum)
                    .setPanType(panType)
                    .setParserUrl(String.format("%s/v2/redirectUrl/%s/%s", getDomainName(), panType, param))
                    .setPreviewUrl(String.format("%s/v2/view/%s/%s", getDomainName(),
                            shareLinkInfo.getType(), id));
            log.debug("文件信息: {}", fileInfo);
            list.add(fileInfo);
        }
        return list;
    }

    @Override
    public Future<String> parseById() {
        JsonObject paramJson = (JsonObject) shareLinkInfo.getOtherParam().get("paramJson");
        String id = paramJson.getString("id");
        if (id == null || id.isBlank()) {
            fail("缺少文件ID");
            return promise.future();
        }
        // getFileDownInfo 用 shareKey="-" 占位；目录内文件要按文件ID打开，并带上 webpage
        String webpage = paramJson.getString("webpage");
        if (webpage == null || webpage.isBlank()) {
            webpage = extractWebpage(shareLinkInfo.getShareUrl(), null);
        }
        String fileUrl = sharePageHostBase(shareLinkInfo.getShareUrl(), shareLinkInfo.getStandardUrl()) + id;
        if (webpage != null && !webpage.isBlank()) {
            fileUrl = fileUrl + "?webpage=" + webpage;
        }
        shareLinkInfo.setShareKey(id);
        shareLinkInfo.setShareUrl(fileUrl);
        shareLinkInfo.setStandardUrl(fileUrl);
        return parse();
    }

    private String currentWebpage() {
        Object cached = shareLinkInfo.getOtherParam().get("webpage");
        if (cached instanceof String s && !s.isBlank()) {
            return s;
        }
        return extractWebpage(shareLinkInfo.getShareUrl(), null);
    }

    private static String extractWebpage(String url, String html) {
        if (url != null) {
            Matcher m = P_WEBPAGE.matcher(url);
            if (m.find()) {
                return m.group(1);
            }
        }
        if (html != null) {
            Matcher m = P_WEBPAGE.matcher(html);
            if (m.find()) {
                return m.group(1);
            }
        }
        return null;
    }

    void setFileInfo(String html, ShareLinkInfo shareLinkInfo) {
        FileInfo fileInfo = new FileInfo();
        shareLinkInfo.getOtherParam().put("fileInfo", fileInfo);
        try {
            String sizeStr = CommonUtils.extract(html, P_FI_SIZE);
            fileInfo.setFileName(CommonUtils.extract(html, P_FI_NAME))
                    .setCreateBy(CommonUtils.extract(html, P_FI_AUTHOR))
                    .setPanType(shareLinkInfo.getType())
                    .setDescription(CommonUtils.extract(html, P_FI_DESC))
                    .setFileType("file")
                    .setFileId(CommonUtils.extract(html, P_FI_ID))
                    .setCreateTime(CommonUtils.extract(html, P_FI_TIME));
            if (sizeStr != null && !sizeStr.isBlank()) {
                long bytes = FileSizeConverter.convertToBytes(sizeStr);
                fileInfo.setSize(bytes).setSizeStr(FileSizeConverter.convertToReadableSize(bytes));
            }
        } catch (Exception e) {
            log.warn("文件信息解析异常", e);
        }
    }
}
