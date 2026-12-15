// 이음 공개 웹 공통 스크립트.
// - 미리듣기: 한 번에 한 곡, 한 곡이 끝나면 같은 사연 안에서 화면 순서(사연 노래 → 댓글 노래)대로 다음 곡을 이어서 재생
// - 사연 피드: 릴스처럼 한 번 위로 넘기면 다음 사연(화면 한 장)으로 넘어간다. 노래 댓글은 사연마다 바텀시트로 연다.
// - 글보기/커버보기 전환, 바텀시트 열고 닫기, 가입·글쓰기 폼 보조
(() => {
    const player = document.getElementById("player");

    // ── 바텀시트 ──
    const openSheet = (sheet) => {
        sheet.hidden = false;
        document.body.classList.add("sheet-open");
    };
    const closeSheet = (sheet) => {
        sheet.hidden = true;
        if (!document.querySelector(".sheet:not([hidden])")) {
            document.body.classList.remove("sheet-open");
        }
    };
    window.eeumSheet = { open: openSheet, close: closeSheet };

    // ── 미리듣기 플레이어 ──
    // 재생 순서는 사연마다 따로: 사연 노래, 그 다음 댓글 노래(작성 순). 커버/글 목록은 같은 댓글을 같은 순서로 그리므로 둘 다 같은 순번을 쓴다.
    const queues = new WeakMap(); // .feed-item → [src]
    const assignQueue = (item) => {
        const queue = [];
        const hero = item.querySelector(".hero .play[data-src]");
        if (hero) {
            hero.dataset.queueIndex = "0";
            queue.push(hero.dataset.src);
        }
        const offset = queue.length;
        item.querySelectorAll(".comment-grid .play[data-src]").forEach((button, index) => {
            button.dataset.queueIndex = String(offset + index);
            queue.push(button.dataset.src);
        });
        item.querySelectorAll(".comment-list .play[data-src]").forEach((button, index) => {
            button.dataset.queueIndex = String(offset + index);
        });
        queues.set(item, queue);
    };

    let currentSrc = null;
    let currentItem = null; // 재생 중인 곡이 속한 사연 (검색 시트 미리듣기면 null)
    let currentIndex = -1;

    const syncPlayButtons = () => {
        document.querySelectorAll(".play[data-src]").forEach((button) => {
            const playing = player && !player.paused && button.dataset.src === currentSrc
                && (currentIndex < 0 || button.dataset.queueIndex === undefined
                    || (button.closest(".feed-item") === currentItem
                        && Number(button.dataset.queueIndex) === currentIndex));
            button.classList.toggle("is-playing", playing);
            button.setAttribute("aria-label", playing ? "음악 일시정지" : "음악 재생");
        });
    };

    const revealCurrent = () => {
        if (!currentItem || currentIndex <= 0) return;
        const mode = currentItem.querySelector(".comments")?.dataset.mode ?? "grid";
        const container = mode === "list" ? ".comment-list" : ".comment-grid";
        const button = currentItem.querySelector(`${container} .play[data-queue-index="${currentIndex}"]`);
        button?.scrollIntoView({ behavior: "smooth", block: "center" });
    };

    const play = (src, item, index) => {
        if (!player) return;
        if (src !== currentSrc) {
            player.src = src;
            currentSrc = src;
        }
        currentItem = item;
        currentIndex = index;
        player.play().catch(syncPlayButtons);
    };

    const toggle = (src, item, index) => {
        const same = src === currentSrc && item === currentItem && index === currentIndex;
        if (same && player && !player.paused) {
            player.pause();
            return;
        }
        if (!same && player) player.currentTime = 0;
        play(src, item, index);
    };

    const playNext = () => {
        const queue = currentItem ? queues.get(currentItem) ?? [] : [];
        const next = currentIndex + 1;
        if (currentIndex < 0 || next >= queue.length) {
            syncPlayButtons();
            return;
        }
        currentSrc = null; // 같은 곡이 연달아 있어도 처음부터 재생
        play(queue[next], currentItem, next);
        revealCurrent();
    };

    if (player) {
        ["play", "pause"].forEach((type) => player.addEventListener(type, syncPlayButtons));
        player.addEventListener("ended", playNext);
        document.querySelectorAll(".feed-item").forEach(assignQueue);
    }

    // 노래 검색 시트 등 다른 스크립트에서 쓰는 단일 플레이어
    window.eeumPlayer = {
        toggle: (src) => toggle(src, null, -1),
        stop: () => player && player.pause(),
    };

    // ── 사연 피드 ──
    // .feed 가 스크롤 컨테이너이고 사연 하나가 한 화면(scroll-snap)이다. 마지막 사연에 오면 다음 사연(이미 본 사연 제외)을
    // 미리 붙여 둔다. 화면 가운데 걸친 사연을 활성으로 두고 주소·제목·로그인 복귀 경로·하단 바(댓글 입력)를 그 사연에 맞춘다.
    const feed = document.querySelector("[data-feed]");
    if (feed) {
        const base = feed.dataset.base ?? "./";
        const nextUrl = feed.dataset.nextUrl;
        const status = feed.querySelector("[data-feed-status]");
        const hint = feed.querySelector("[data-feed-hint]");
        const retry = feed.querySelector("[data-feed-retry]");
        const loginLink = document.querySelector("[data-login-link]");
        const firstItem = feed.querySelector(".feed-item");
        // 첫 사연으로 돌아오면 ?page= 등을 포함한 원래 주소로 되돌린다 (일회성 안내 ?notice= 는 뺀다)
        const firstUrl = (() => {
            const url = new URL(location.href);
            url.searchParams.delete("notice");
            return url.href;
        })();
        const EXCLUDE_LIMIT = 100;
        let loading = false;
        let finished = false;

        const urlOf = (item) => (item === firstItem ? firstUrl : `${base}p/${item.dataset.postId}`);

        const isLast = (item) => !item.nextElementSibling?.classList.contains("feed-item");

        const activate = (item) => {
            // 마지막 사연에 오면 다음 사연을 미리 붙여 둔다 (한 장 앞서 준비)
            if (isLast(item)) loadNext();
            if (item.classList.contains("is-active")) return;
            feed.querySelectorAll(".feed-item.is-active").forEach((other) => other.classList.remove("is-active"));
            item.classList.add("is-active");
            history.replaceState(null, "", urlOf(item));
            if (item.dataset.title) document.title = `${item.dataset.title} · 이음`;
            if (loginLink) loginLink.setAttribute("href", `${base}w/login?next=/p/${item.dataset.postId}`);
            // 릴스처럼 다른 사연으로 넘기면 이전 사연의 노래는 멈춘다
            if (currentItem && currentItem !== item && player && !player.paused) player.pause();
        };

        // 화면 세로 가운데 선을 지나는 사연이 활성
        const activeObserver = new IntersectionObserver((entries) => {
            entries.filter((entry) => entry.isIntersecting).forEach((entry) => activate(entry.target));
        }, { root: feed, rootMargin: "-50% 0px -50% 0px" });

        const seenIds = () => [...feed.querySelectorAll(".feed-item")]
            .map((item) => item.dataset.postId)
            .slice(-EXCLUDE_LIMIT);

        const showStatus = (text, canRetry) => {
            hint.textContent = text;
            retry.hidden = !canRetry;
        };

        const loadNext = async () => {
            if (loading || finished || !nextUrl) return;
            loading = true;
            showStatus("다음 사연을 불러오는 중…", false);
            try {
                const response = await fetch(`${nextUrl}?exclude=${seenIds().join(",")}`, {
                    headers: { Accept: "text/html" },
                    cache: "no-store",
                });
                if (response.status === 204) {
                    finished = true;
                    showStatus("지금 들을 수 있는 사연을 모두 봤어요", false);
                    return;
                }
                if (!response.ok) throw new Error(String(response.status));
                const template = document.createElement("template");
                template.innerHTML = await response.text();
                const item = template.content.querySelector(".feed-item");
                if (!item) throw new Error("empty");
                feed.insertBefore(item, status);
                assignQueue(item);
                activeObserver.observe(item);
                showStatus("다음 사연을 불러오는 중…", false);
            } catch (e) {
                showStatus("다음 사연을 불러오지 못했어요", true);
            } finally {
                loading = false;
            }
            // 불러오는 동안 마지막 사연(또는 끝의 안내)까지 넘겼으면 이어서 더 불러온다
            const active = feed.querySelector(".feed-item.is-active");
            if (!finished && retry.hidden && (!active || isLast(active) || status.getBoundingClientRect().top < feed.getBoundingClientRect().bottom)) {
                loadNext();
            }
        };

        feed.querySelectorAll(".feed-item").forEach((item) => activeObserver.observe(item));
        loadNext(); // 첫 사연을 보는 동안 다음 사연을 준비한다
        retry.addEventListener("click", loadNext);

        // 데스크톱: 위/아래 화살표·PageUp/PageDown 으로 한 장씩 넘긴다
        document.addEventListener("keydown", (event) => {
            if (document.body.classList.contains("sheet-open")) return;
            if (event.target.closest("input, textarea, select, [contenteditable]")) return;
            const step = { ArrowDown: 1, PageDown: 1, ArrowUp: -1, PageUp: -1 }[event.key];
            if (!step) return;
            event.preventDefault();
            feed.scrollBy({ top: step * feed.clientHeight, behavior: "smooth" });
        });

        // 댓글 페이지를 넘겼거나 방금 노래를 남겼으면 노래 댓글 시트를 열어 둔다
        const openOnLoad = feed.querySelector(".feed-item[data-open-comments] [data-comments-sheet]");
        if (openOnLoad) openSheet(openOnLoad);
    }

    document.addEventListener("keydown", (event) => {
        if (event.key !== "Escape") return;
        document.querySelectorAll(".sheet:not([hidden])").forEach(closeSheet);
    });

    // ── 클릭 위임 ──
    document.addEventListener("click", (event) => {
        const playButton = event.target.closest(".play[data-src]");
        if (playButton) {
            event.preventDefault();
            const index = playButton.dataset.queueIndex === undefined ? -1 : Number(playButton.dataset.queueIndex);
            toggle(playButton.dataset.src, index < 0 ? null : playButton.closest(".feed-item"), index);
            return;
        }
        const commentsOpen = event.target.closest("[data-comments-open]");
        if (commentsOpen) {
            openSheet(commentsOpen.closest(".feed-item").querySelector("[data-comments-sheet]"));
            return;
        }
        const viewToggle = event.target.closest("[data-view-toggle]");
        if (viewToggle) {
            const comments = viewToggle.closest(".feed-item").querySelector(".comments");
            const next = comments.dataset.mode === "grid" ? "list" : "grid";
            comments.dataset.mode = next;
            viewToggle.dataset.mode = next;
            return;
        }
        const sheetClose = event.target.closest("[data-sheet-close]");
        if (sheetClose) {
            closeSheet(sheetClose.closest(".sheet"));
            return;
        }
        const termsToggle = event.target.closest("[data-terms-toggle]");
        if (termsToggle) {
            const target = document.getElementById(termsToggle.getAttribute("aria-controls"));
            target.hidden = !target.hidden;
            termsToggle.setAttribute("aria-expanded", String(!target.hidden));
            termsToggle.textContent = target.hidden ? "보기" : "접기";
        }
    });

    // ── 되돌릴 수 없는 동작(사연 완성) 확인 ──
    // 피드로 나중에 붙는 사연에도 적용되도록 문서에 위임한다
    document.addEventListener("submit", (event) => {
        const form = event.target.closest("form[data-confirm]");
        if (form && !window.confirm(form.dataset.confirm)) event.preventDefault();
    });

    // ── 댓글 입력: 줄 수에 맞춰 높이 조절 ──
    document.addEventListener("input", (event) => {
        const textarea = event.target.closest(".comment-row textarea");
        if (!textarea) return;
        textarea.style.height = "auto";
        textarea.style.height = `${Math.min(textarea.scrollHeight, 120)}px`;
    });

    // ── 가입: 전체 동의 ──
    const signupForm = document.querySelector("[data-signup-form]");
    if (signupForm) {
        const all = signupForm.querySelector("[data-agree-all]");
        const items = [...signupForm.querySelectorAll("[data-agree]")];
        const submit = signupForm.querySelector("[data-signup-submit]");
        const nickname = signupForm.querySelector("[name=nickname]");
        const sync = () => {
            const agreed = items.every((item) => item.checked);
            all.checked = agreed;
            submit.disabled = !agreed || nickname.value.trim().length === 0;
        };
        all.addEventListener("change", () => {
            items.forEach((item) => { item.checked = all.checked; });
            sync();
        });
        items.forEach((item) => item.addEventListener("change", sync));
        nickname.addEventListener("input", sync);
        sync();
    }

    // ── 글쓰기: 글자 수, 마감 방식 시트 ──
    const writeForm = document.querySelector("[data-write-form]");
    if (writeForm) {
        const source = writeForm.querySelector("[data-counter-source]");
        const counter = writeForm.querySelector("[data-counter]");
        const syncCounter = () => { counter.textContent = String(source.value.length); };
        source.addEventListener("input", syncCounter);
        syncCounter();

        const completionSheet = writeForm.querySelector("[data-completion-sheet]");
        const limitSelect = writeForm.querySelector("[data-limit-select]");
        const syncLimit = () => {
            const auto = writeForm.querySelector("[name=completionType]:checked")?.value === "AUTO_COMPLETION";
            limitSelect.disabled = !auto;
        };
        writeForm.querySelectorAll("[name=completionType]").forEach((radio) => radio.addEventListener("change", syncLimit));
        syncLimit();

        writeForm.querySelector("[data-completion-open]").addEventListener("click", () => {
            const title = writeForm.querySelector("[name=title]");
            if (!writeForm.querySelector("[data-music-field=songName]").value) {
                writeForm.querySelector("[data-music-open]").click();
                return;
            }
            if (!title.reportValidity()) return;
            openSheet(completionSheet);
        });
    }
})();
