package com.eeum.domain.web.controller;

import com.eeum.domain.web.service.WebPostService;
import com.eeum.global.securitycore.web.WebPrincipal;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 공개 웹 "내 사연" — 로그인한 사용자가 쓴 사연 목록 (/w/** 이므로 로그인 필요). 각 사연은 게시글 페이지로 연결한다.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class WebMyPostsController {

    static final String MY_POSTS_PATH = "/w/me";

    private final WebPostService webPostService;

    @GetMapping(MY_POSTS_PATH)
    public String myPosts(@AuthenticationPrincipal WebPrincipal viewer, Model model) {
        model.addAttribute("base", WebPaths.baseOf(MY_POSTS_PATH));
        model.addAttribute("viewer", viewer);
        model.addAttribute("posts", webPostService.myPosts(viewer.getUserId()));
        return "web/me";
    }
}
