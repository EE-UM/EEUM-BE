// 이음 공개 웹 PostHog 연동 (posthog.project-token 이 있을 때만 layout.html 이 불러온다).
// 사연·댓글 본문, 제목, 닉네임은 보내지 않는다:
// - 세션 리플레이: 입력값 전체, .ph-mask 요소, <title>, 본문이 담긴 속성(data-title, meta content)을 가린다.
// - 이벤트: 화면 글자를 수집하는 autocapture 를 끄고 필요한 이벤트만 직접 보내며, 페이지 제목은 before_send 에서 뺀다.
// 이용자가 쓴 글을 보여주는 요소를 새로 만들면 class="ph-mask" 를 붙여야 한다.
(() => {
    const { token, host, userId, replay } = document.currentScript.dataset;

    // SDK 를 불러오기 전에 생긴 이벤트는 모아 뒀다가 보낸다
    let pending = [];
    window.eeumTrack = (name, properties) => {
        if (pending) pending.push([name, properties]);
        else window.posthog.capture(name, properties);
    };

    const start = () => {
        if (!window.posthog?.init) return;
        window.posthog.init(token, {
            api_host: host,
            person_profiles: "identified_only",
            autocapture: false,
            rageclick: false,
            capture_dead_clicks: false,
            capture_heatmaps: false,
            capture_performance: false, // 노래 검색어가 요청 주소로 남지 않게 한다
            disable_surveys: true,
            enable_recording_console_log: false,
            disable_session_recording: replay !== "true",
            session_recording: {
                maskAllInputs: true,
                maskTextClass: "ph-mask",
                maskTextSelector: "title",
                maskAttributeFn: (name, value, element) =>
                    (name === "data-title" || (name === "content" && element.tagName === "META") ? "" : value),
            },
            before_send: (event) => {
                if (event?.properties) delete event.properties.title;
                return event;
            },
        });
        // 서버 이벤트·iOS 앱과 같은 users.id 로 식별해야 한 사람으로 합쳐진다
        if (userId) window.posthog.identify(userId);
        pending.forEach(([name, properties]) => window.posthog.capture(name, properties));
        pending = null;
    };

    const sdk = document.createElement("script");
    sdk.async = true;
    sdk.crossOrigin = "anonymous";
    sdk.src = `${host.replace(".i.posthog.com", "-assets.i.posthog.com")}/static/array.js`;
    sdk.addEventListener("load", start);
    document.head.append(sdk);

    document.addEventListener("click", (event) => {
        if (event.target.closest('a[href*="w/login"]')) {
            window.eeumTrack("login clicked", {
                location: event.target.closest(".topbar") ? "topbar" : "post",
            });
        } else if (event.target.closest("[data-music-open]")) {
            window.eeumTrack("music picker opened", {
                location: event.target.closest("[data-write-form]") ? "write" : "post",
            });
        }
    });

    // 로그아웃 후 같은 브라우저의 활동이 이전 사용자에게 이어지지 않게 한다
    document.addEventListener("submit", (event) => {
        if (event.target.closest(".topbar-logout")) window.posthog?.reset?.();
    });
})();
