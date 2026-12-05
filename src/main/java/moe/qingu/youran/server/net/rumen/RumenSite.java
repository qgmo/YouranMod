package moe.qingu.youran.server.net.rumen;

import moe.qingu.youran.api.network.http.HttpRequest;
import moe.qingu.youran.api.network.http.HttpResponse;
import moe.qingu.youran.api.network.http.HttpServer;
import moe.qingu.youran.api.network.stack.NetStack;
import moe.qingu.youran.api.network.tls.TlsServerContext;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 教程站「入门教程」{@code rumen.yr}（服主 12-05：给玩家学个人电脑、普通电脑编程与联网的说明网站，像现实里的入门教程站）。
 * 只读的静态站：没有登录、没有表单。页面内容都是资源文件（{@code assets/youranmod/rumen/}），开服时读一遍、拼好整页放在内存里：
 * <ul>
 * <li>{@code toc.txt}：目录（章、每一篇的路径与标题，顺序就是“上一篇 / 下一篇”的顺序）；</li>
 * <li>{@code layout.html}：整页的样子（XHTML 1.0 + CSS 2.1，家具电脑的浏览器认得的那一部分），里面的 {@code {{…}}} 换成标题、目录与正文；</li>
 * <li>{@code pages/…}：每一篇的正文（XHTML 片段）。正文里 {@code {{code 实例}}}、{@code {{out 实例}}}、{@code {{screen 实例}}}
 * 换成实例文件的内容（转义后放进 {@code <pre>}；可以在实例后面再写一个标签名）；</li>
 * <li>{@code examples/…}：实例程序与运行结果。每一个都在 079 服务的模拟机上跑过（那边仓库的测试数据里有逐字一样的一份），
 * 由 {@code examples.sha256} 清单核对（见单元测试）。</li>
 * </ul>
 * 资源缺了、指令写错时开服报错不开这个站（单元测试先拦住）。
 */
public final class RumenSite {
    /** 域名 */
    public static final String NAME = "rumen.yr";
    public static final int PORT = 80;
    public static final int TLS_PORT = 443;
    static final String ROOT = "/assets/youranmod/rumen/";
    static final String SITE_TITLE = "入门教程";

    private static final Pattern DIRECTIVE = Pattern.compile("\\{\\{(code|out|screen) ([A-Za-z0-9_./-]+)(?: ([^}]+))?\\}\\}");

    /** 目录里的一篇 */
    static final class Page {
        final String chapter;
        final String path;
        final String title;

        Page(String chapter, String path, String title) {
            this.chapter = chapter;
            this.path = path;
            this.title = title;
        }

        /** 正文的资源名：{@code /} → {@code pages/index.html}，{@code /pc/} → {@code pages/pc/index.html}，{@code /pc/dos} → {@code pages/pc/dos.html} */
        String file() {
            return "pages" + (path.endsWith("/") ? path + "index" : path) + ".html";
        }
    }

    /** 一章 */
    static final class Chapter {
        final String id;
        final String title;
        final String summary;
        final List<Page> pages = new ArrayList<>();

        Chapter(String id, String title, String summary) {
            this.id = id;
            this.title = title;
            this.summary = summary;
        }
    }

    /** 读资源（测试时可以换成读目录） */
    interface Source {
        /** 没有这个资源返回 null */
        byte[] read(String name) throws IOException;
    }

    final List<Chapter> chapters;
    final List<Page> pages;
    /** 路径 → 拼好的整页（UTF-8） */
    final Map<String, byte[]> rendered;
    /** 页面里用到的实例（资源名，相对 examples/） */
    final List<String> examplesUsed;
    private final byte[] notFound;

    private RumenSite(List<Chapter> chapters, List<Page> pages, Map<String, byte[]> rendered, List<String> examplesUsed, byte[] notFound) {
        this.chapters = Collections.unmodifiableList(chapters);
        this.pages = Collections.unmodifiableList(pages);
        this.rendered = Collections.unmodifiableMap(rendered);
        this.examplesUsed = Collections.unmodifiableList(examplesUsed);
        this.notFound = notFound;
    }

    /** 从模组的资源读 */
    public static RumenSite load() throws IOException {
        return load(name -> {
            try (InputStream in = RumenSite.class.getResourceAsStream(ROOT + name)) {
                if (in == null) {
                    return null;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        });
    }

    static RumenSite load(Source src) throws IOException {
        String toc = text(src, "toc.txt");
        String layout = text(src, "layout.html");
        List<Chapter> chapters = new ArrayList<>();
        List<Page> pages = new ArrayList<>();
        Map<String, Page> byPath = new LinkedHashMap<>();
        Chapter cur = null;
        int lineNo = 0;
        for (String raw : toc.split("\n")) {
            lineNo++;
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("=")) {
                // = 章号 | 章名 | 一句话
                String[] p = line.substring(1).split("\\|");
                if (p.length != 3) {
                    throw new IOException("toc.txt 第 " + lineNo + " 行：章的写法是“= 章号 | 章名 | 一句话”");
                }
                cur = new Chapter(p[0].trim(), p[1].trim(), p[2].trim());
                chapters.add(cur);
                continue;
            }
            int sp = line.indexOf(' ');
            if (sp < 0 || !line.startsWith("/")) {
                throw new IOException("toc.txt 第 " + lineNo + " 行：一篇的写法是“/路径 标题”");
            }
            Page pg = new Page(cur == null ? "" : cur.id, line.substring(0, sp), line.substring(sp + 1).trim());
            if (byPath.put(pg.path, pg) != null) {
                throw new IOException("toc.txt 第 " + lineNo + " 行：路径 " + pg.path + " 重复");
            }
            pages.add(pg);
            if (cur != null) {
                cur.pages.add(pg);
            }
        }
        if (pages.isEmpty() || !pages.get(0).path.equals("/")) {
            throw new IOException("toc.txt：第一篇要是首页 /");
        }
        Map<String, byte[]> rendered = new LinkedHashMap<>();
        List<String> used = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            Page pg = pages.get(i);
            String body = expand(src, text(src, pg.file()), used, pg.file());
            String side = side(chapters, pg);
            String html = layout
                    .replace("{{mainclass}}", side.isEmpty() ? " class=\"wide\"" : "")
                    .replace("{{title}}", esc(pg.path.equals("/") ? SITE_TITLE + " - " + NAME : pg.title + " - " + SITE_TITLE))
                    .replace("{{nav}}", nav(chapters, pg))
                    .replace("{{side}}", side)
                    .replace("{{body}}", body)
                    .replace("{{prevnext}}", prevNext(pages, i));
            rendered.put(pg.path, html.getBytes(StandardCharsets.UTF_8));
        }
        String nf = layout.replace("{{mainclass}}", " class=\"wide\"").replace("{{title}}", esc("没有这一页 - " + SITE_TITLE))
                .replace("{{nav}}", nav(chapters, null)).replace("{{side}}", "")
                .replace("{{body}}", "<h1>没有这一页</h1>\n<p>这个地址上没有文章。可能是地址打错了，或者文章换了地方。回到<a href=\"/\">首页</a>从目录里找。</p>\n")
                .replace("{{prevnext}}", "");
        return new RumenSite(chapters, pages, rendered, used, nf.getBytes(StandardCharsets.UTF_8));
    }

    private static String text(Source src, String name) throws IOException {
        byte[] b = src.read(name);
        if (b == null) {
            throw new IOException("缺资源 " + ROOT + name);
        }
        return new String(b, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** 换掉正文里的实例指令 */
    static String expand(Source src, String body, List<String> used, String where) throws IOException {
        Matcher m = DIRECTIVE.matcher(body);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String kind = m.group(1);
            String file = m.group(2);
            String label = m.group(3);
            String content = text(src, "examples/" + file);
            if (content.endsWith("\n")) {
                content = content.substring(0, content.length() - 1);
            }
            if (!used.contains(file)) {
                used.add(file);
            }
            String name = file.substring(file.lastIndexOf('/') + 1);
            String head;
            String cls;
            switch (kind) {
                case "code":
                    cls = "ex";
                    head = label != null ? label : "实例：" + name;
                    break;
                case "out":
                    cls = "out";
                    head = label != null ? label : "运行结果";
                    break;
                default:
                    cls = "scr";
                    head = label != null ? label : "屏幕上";
                    break;
            }
            String html = "<div class=\"" + cls + "\"><div class=\"bh\">" + esc(head) + "</div><pre>" + esc(content) + "</pre></div>";
            m.appendReplacement(out, Matcher.quoteReplacement(html));
        }
        m.appendTail(out);
        if (DIRECTIVE.matcher(body).replaceAll("").contains("{{")) {
            throw new IOException(where + "：有不认得的 {{…}}");
        }
        return out.toString();
    }

    static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&':
                    b.append("&amp;");
                    break;
                case '<':
                    b.append("&lt;");
                    break;
                case '>':
                    b.append("&gt;");
                    break;
                case '"':
                    b.append("&quot;");
                    break;
                default:
                    b.append(c);
            }
        }
        return b.toString();
    }

    /** 顶上的各章 */
    private static String nav(List<Chapter> chapters, Page cur) {
        StringBuilder b = new StringBuilder();
        b.append(cur != null && cur.path.equals("/") ? "<a class=\"on\" href=\"/\">首页</a>" : "<a href=\"/\">首页</a>");
        for (Chapter c : chapters) {
            if (c.pages.isEmpty()) {
                continue;
            }
            boolean on = cur != null && c.id.equals(cur.chapter);
            b.append(" <a").append(on ? " class=\"on\"" : "").append(" href=\"").append(esc(c.pages.get(0).path)).append("\">")
                    .append(esc(c.title)).append("</a>");
        }
        return b.toString();
    }

    /** 左边：这一章的各篇（首页上没有） */
    private static String side(List<Chapter> chapters, Page cur) {
        for (Chapter c : chapters) {
            if (!c.id.equals(cur.chapter) || cur.path.equals("/")) {
                continue;
            }
            StringBuilder b = new StringBuilder("<div id=\"side\"><div class=\"sh\">").append(esc(c.title)).append("</div><ul>");
            for (Page p : c.pages) {
                if (p == cur) {
                    b.append("<li class=\"on\">").append(esc(p.title)).append("</li>");
                } else {
                    b.append("<li><a href=\"").append(esc(p.path)).append("\">").append(esc(p.title)).append("</a></li>");
                }
            }
            return b.append("</ul></div>").toString();
        }
        return "";
    }

    private static String prevNext(List<Page> pages, int i) {
        StringBuilder b = new StringBuilder();
        if (i > 0) {
            Page p = pages.get(i - 1);
            b.append("<span class=\"prev\">上一篇：<a href=\"").append(esc(p.path)).append("\">").append(esc(p.title)).append("</a></span>");
        }
        if (i + 1 < pages.size()) {
            Page p = pages.get(i + 1);
            b.append("<span class=\"next\">下一篇：<a href=\"").append(esc(p.path)).append("\">").append(esc(p.title)).append("</a></span>");
        }
        return b.toString();
    }

    /** 有几篇 */
    public int pageCount() {
        return pages.size();
    }

    // ---- HTTP ----

    /** 网络线程：在这台主机上开网页（80；{@code tls} 不为 null 时 443 也开） */
    public void start(NetStack stack, TlsServerContext tls) {
        HttpServer.Options o = new HttpServer.Options().maxBodyBytes(0).handlerTimeoutMillis(5_000);
        HttpServer.listen(stack, PORT, null, o, this::handle);
        if (tls != null) {
            HttpServer.listen(stack, TLS_PORT, tls, o, this::handle);
        }
    }

    CompletableFuture<HttpResponse> handle(HttpRequest req) {
        return CompletableFuture.completedFuture(respond(req.method, req.path));
    }

    HttpResponse respond(String method, String path) {
        if (!method.equals("GET") && !method.equals("HEAD")) {
            return HttpResponse.text(405, "method not allowed").withHeader("Allow", "GET, HEAD");
        }
        byte[] page = rendered.get(path);
        if (page == null && path.endsWith(".html")) {
            // /pc/dos.html、/pc/index.html 这样的写法也认
            String p = path.substring(0, path.length() - ".html".length());
            page = rendered.get(p.endsWith("/index") ? p.substring(0, p.length() - "index".length()) : p);
        }
        if (page == null && !path.endsWith("/")) {
            page = rendered.get(path + "/");
        }
        if (page == null) {
            return HttpResponse.of(404, "application/xhtml+xml; charset=utf-8", notFound);
        }
        return HttpResponse.of(200, "application/xhtml+xml; charset=utf-8", page);
    }
}
