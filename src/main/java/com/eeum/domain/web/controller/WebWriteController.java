package com.eeum.domain.web.controller;

import com.eeum.domain.web.dto.WebWriteForm;
import com.eeum.domain.web.service.WebPostService;
import com.eeum.global.securitycore.web.WebPrincipal;
import com.eeum.global.securitycore.web.WebReturnTo;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 공개 웹 사연 작성 (앱 ShareScreen 과 같은 범위). 스팸 필터·랜덤 풀 등록은 PostsService.createPost 가 처리한다.
 * <p>
 * 작성 화면은 로그인 전에도 볼 수 있다. 가입 전에 공유를 누르면 입력한 사연을 세션에 초안으로 두고 카카오 로그인·가입으로 보내며,
 * 가입을 마치면 {@link #RESUME_PATH} 에서 그 초안을 발행한다 (연말 프로모션 "내 노래로 플레이리스트 만들기" 흐름).
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class WebWriteController {

    static final String WRITE_PATH = "/w/write";
    static final String RESUME_PATH = "/w/write/resume";
    public static final String DRAFT_SESSION_KEY = "EEUM_WEB_WRITE_DRAFT";

    private final WebPostService webPostService;

    /**
     * {@code card} 가 있으면 프로모션 카드(곡 + 한 줄)로 폼을 채운다. 없거나 숨겨진 카드면 빈 폼.
     */
    @GetMapping(WRITE_PATH)
    public String form(@AuthenticationPrincipal WebPrincipal viewer,
        @RequestParam(value = "card", required = false) Long campaignCardId, Model model) {
        WebWriteForm form = campaignCardId == null ? WebWriteForm.empty()
            : webPostService.draftFromCampaignCard(campaignCardId).orElseGet(WebWriteForm::empty);
        return render(model, viewer, form, null);
    }

    @PostMapping(WRITE_PATH)
    public String write(@AuthenticationPrincipal WebPrincipal viewer, HttpSession session,
        @Valid @ModelAttribute("form") WebWriteForm form, BindingResult bindingResult,
        Model model) {
        if (bindingResult.hasErrors()) {
            return render(model, viewer, form, firstError(bindingResult));
        }
        if (viewer == null || !viewer.isOnboarded()) {
            session.setAttribute(DRAFT_SESSION_KEY, form);
            WebReturnTo.save(session, RESUME_PATH);
            return viewer == null ? "redirect:/w/login?next=" + RESUME_PATH : "redirect:/w/signup";
        }
        return publish(viewer, form);
    }

    /**
     * 로그인·가입을 마치고 돌아와 세션의 초안을 발행한다. 초안이 없으면(이미 발행했거나 세션 만료) 작성 화면으로.
     */
    @GetMapping(RESUME_PATH)
    public String resume(@AuthenticationPrincipal WebPrincipal viewer, HttpSession session) {
        if (!viewer.isOnboarded()) {
            WebReturnTo.save(session, RESUME_PATH);
            return "redirect:/w/signup";
        }
        Object draft = session.getAttribute(DRAFT_SESSION_KEY);
        session.removeAttribute(DRAFT_SESSION_KEY);
        if (!(draft instanceof WebWriteForm form)) {
            return "redirect:" + WRITE_PATH;
        }
        return publish(viewer, form);
    }

    private String publish(WebPrincipal viewer, WebWriteForm form) {
        Long postId = webPostService.write(viewer.getUserId(), form.toRequest());
        return "redirect:/p/" + postId + "?notice=posted";
    }

    private String render(Model model, WebPrincipal viewer, WebWriteForm form, String error) {
        model.addAttribute("base", WebPaths.baseOf(WRITE_PATH));
        model.addAttribute("viewer", viewer);
        model.addAttribute("form", form);
        model.addAttribute("error", error);
        model.addAttribute("limitOptions", WebWriteForm.LIMIT_OPTIONS);
        model.addAttribute("titleMaxLength", WebWriteForm.TITLE_MAX_LENGTH);
        model.addAttribute("contentMaxLength", WebWriteForm.CONTENT_MAX_LENGTH);
        return "web/write";
    }

    static String firstError(BindingResult bindingResult) {
        return bindingResult.getAllErrors().stream()
            .map(ObjectError::getDefaultMessage)
            .findFirst()
            .orElse("입력값을 확인해 주세요.");
    }
}
