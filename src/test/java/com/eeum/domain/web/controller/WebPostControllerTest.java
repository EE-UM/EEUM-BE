package com.eeum.domain.web.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.eeum.domain.web.service.WebPostService;
import com.eeum.global.securitycore.web.WebPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class WebPostControllerTest {

    @Mock
    private WebPostService webPostService;
    @InjectMocks
    private WebPostController webPostController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(webPostController)
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .build();
    }

    @Test
    void 루트는_상대_경로로_리다이렉트한다() throws Exception {
        given(webPostService.pickRandomPostId()).willReturn(Optional.of(5L));

        // 절대 URL 이 되면 nginx 뒤에서 https·/dev 접두어를 잃는다
        mockMvc.perform(get("/"))
            .andExpect(status().isFound())
            .andExpect(header().string("Location", "p/5"))
            .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void 사연이_없으면_안내_페이지를_보여준다() throws Exception {
        given(webPostService.pickRandomPostId()).willReturn(Optional.empty());

        mockMvc.perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(view().name("web/message"));
    }

    @Test
    void 다음_사연은_본_사연을_빼고_조각으로_돌려준다() throws Exception {
        given(webPostService.pickNextFeedPostId(List.of(1L, 2L))).willReturn(Optional.of(5L));

        mockMvc.perform(get("/p/next").param("exclude", "1,2"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(view().name("web/post :: feedItem"));

        verify(webPostService).read(5L, null, 1);
    }

    @Test
    void 방금_노래를_남겼으면_댓글_시트를_열어_둔다() throws Exception {
        mockMvc.perform(get("/p/1").param("notice", "commented"))
            .andExpect(status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.model()
                .attribute("openComments", true));
    }

    @Test
    void 더_보여줄_사연이_없으면_204() throws Exception {
        given(webPostService.pickNextFeedPostId(List.of())).willReturn(Optional.empty());

        mockMvc.perform(get("/p/next"))
            .andExpect(status().isNoContent());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 본인_사연을_완성하면_게시글로_돌아가_안내한다() throws Exception {
        login();

        mockMvc.perform(post("/w/p/1/complete"))
            .andExpect(status().isFound())
            .andExpect(redirectedUrl("/p/1?notice=completed"));

        verify(webPostService).complete(7L, 1L);
    }

    @Test
    void 남의_사연이면_완성하지_못했다고_안내한다() throws Exception {
        login();
        willThrow(new IllegalArgumentException("not owner")).given(webPostService).complete(7L, 1L);

        mockMvc.perform(post("/w/p/1/complete"))
            .andExpect(status().isFound())
            .andExpect(redirectedUrl("/p/1?notice=complete-failed"));
    }

    private static void login() {
        OidcIdToken idToken = new OidcIdToken("token", Instant.now(),
            Instant.now().plusSeconds(60), Map.of("sub", "1"));
        WebPrincipal principal = new WebPrincipal(7L, "이음", "kakao_1", null, true, idToken);
        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken(principal, null, "ROLE_WEB_USER"));
    }
}
