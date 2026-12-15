// 노래 검색 바텀시트 (앱 SearchScreen). 기존 공개 API GET apple-music/search 를 호출하고,
// 고른 곡을 시트를 연 data-music-form 안의 hidden 필드(WebMusic)에 채운다.
// 사연 피드에는 사연마다 댓글 폼이 있고 나중에 붙기도 하므로, 시트는 하나를 두고 폼은 문서 위임으로 찾는다.
(() => {
    const sheet = document.querySelector("[data-music-sheet]");
    if (!sheet) return;

    const FIELDS = ["albumName", "songName", "artistName", "artworkUrl", "previewMusicUrl"];
    const searchUrl = sheet.dataset.searchUrl;
    const query = sheet.querySelector("[data-music-query]");
    const results = sheet.querySelector("[data-music-results]");
    const status = sheet.querySelector("[data-music-status]");
    const field = (form, name) => form.querySelector(`[data-music-field="${name}"]`);

    let searchSeq = 0;
    let activeForm = null; // 시트를 연 폼

    const setMusic = (form, music) => {
        FIELDS.forEach((name) => { field(form, name).value = music ? (music[name] ?? "") : ""; });

        const chip = form.querySelector("[data-music-chip]");
        if (chip) chip.hidden = !music;
        const label = form.querySelector("[data-music-chip-label]");
        if (label) {
            label.textContent = music ? `${music.songName} · ${music.artistName}` : (label.dataset.placeholder ?? "");
        }
        const art = form.querySelector("[data-music-art]");
        if (art) {
            art.hidden = !music?.artworkUrl;
            if (music?.artworkUrl) art.src = music.artworkUrl;
        }
        const submit = form.querySelector("[data-music-submit]");
        if (submit) submit.disabled = !music;
    };

    const currentMusic = (form) => {
        if (!field(form, "songName").value) return null;
        return Object.fromEntries(FIELDS.map((name) => [name, field(form, name).value]));
    };

    const open = (form) => {
        activeForm = form;
        window.eeumSheet.open(sheet);
        setTimeout(() => query.focus(), 50);
    };

    const close = () => {
        window.eeumPlayer.stop();
        window.eeumSheet.close(sheet);
    };

    const renderResults = (items) => {
        results.replaceChildren();
        items.forEach((item) => {
            const li = document.createElement("li");
            li.className = "result-row";

            const pick = document.createElement("button");
            pick.type = "button";
            pick.className = "result-pick";
            pick.addEventListener("click", () => {
                if (activeForm) setMusic(activeForm, item);
                close();
            });

            const art = document.createElement(item.artworkUrl ? "img" : "span");
            art.className = "result-art";
            if (item.artworkUrl) {
                art.src = item.artworkUrl;
                art.alt = "";
                art.loading = "lazy";
            }

            const text = document.createElement("span");
            text.className = "result-text";
            const song = document.createElement("span");
            song.className = "result-song";
            song.textContent = item.songName;
            const artist = document.createElement("span");
            artist.className = "result-artist";
            artist.textContent = item.artistName;
            text.append(song, artist);
            pick.append(art, text);
            li.append(pick);

            if (item.previewMusicUrl) {
                const preview = document.createElement("button");
                preview.type = "button";
                preview.className = "play play-xs";
                preview.dataset.src = item.previewMusicUrl;
                preview.setAttribute("aria-label", "음악 재생");
                preview.innerHTML = '<svg class="icon-play" viewBox="0 0 24 24" aria-hidden="true"><path d="M8 5.5v13l11-6.5z"/></svg>'
                    + '<svg class="icon-pause" viewBox="0 0 24 24" aria-hidden="true"><path d="M7 5h3.5v14H7zM13.5 5H17v14h-3.5z"/></svg>';
                li.append(preview);
            }
            results.append(li);
        });
    };

    const search = async (term) => {
        const seq = ++searchSeq;
        status.textContent = "찾는 중…";
        try {
            const url = `${searchUrl}?term=${encodeURIComponent(term)}&types=songs&limit=20`;
            const response = await fetch(url, { headers: { Accept: "application/json" } });
            if (seq !== searchSeq) return;
            if (response.status === 429) {
                status.textContent = "검색이 많아요. 잠시 후 다시 시도해 주세요.";
                results.replaceChildren();
                return;
            }
            if (!response.ok) throw new Error(String(response.status));
            const body = await response.json();
            if (seq !== searchSeq) return;
            const items = (body.data ?? []).filter((item) => item.songName && item.artistName);
            renderResults(items);
            status.textContent = items.length === 0 ? "검색 결과가 없어요" : "";
        } catch (e) {
            if (seq !== searchSeq) return;
            results.replaceChildren();
            status.textContent = "검색하지 못했어요. 잠시 후 다시 시도해 주세요.";
        }
    };

    // 타자마다 검색하지 않고 엔터(모바일 키보드의 검색 키)를 눌렀을 때만 검색한다.
    // 검색어를 모두 지우면 결과도 비운다.
    query.addEventListener("input", () => {
        if (query.value.trim().length > 0) return;
        searchSeq++;
        results.replaceChildren();
        status.textContent = "";
    });

    const searchCurrentTerm = () => {
        const term = query.value.trim();
        if (term) search(term);
    };

    query.addEventListener("keydown", (event) => {
        if (event.key !== "Enter") return;
        event.preventDefault();
        // 한글 조합 중에 누른 엔터는 조합이 끝난 뒤(마지막 글자가 입력된 뒤) 검색한다
        if (event.isComposing) {
            query.addEventListener("compositionend", searchCurrentTerm, { once: true });
            return;
        }
        searchCurrentTerm();
    });

    document.addEventListener("click", (event) => {
        const control = event.target.closest("[data-music-open], [data-music-clear]");
        const form = control?.closest("[data-music-form]");
        if (!form) return;
        if (control.matches("[data-music-open]")) open(form);
        else setMusic(form, null);
    });

    // 검증 실패로 폼이 다시 그려졌을 때 이전에 고른 곡을 복원한다
    document.querySelectorAll("[data-music-form]").forEach((form) => setMusic(form, currentMusic(form)));
})();
