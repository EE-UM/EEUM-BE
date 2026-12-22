package com.eeum.domain.web.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.eeum.domain.web.dto.WebAnalytics;
import com.eeum.domain.web.dto.WebCommentForm;
import com.eeum.domain.web.dto.WebMusic;
import com.eeum.domain.web.dto.WebMyPostView;
import com.eeum.domain.web.dto.WebPostView;
import com.eeum.domain.web.dto.WebPostView.WebCommentView;
import com.eeum.domain.web.dto.WebSignupForm;
import com.eeum.domain.web.dto.WebWriteForm;
import com.eeum.global.securitycore.web.WebPrincipal;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * 공개 웹 템플릿이 실제로 렌더링되는지(문법 오류, 이스케이프, 상대 경로, 로그인 상태별 하단 바) 확인한다.
 * 환경 변수 {@code WEB_RENDER_OUT=<디렉터리>} 를 주면 렌더링 결과를 파일로 남겨 브라우저로 확인할 수 있다.
 */
class WebTemplateRenderTest {

    private final TemplateEngine engine = templateEngine();

    private static WebPostView post(boolean completed) {
        return post(completed, 1, false);
    }

    private static WebPostView post(boolean completed, int page, boolean hasMore) {
        return post(completed, false, page, hasMore);
    }

    private static WebPostView post(boolean completed, boolean mine, int page, boolean hasMore) {
        return new WebPostView(1L, "비 오는 날 듣고 싶은 노래",
            "창밖에 비가 와요.\n<script>alert(1)</script> 같이 들을 노래 추천해 주세요.",
            "Rain", "Artist", null, "https://p/post.m4a", "창밖에 비가 와요.", completed, mine,
            List.of(new WebCommentView("Song A", "Singer A", null, "https://p/a.m4a", "이 노래 어때요"),
                new WebCommentView("Song B", null, null, null, null)),
            page, hasMore);
    }

    private static WebPrincipal viewer(boolean onboarded) {
        OidcIdToken idToken = new OidcIdToken("token", Instant.now(),
            Instant.now().plusSeconds(60), Map.of("sub", "1"));
        return new WebPrincipal(7L, "이음", "kakao_1", null, onboarded, idToken);
    }

    private Map<String, Object> postModel(WebPrincipal viewer, boolean completed) {
        Map<String, Object> model = new HashMap<>();
        model.put("base", "../");
        model.put("post", post(completed));
        model.put("viewer", viewer);
        model.put("loginNext", "/p/1");
        model.put("commentForm", new WebCommentForm("", WebMusic.empty()));
        model.put("contentMaxLength", 200);
        return model;
    }

    @Test
    void 비로그인_게시글_페이지는_로그인_안내를_보여준다() throws IOException {
        String html = render("web/post", postModel(null, false));

        assertThat(html).contains("<title>비 오는 날 듣고 싶은 노래 · 이음</title>");
        assertThat(html).contains("href=\"../web/web.css\"");
        assertThat(html).contains("data-src=\"https://p/a.m4a\"");
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(html).doesNotContain("<script>alert(1)</script>");
        assertThat(html).contains("아티스트 미상");
        assertThat(html).contains("href=\"../w/login?next=/p/1\"");
        assertThat(html).doesNotContain("comment-bar");
        write("post.html", html);
    }

    @Test
    void PostHog_토큰이_없으면_분석_스크립트를_내려보내지_않는다() {
        assertThat(render("web/post", postModel(null, false))).doesNotContain("analytics.js");
    }

    @Test
    void PostHog_토큰이_있으면_사용자_ID만_넘기고_이용자가_쓴_글은_가림_대상으로_표시한다() throws IOException {
        Map<String, Object> model = postModel(viewer(true), false);
        model.put("analytics", new WebAnalytics("phc_test", "http://localhost:9911", true));
        model.put("feedFirst", true);

        String html = render("web/post", model);

        assertThat(html).contains("src=\"../web/analytics.js\"", "data-token=\"phc_test\"",
            "data-replay=\"true\"", "data-user-id=\"7\"");
        assertThat(html).contains("post-title ph-mask", "post-content ph-mask",
            "comment-content ph-mask");
        write("post-analytics.html", html);

        model.put("viewer", null);
        assertThat(render("web/post", model)).doesNotContain("data-user-id");
    }

    @Test
    void 다음_페이지가_있으면_더_보기_링크를_보여준다() {
        Map<String, Object> model = postModel(null, false);
        model.put("post", post(false, 2, true));

        String html = render("web/post", model);

        // 피드에서 다른 사연으로 주소가 바뀌어도 이 사연의 페이지로 가도록 사연 경로를 포함한다
        assertThat(html).contains("href=\"../p/1?page=3\"");
        assertThat(html).contains("href=\"../p/1?page=1\"");
    }

    @Test
    void 게시글_페이지는_첫_사연을_활성으로_두고_다음_사연_주소를_알려준다() {
        Map<String, Object> model = postModel(null, false);
        model.put("feedFirst", true);

        String html = render("web/post", model);

        assertThat(html).contains("data-next-url=\"../p/next\"");
        assertThat(html).contains("class=\"feed-item is-active\"");
        assertThat(html).contains("data-post-id=\"1\"");
        assertThat(html).doesNotContain("다른 사연</a>");
        // 노래 댓글은 시트가 아니라 사연 안에 바로 보이고, 끝에 다음 사연 안내가 있다
        assertThat(html).doesNotContain("data-comments-sheet");
        assertThat(html).contains("class=\"comment-grid\"");
        assertThat(html).contains("다른 사연도 들어볼까요?");
        assertThat(html).contains("data-coach");
        assertThat(html).doesNotContain("data-open-comments");
    }

    @Test
    void 댓글_시트를_열어_두라고_하면_표시한다() {
        Map<String, Object> model = postModel(null, false);
        model.put("feedFirst", true);
        model.put("openComments", true);

        assertThat(render("web/post", model)).contains("data-open-comments=\"true\"");
    }

    @Test
    void 피드_조각은_사연_하나와_그_하단_바만_그린다() {
        Map<String, Object> model = postModel(viewer(true), false);
        model.put("feedFirst", false);

        String html = render("web/post", Set.of("feedItem"), model).strip();

        assertThat(html).startsWith("<article class=\"feed-item\"");
        assertThat(html).endsWith("</article>");
        assertThat(html).contains("action=\"../w/p/1/comments\"");
        assertThat(html).doesNotContain("data-music-sheet");
        assertThat(html).doesNotContain("<html");
    }

    @Test
    void 완성된_사연이어도_가입한_사용자에게는_피드의_다른_사연을_위해_노래_검색_시트를_둔다() {
        assertThat(render("web/post", postModel(viewer(true), true))).contains("data-music-sheet");
    }

    @Test
    void 음악이_없는_사연도_렌더링한다() {
        Map<String, Object> model = postModel(null, false);
        model.put("post", new WebPostView(1L, "제목", "본문", null, null, null, null, "본문", false,
            false, List.of(), 1, false));

        String html = render("web/post", model);

        assertThat(html).contains("아직 도착한 노래가 없어요.");
        assertThat(html).doesNotContain("hero-art");
        assertThat(html).doesNotContain("data-src=");
    }

    @Test
    void 한_페이지뿐이면_페이지_링크가_없다() {
        assertThat(render("web/post", postModel(null, false))).doesNotContain("comment-pager");
    }

    @Test
    void 가입한_사용자에게는_댓글_입력과_노래_검색을_보여준다() throws IOException {
        String html = render("web/post", postModel(viewer(true), false));

        assertThat(html).contains("action=\"../w/p/1/comments\"");
        assertThat(html).contains("name=\"music.songName\"");
        assertThat(html).contains("data-search-url=\"../apple-music/search\"");
        assertThat(html).contains("action=\"../w/logout\"");
        write("post-login.html", html);
    }

    @Test
    void 완성된_사연에는_댓글_입력을_보여주지_않는다() {
        String html = render("web/post", postModel(viewer(true), true));

        assertThat(html).contains("플레이리스트가 완성된 사연이에요.");
        assertThat(html).doesNotContain("comment-bar");
    }

    @Test
    void 본인_사연이면_완성_버튼을_보여준다() throws IOException {
        Map<String, Object> model = postModel(viewer(true), false);
        model.put("post", post(false, true, 1, false));

        String html = render("web/post", model);

        assertThat(html).contains("action=\"../w/p/1/complete\"");
        assertThat(html).contains("플레이리스트 완성하기");
        write("post-mine.html", html);
    }

    @Test
    void 남의_사연이나_완성된_사연에는_완성_버튼이_없다() {
        assertThat(render("web/post", postModel(viewer(true), false))).doesNotContain("complete-form");

        Map<String, Object> model = postModel(viewer(true), true);
        model.put("post", post(true, true, 1, false));
        assertThat(render("web/post", model)).doesNotContain("complete-form");
    }

    @Test
    void 가입_전_사용자는_가입으로_안내한다() {
        String html = render("web/post", postModel(viewer(false), false));

        assertThat(html).contains("href=\"../w/signup\"");
        assertThat(html).doesNotContain("comment-bar");
    }

    @Test
    void 가입_페이지를_렌더링한다() throws IOException {
        String html = render("web/signup", Map.of("base", "../", "form", WebSignupForm.empty(),
            "termsUrl", "https://t", "privacyUrl", "https://p", "nicknameMaxLength", 30,
            "error", "필수 약관에 모두 동의해 주세요."));

        assertThat(html).contains("name=\"agreeCommunity\"");
        assertThat(html).contains("제3조 (금지되는 콘텐츠 및 행위)");
        assertThat(html).contains("필수 약관에 모두 동의해 주세요.");
        write("signup.html", html);
    }

    @Test
    void 글쓰기_페이지를_렌더링한다() throws IOException {
        Map<String, Object> model = new HashMap<>();
        model.put("base", "../");
        model.put("viewer", viewer(true));
        model.put("form", WebWriteForm.empty());
        model.put("limitOptions", WebWriteForm.LIMIT_OPTIONS);
        model.put("titleMaxLength", 50);
        model.put("contentMaxLength", 200);
        String html = render("web/write", model);

        assertThat(html).contains("action=\"../w/write\"");
        assertThat(html).contains("value=\"AUTO_COMPLETION\" checked=\"checked\"");
        assertThat(html.replaceAll("\\s+", " ")).contains("<option value=\"5\" selected=\"selected\">5개");
        assertThat(html).contains("<option value=\"3\">3개");
        write("write.html", html);
    }

    @Test
    void 내_사연_페이지는_내가_쓴_사연을_게시글로_연결한다() throws IOException {
        Map<String, Object> model = new HashMap<>();
        model.put("base", "../");
        model.put("viewer", viewer(true));
        model.put("posts", List.of(
            new WebMyPostView(2L, "두 번째 <b>사연</b>", "https://a/600x600bb.jpg", false, 3),
            new WebMyPostView(1L, "첫 사연", null, true, 5)));

        String html = render("web/me", model);

        assertThat(html).contains("href=\"../p/2\"");
        assertThat(html).contains("두 번째 &lt;b&gt;사연&lt;/b&gt;");
        assertThat(html).contains("진행 중");
        assertThat(html).contains("완성");
        assertThat(html).contains("노래 5곡");
        assertThat(html).contains("href=\"../w/me\"");
        write("me.html", html);
    }

    @Test
    void 쓴_사연이_없으면_글쓰기로_안내한다() {
        String html = render("web/me", Map.of("base", "../", "viewer", viewer(true), "posts", List.of()));

        assertThat(html).contains("아직 쓴 사연이 없어요.");
        assertThat(html).doesNotContain("my-post-list");
    }

    @Test
    void 안내_페이지를_렌더링한다() throws IOException {
        String html = render("web/message",
            Map.of("base", "./", "heading", "아직 도착한 사연이 없어요", "message", "조금 뒤에 다시 들러 주세요."));

        assertThat(html).contains("아직 도착한 사연이 없어요");
        assertThat(html).contains("src=\"./web/img/nodata.png\"");
        write("message.html", html);
    }

    private String render(String template, Map<String, Object> variables) {
        Context context = new Context();
        context.setVariables(variables);
        return engine.process(template, context);
    }

    private String render(String template, Set<String> selectors, Map<String, Object> variables) {
        Context context = new Context();
        context.setVariables(variables);
        return engine.process(template, selectors, context);
    }

    private static void write(String fileName, String html) throws IOException {
        String out = System.getenv("WEB_RENDER_OUT");
        if (out != null) {
            Files.writeString(Path.of(out, fileName), html);
        }
    }

    private static TemplateEngine templateEngine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML");
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }
}
