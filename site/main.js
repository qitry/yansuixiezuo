(() => {
    const root = document.documentElement;
    const header = document.getElementById("site-header");
    const themeToggle = document.getElementById("theme-toggle");
    const menuToggle = document.getElementById("menu-toggle");
    const nav = document.getElementById("nav");
    const themeMeta = document.querySelector('meta[name="theme-color"]');

    const syncThemeUi = (theme) => {
        const dark = theme === "dark";
        root.dataset.theme = theme;
        if (themeMeta) themeMeta.setAttribute("content", dark ? "#171b18" : "#f6f4ee");
        if (themeToggle) {
            themeToggle.setAttribute("aria-label", dark ? "切换浅色主题" : "切换深色主题");
            themeToggle.setAttribute("title", dark ? "切换浅色主题" : "切换深色主题");
        }
        try {
            localStorage.setItem("ys-theme", theme);
        } catch (error) {
            // Private browsing can refuse storage; the theme still applies for this page.
        }
    };

    syncThemeUi(root.dataset.theme === "dark" ? "dark" : "light");

    themeToggle?.addEventListener("click", () => {
        syncThemeUi(root.dataset.theme === "dark" ? "light" : "dark");
    });

    const closeMenu = () => {
        nav?.classList.remove("open");
        menuToggle?.setAttribute("aria-expanded", "false");
        menuToggle?.setAttribute("aria-label", "打开菜单");
    };

    menuToggle?.addEventListener("click", () => {
        const open = nav?.classList.toggle("open") ?? false;
        menuToggle.setAttribute("aria-expanded", String(open));
        menuToggle.setAttribute("aria-label", open ? "关闭菜单" : "打开菜单");
    });

    nav?.querySelectorAll("a").forEach((link) => {
        link.addEventListener("click", closeMenu);
    });

    document.addEventListener("click", (event) => {
        if (!nav || !menuToggle) return;
        if (!nav.contains(event.target) && !menuToggle.contains(event.target)) {
            closeMenu();
        }
    });

    const onScroll = () => {
        header?.classList.toggle("is-scrolled", window.scrollY > 8);
    };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });

    const reveals = document.querySelectorAll(".reveal");
    const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if ("IntersectionObserver" in window && !reduceMotion) {
        const observer = new IntersectionObserver((entries) => {
            entries.forEach((entry) => {
                if (entry.isIntersecting) {
                    entry.target.classList.add("is-visible");
                    observer.unobserve(entry.target);
                }
            });
        }, { threshold: 0.12, rootMargin: "0px 0px -8% 0px" });
        reveals.forEach((element) => observer.observe(element));
        // A safety net for a missed intersection (an anchor jump, a very short viewport,
        // or a browser that reports no scroll): never leave the page's content invisible.
        window.setTimeout(() => {
            reveals.forEach((element) => element.classList.add("is-visible"));
        }, 1800);
    } else {
        reveals.forEach((element) => element.classList.add("is-visible"));
    }
})();
