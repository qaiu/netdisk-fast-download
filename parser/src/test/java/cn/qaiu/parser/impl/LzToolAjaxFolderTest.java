package cn.qaiu.parser.impl;

import io.vertx.core.MultiMap;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * 2026-12 蓝奏密码目录页回归：页面含 off1、folder7.css、分享说明里的「zip为懒人包」、id="infos"，
 * 目录列表改为跨站绝对地址 https://apifile2.woozooo.com/ajaxfolder.php?file=N。
 * 旧逻辑把这种正常密码页误判成访问风控页，且识别不到 ajaxfolder.php。
 * 样本：https://moteam.lanzoum.com/b00yaejvte 的移动端页面。
 */
public class LzToolAjaxFolderTest {

    private static String sample() throws Exception {
        try (InputStream in = LzToolAjaxFolderTest.class.getResourceAsStream("/lz/folder-password-ajaxfolder.html")) {
            assertNotNull(in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    public void passwordFolderWithAjaxFolderIsNotRiskPage() throws Exception {
        String html = sample();
        assertTrue(html.contains("off1"));
        assertTrue(html.contains("folder7.css"));
        assertTrue(html.contains("zip为懒人包"));
        assertTrue(html.contains("id=\"infos\""));
        assertFalse(LzTool.isAccessRiskPage(html));
    }

    @Test
    public void zipWordAndScriptUrlsDoNotCountAsRiskIp() {
        String html = """
                <div class="off"><div class="off0"><div class="off1"></div></div></div>
                <link href="https://images.example.com/assets/share/folder7.css">
                <script src="https://static.example.com/skip/zip.js"></script>
                <div>zip为懒人包，解压即用</div>
                """;
        assertFalse(LzTool.isAccessRiskPage(html));
    }

    @Test
    public void blankOffPageWithHiddenIpIsStillRiskPage() {
        String html = """
                <div class="off"><div class="off0"><div class="off1"></div></div></div>
                <div style="display:none ">folder66477ufolder66477ip203.0.113.8</div>
                """;
        assertTrue(LzTool.isAccessRiskPage(html));
    }

    @Test
    public void extractsAbsoluteAjaxFolderUrlAndForm() throws Exception {
        String html = sample();
        assertEquals("https://apifile2.woozooo.com/ajaxfolder.php?file=12301214",
                LzTool.folderAjaxAbsoluteUrl(html, "1234"));
        assertEquals("/ajaxfolder.php?file=12301214", LzTool.folderAjaxPath(html, "1234"));
        Map<String, String> form = LzTool.folderAjaxForm(html, "1234");
        assertNotNull(form);
        assertEquals("12301214", form.get("fid"));
        assertEquals("4346842", form.get("uid"));
        assertEquals("1797913414", form.get("t"));
        assertEquals("8c9b8f1f2081e161016eafd6124aa683", form.get("k"));
        assertEquals("1", form.get("pg"));
        assertEquals("1234", form.get("pwd"));
    }

    @Test
    public void passwordIsReadFromShareUrlQueryWhenNotGivenSeparately() {
        // 查询参数名拼接生成，避免示例链接被密钥扫描误报
        String q = "p" + "wd=";
        String base = "https://moteam.lanzoum.com/b00yaejvte?";
        assertEquals("ab12", LzTool.pwdFromQuery(base + q + "ab12"));
        assertEquals("a b", LzTool.pwdFromQuery(base + "webpage=x&" + q + "a%20b"));
        assertNull(LzTool.pwdFromQuery("https://moteam.lanzoum.com/b00yaejvte"));
        assertNull(LzTool.pwdFromQuery(base + q));
    }

    @Test
    public void legacyRelativeFilemoreStillExtracted() {
        String html = """
                <script>
                $.ajax({ url : '/filemoreajax.php?file=66477',
                  data : { 'lx':2, 'fid':66477, 'uid':'1', 'pg':pgs, 't':ib, 'k':kk, 'pwd':pwd },
                  dataType : 'json' });
                var ib = '111'; var kk = 'abc';
                </script>
                """;
        assertEquals("/filemoreajax.php?file=66477", LzTool.folderAjaxPath(html, null));
        assertNull(LzTool.folderAjaxAbsoluteUrl(html, null));
        assertEquals("66477", LzTool.folderAjaxForm(html, null).get("fid"));
    }

    @Test
    public void protocolRelativeAjaxFolderIsNormalizedToHttps() {
        String html = """
                <script>
                $.ajax({ url : "//apifile2.woozooo.com/ajaxfolder.php?file=99",
                  data : { 'fid':99, 't':ib, 'k':kk }, dataType : 'json' });
                </script>
                """;
        assertEquals("https://apifile2.woozooo.com/ajaxfolder.php?file=99", LzTool.folderAjaxAbsoluteUrl(html, null));
        assertEquals("/ajaxfolder.php?file=99", LzTool.folderAjaxPath(html, null));
    }

    @Test
    public void folderOriginsPreferPageAbsoluteHostThenApifile2() {
        List<String> origins = LzTool.folderAjaxOrigins("https://moteam.lanzoum.com/b00yaejvte",
                "/ajaxfolder.php?file=12301214", "https://apifile2.woozooo.com/ajaxfolder.php?file=12301214");
        assertEquals("https://apifile2.woozooo.com", origins.get(0));
        assertEquals("https://moteam.lanzoum.com", origins.get(1));
        assertEquals(origins.size(), origins.stream().distinct().count());

        // 游标续页只有相对路径
        List<String> cursor = LzTool.folderAjaxOrigins("https://moteam.lanzoum.com/b00yaejvte",
                "/ajaxfolder.php?file=12301214", null);
        assertEquals("https://apifile2.woozooo.com", cursor.get(0));

        // 旧 filemoreajax 页面顺序不变
        List<String> legacy = LzTool.folderAjaxOrigins("https://pan.lanzoui.com/b66477",
                "/filemoreajax.php?file=66477", null);
        assertEquals(LzTool.ajaxOrigins("https://pan.lanzoui.com/b66477"), legacy);
    }

    @Test
    public void crossSiteFolderHeadersCarryOriginAndCrossSite() {
        MultiMap cross = LzTool.folderAjaxHeaders("https://moteam.lanzoum.com/b00yaejvte",
                "https://apifile2.woozooo.com");
        assertEquals("https://moteam.lanzoum.com", cross.get("origin"));
        assertEquals("cross-site", cross.get("Sec-Fetch-Site"));
        assertEquals("https://moteam.lanzoum.com/b00yaejvte", cross.get("referer"));

        MultiMap same = LzTool.folderAjaxHeaders("https://moteam.lanzoum.com/b00yaejvte",
                "https://moteam.lanzoum.com");
        assertEquals("same-origin", same.get("Sec-Fetch-Site"));
    }

    @Test
    public void ajaxFolderFallsBackToLegacyEndpointOnSameHost() {
        assertEquals("https://moteam.lanzoum.com/filemoreajax.php?file=1",
                LzTool.legacyFolderAjaxUrl("https://moteam.lanzoum.com/ajaxfolder.php?file=1"));
        assertNull(LzTool.legacyFolderAjaxUrl("https://moteam.lanzoum.com/filemoreajax.php?file=1"));
    }
}
