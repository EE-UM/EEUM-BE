// 이음 공개 웹 눈 내리는 효과.
// - 본문 위에 캔버스 한 장을 덮어 그린다. 클릭·스크롤은 통과하고, 상단/하단 바와 바텀시트보다는 아래에 있다(web.css .snow).
// - 배경이 밝은 아이보리라 흰 눈이 묻히므로 옅은 푸른 회색으로 그린다.
// - '동작 줄이기'를 켠 이용자에게는 보이지 않는다. 탭이 숨겨지면 requestAnimationFrame 이 알아서 멈춘다.
(() => {
    const reduced = window.matchMedia("(prefers-reduced-motion: reduce)");
    const canvas = document.createElement("canvas");
    const ctx = canvas.getContext("2d");
    if (!ctx) return;
    canvas.className = "snow";
    canvas.setAttribute("aria-hidden", "true");

    const AREA_PER_FLAKE = 9000; // 이 면적(px²)마다 눈송이 하나
    const MAX_FLAKES = 120;
    let width = 0;
    let height = 0;
    let flakes = [];
    let frame = 0;
    let last = 0;

    const createFlake = () => {
        const depth = Math.random(); // 0: 멀리(작고 느림) ~ 1: 가까이(크고 빠름)
        return {
            x: Math.random() * width,
            y: Math.random() * height,
            radius: 1.2 + depth * 2.3,
            speed: 22 + depth * 38, // px/초
            sway: 6 + Math.random() * 14,
            phase: Math.random() * Math.PI * 2,
            alpha: 0.35 + depth * 0.4,
        };
    };

    const resize = () => {
        const ratio = Math.min(window.devicePixelRatio || 1, 2);
        const nextWidth = window.innerWidth;
        const nextHeight = window.innerHeight;
        // 화면 크기가 바뀌어도 내리던 눈이 한쪽에 몰리지 않게 위치를 비율대로 옮긴다
        flakes.forEach((flake) => {
            flake.x *= nextWidth / (width || nextWidth);
            flake.y *= nextHeight / (height || nextHeight);
        });
        width = nextWidth;
        height = nextHeight;
        canvas.width = Math.round(width * ratio);
        canvas.height = Math.round(height * ratio);
        ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
        ctx.fillStyle = "#A9BACD";
        const count = Math.min(MAX_FLAKES, Math.round((width * height) / AREA_PER_FLAKE));
        flakes.length = Math.min(flakes.length, count);
        while (flakes.length < count) flakes.push(createFlake());
    };

    const draw = (now) => {
        const elapsed = Math.min((now - last) / 1000, 0.05); // 탭 복귀 직후 한꺼번에 떨어지지 않게 제한
        last = now;
        ctx.clearRect(0, 0, width, height);
        flakes.forEach((flake) => {
            flake.y += flake.speed * elapsed;
            flake.phase += elapsed * 0.8;
            if (flake.y > height + flake.radius) {
                flake.y = -flake.radius;
                flake.x = Math.random() * width;
            }
            ctx.globalAlpha = flake.alpha;
            ctx.beginPath();
            ctx.arc(flake.x + Math.sin(flake.phase) * flake.sway, flake.y, flake.radius, 0, Math.PI * 2);
            ctx.fill();
        });
        frame = requestAnimationFrame(draw);
    };

    const sync = () => {
        cancelAnimationFrame(frame);
        if (reduced.matches) {
            canvas.remove();
            return;
        }
        document.body.append(canvas);
        resize();
        last = performance.now();
        frame = requestAnimationFrame(draw);
    };

    window.addEventListener("resize", resize);
    reduced.addEventListener?.("change", sync);
    sync();
})();
