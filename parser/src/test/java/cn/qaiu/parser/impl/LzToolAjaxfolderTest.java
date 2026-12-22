package cn.qaiu.parser.impl;

import cn.qaiu.WebClientVertxInit;
import cn.qaiu.entity.FileInfo;
import cn.qaiu.entity.ShareLinkInfo;
import io.vertx.core.MultiMap;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

/**
 * 新版蓝奏目录页离线回归：分享页给出跨站 {@code ajaxfolder.php} 绝对地址和 {@code puid}。
 * 页面 HTML 取自 moteam.lanzoum.com/b00yaejvte 的真实密码目录页。
 */
public class LzToolAjaxfolderTest {

    private static final String SHARE_KEY = "b00yaejvte";
    private static final String PUID = "UmYCZg1kBGYJZ1Q2AmQCLgdsDjwEYgI3UG5WYVY4AzcFMFMxXCwDZQJkAGQKaFxtA28FMFY_a";
    private static final String RATE_LIMITED = "{\"zt\":4,\"info\":\"请刷新，重试0\",\"text\":0}";

    private Vertx vertx;
    private HttpServer pageServer;
    private HttpServer ajaxServer;
    private final List<MultiMap> ajaxForms = new CopyOnWriteArrayList<>();
    private final List<String> ajaxUris = new CopyOnWriteArrayList<>();
    private final AtomicInteger ajaxCalls = new AtomicInteger();
    private volatile boolean rateLimitFirst;

    @Before
    public void setup() throws Exception {
        vertx = Vertx.vertx();
        WebClientVertxInit.init(vertx);
        ajaxServer = vertx.createHttpServer().requestHandler(req -> {
            if (req.path().equals("/ajaxfolder.php")) {
                req.setExpectMultipart(true);
                req.endHandler(v -> {
                    ajaxUris.add(req.uri());
                    ajaxForms.add(MultiMap.caseInsensitiveMultiMap().addAll(req.formAttributes()));
                    int n = ajaxCalls.incrementAndGet();
                    String body = rateLimitFirst && n == 1 ? RATE_LIMITED : sevenFiles();
                    req.response().putHeader("Content-Type", "text/json; charset=utf-8").end(body);
                });
            } else {
                req.response().setStatusCode(404).end();
            }
        }).listen(0, "127.0.0.1").toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);

        pageServer = vertx.createHttpServer().requestHandler(req -> {
            if ("GET".equals(req.method().name()) && req.path().equals("/" + SHARE_KEY)) {
                req.response().putHeader("Content-Type", "text/html; charset=utf-8")
                        .end(folderHtml());
            } else {
                req.response().setStatusCode(404).end();
            }
        }).listen(0, "127.0.0.1").toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
    }

    @After
    public void cleanup() throws Exception {
        pageServer.close().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
        ajaxServer.close().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
        vertx.close().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
    }

    @Test
    public void passwordFolderPostsAjaxfolderWithPuidAndListsFiles() throws Exception {
        List<FileInfo> list = list(info());
        assertEquals(7, list.size());
        assertEquals("iAAA001", list.get(0).getFileId());
        assertEquals(1, ajaxForms.size());
        MultiMap form = ajaxForms.get(0);
        assertEquals("/ajaxfolder.php?file=12301214", ajaxUris.get(0));
        assertEquals("12301214", form.get("fid"));
        assertEquals("4346842", form.get("uid"));
        assertEquals(PUID, form.get("puid"));
        assertEquals("1797913155", form.get("t"));
        assertEquals("f87169ad52374eba3e77e1eaf72b84d7", form.get("k"));
        assertEquals("2", form.get("lx"));
        assertEquals("1234", form.get("pwd"));
        assertEquals("1", form.get("pg"));
    }

    @Test
    public void zt4RefreshIsRetriedOnNewFolderEndpoint() throws Exception {
        rateLimitFirst = true;
        List<FileInfo> list = list(info());
        assertEquals(7, list.size());
        assertEquals(2, ajaxCalls.get());
        assertFalse(list.isEmpty());
    }

    private List<FileInfo> list(ShareLinkInfo info) throws Exception {
        return new LzTool(info).parseFileList().toCompletionStage().toCompletableFuture().get(30, TimeUnit.SECONDS);
    }

    private ShareLinkInfo info() {
        String url = "http://127.0.0.1:" + pageServer.actualPort() + "/" + SHARE_KEY;
        ShareLinkInfo info = ShareLinkInfo.newBuilder().type("lz").panName("蓝奏云").shareKey(SHARE_KEY)
                .shareUrl(url).standardUrl(url).sharePassword("1234").build();
        info.getOtherParam().put("domainName", "http://nfd.test");
        return info;
    }

    private String folderHtml() {
        try (InputStream in = getClass().getResourceAsStream("/lz/moteam-folder-password.html")) {
            assertNotNull(in);
            String html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            String ajax = "http://127.0.0.1:" + ajaxServer.actualPort() + "/ajaxfolder.php?file=12301214";
            return html.replace("https://apifile2.woozooo.com/ajaxfolder.php?file=12301214", ajax);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String sevenFiles() {
        JsonArray text = new JsonArray();
        for (int i = 1; i <= 7; i++) {
            String id = "iAAA00" + i;
            text.add(new JsonObject().put("icon", "apk").put("t", 0).put("id", id)
                    .put("name_all", id + ".apk").put("size", "1.0 M").put("time", "2026-12-01"));
        }
        return new JsonObject().put("zt", 1).put("info", "sucess").put("text", text).encode();
    }
}
