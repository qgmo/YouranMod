package moe.qingu.youran.server.net.rumen;

import moe.qingu.youran.api.network.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 教程站 rumen.yr：资源都在、每一页是合格的 XHTML 且在家具电脑浏览器的上限之内（64 KiB、2000 个元素、64 层）、站内链接都通、
 * 实例与清单 examples.sha256 对得上（清单与 079 服务仓库测试数据里的那份逐字一样，那边在模拟机上跑过每个实例）。
 */
class RumenSiteTest {
    static final Path RESOURCES = Paths.get("src/main/resources/assets/youranmod/rumen");

    final RumenSite site;

    RumenSiteTest() throws IOException {
        site = RumenSite.load();
    }

    static String body(HttpResponse r) {
        return new String(r.body, StandardCharsets.UTF_8);
    }

    @Test
    void everyPageIsWellFormedAndSmallEnough() throws Exception {
        assertEquals(site.pages.size(), site.rendered.size());
        assertTrue(site.pages.size() >= 40, "篇数 " + site.pages.size());
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        DocumentBuilder b = f.newDocumentBuilder();
        for (Map.Entry<String, byte[]> e : site.rendered.entrySet()) {
            byte[] page = e.getValue();
            assertTrue(page.length < 64 * 1024, e.getKey() + "：" + page.length + " 字节");
            Document d = b.parse(new ByteArrayInputStream(page));
            int[] count = new int[1];
            int depth = depth(d.getDocumentElement(), count);
            assertTrue(count[0] < 2000, e.getKey() + "：" + count[0] + " 个元素");
            assertTrue(depth < 64, e.getKey() + "：" + depth + " 层");
            String s = new String(page, StandardCharsets.UTF_8);
            assertFalse(s.contains("{{"), e.getKey() + "：还有没换掉的 {{…}}");
            assertFalse(s.contains("<script") || s.contains("<form") || s.contains("<input"), e.getKey() + "：只读的静态页不要脚本和表单");
        }
    }

    private static int depth(Element e, int[] count) {
        count[0]++;
        int max = 0;
        for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (c instanceof Element) {
                max = Math.max(max, depth((Element) c, count));
            }
        }
        return max + 1;
    }

    @Test
    void internalLinksResolve() {
        Pattern href = Pattern.compile("href=\"([^\"]*)\"");
        for (Map.Entry<String, byte[]> e : site.rendered.entrySet()) {
            Matcher m = href.matcher(new String(e.getValue(), StandardCharsets.UTF_8));
            while (m.find()) {
                String link = m.group(1);
                assertTrue(link.startsWith("/"), e.getKey() + "：只有站内链接（" + link + "）");
                assertEquals(200, site.respond("GET", link).status, e.getKey() + " 里的链接 " + link + " 打不开");
            }
        }
    }

    @Test
    void servesPages() {
        HttpResponse home = site.respond("GET", "/");
        assertEquals(200, home.status);
        assertEquals("application/xhtml+xml; charset=utf-8", home.headers.get("Content-Type"));
        assertTrue(body(home).contains("<title>入门教程 - rumen.yr</title>"));
        assertEquals(200, site.respond("HEAD", "/pc/dos").status);
        assertEquals(body(site.respond("GET", "/pc/")), body(site.respond("GET", "/pc")));
        assertEquals(body(site.respond("GET", "/pc/dos")), body(site.respond("GET", "/pc/dos.html")));
        assertEquals(body(site.respond("GET", "/pc/")), body(site.respond("GET", "/pc/index.html")));
        HttpResponse missing = site.respond("GET", "/nothing");
        assertEquals(404, missing.status);
        assertTrue(body(missing).contains("没有这一页"));
        assertEquals(405, site.respond("POST", "/").status);
    }

    @Test
    void navigationAndExamples() {
        String gw = body(site.respond("GET", "/gwbasic/first"));
        assertTrue(gw.contains("<li class=\"on\">第一个程序</li>"), "左边这一章的目录，标出这一篇");
        assertTrue(gw.contains("上一篇：<a href=\"/gwbasic/\">GW-BASIC 简介</a>"));
        assertTrue(gw.contains("下一篇：<a href=\"/gwbasic/vars\">变量与运算</a>"));
        assertTrue(gw.contains("<div class=\"ex\"><div class=\"bh\">实例：HELLO.BAS</div><pre>10 PRINT &quot;Hello, world!&quot;"), "实例转义后放进 pre");
        assertTrue(gw.contains("<div class=\"out\"><div class=\"bh\">运行结果</div><pre>Hello, world!\n1 + 2 = 3</pre></div>"));
        String home = body(site.respond("GET", "/"));
        assertFalse(home.contains("id=\"side\""), "首页没有左边的目录");
        assertTrue(home.contains("<div id=\"main\" class=\"wide\">"));
    }

    @Test
    void badDirectiveOrMissingExampleIsRejected() {
        RumenSite.Source base = name -> {
            Path p = RESOURCES.resolve(name);
            return Files.exists(p) ? Files.readAllBytes(p) : null;
        };
        assertThrows(IOException.class, () -> RumenSite.load(name -> name.equals("pages/index.html")
                ? "<p>{{code nothere/X.BAS}}</p>".getBytes(StandardCharsets.UTF_8) : base.read(name)));
        assertThrows(IOException.class, () -> RumenSite.load(name -> name.equals("pages/index.html")
                ? "<p>{{cod pc/boot.out}}</p>".getBytes(StandardCharsets.UTF_8) : base.read(name)));
        assertThrows(IOException.class, () -> RumenSite.load(name -> name.equals("pages/pc/dos.html") ? null : base.read(name)));
    }

    /**
     * 实例与清单一样，清单里的每个实例都有页面用到。清单（examples.sha256）与 079 服务仓库的 scp079/tutorial/testdata/examples.sha256
     * 逐字一样：那边在模拟机上跑过每个实例。改实例的办法见那边 scp079/tutorial/manifest_test.go 的说明（两边的 examples 目录与清单一起换）。
     */
    @Test
    void examplesMatchManifest() throws Exception {
        Path dir = RESOURCES.resolve("examples");
        List<String> files;
        try (Stream<Path> s = Files.walk(dir)) {
            files = s.filter(Files::isRegularFile).map(p -> dir.relativize(p).toString().replace('\\', '/')).collect(Collectors.toList());
        }
        Collections.sort(files);
        StringBuilder got = new StringBuilder();
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        for (String f : files) {
            byte[] h = sha.digest(Files.readAllBytes(dir.resolve(f)));
            StringBuilder hex = new StringBuilder();
            for (byte x : h) {
                hex.append(String.format("%02x", x & 0xFF));
            }
            got.append(hex).append("  ").append(f).append('\n');
        }
        String want = new String(Files.readAllBytes(RESOURCES.resolve("examples.sha256")), StandardCharsets.UTF_8);
        assertEquals(want, got.toString(), "examples 目录与清单对不上：两边要一起换（见 079 服务仓库的 scp079/tutorial/manifest_test.go）");
        assertEquals(new TreeSet<>(files), new TreeSet<>(site.examplesUsed), "清单里的每个实例都要有页面用到");
        // Go 的路径排序（按字节）与 Java 的 String 排序一样：都是 ASCII
        List<String> sorted = new ArrayList<>(files);
        Collections.sort(sorted);
        assertEquals(files, sorted);
        assertNotNull(RumenSite.class.getResource(RumenSite.ROOT + "examples.sha256"));
    }
}
