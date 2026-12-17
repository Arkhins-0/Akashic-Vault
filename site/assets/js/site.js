// Shared behaviour for every page: the mobile menu and the header border on scroll.
(function () {
  "use strict";

  var toggle = document.querySelector(".menu-toggle");
  var links = document.getElementById("nav-links");
  if (toggle && links) {
    toggle.addEventListener("click", function () {
      var open = links.classList.toggle("open");
      toggle.setAttribute("aria-expanded", String(open));
    });
    links.addEventListener("click", function (e) {
      if (e.target.closest("a")) {
        links.classList.remove("open");
        toggle.setAttribute("aria-expanded", "false");
      }
    });
  }

  var header = document.querySelector(".site-header");
  if (header) {
    var onScroll = function () { header.classList.toggle("scrolled", window.scrollY > 8); };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
  }

  // 3D carousels: the picked screen in front, neighbours turned away. They turn by themselves
  // while on screen, until the visitor picks one; arrows, dots, a swipe or a tap on a side screen.
  var still = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  document.querySelectorAll("[data-ring]").forEach(function (ring) {
    var items = Array.prototype.slice.call(ring.querySelectorAll(".ring-item"));
    var n = items.length, at = 0, timer = null, held = false, seen = false;
    var dots = ring.querySelector(".ring-dots");
    var dotButtons = items.map(function (it, k) {
      var b = document.createElement("button");
      b.type = "button";
      b.setAttribute("aria-label", "Show " + (it.getAttribute("alt") || "screen " + (k + 1)));
      b.addEventListener("click", function () { pick(k); });
      if (dots) dots.appendChild(b);
      return b;
    });
    function show(i) {
      at = (i % n + n) % n;
      items.forEach(function (it, k) {
        var d = k - at;
        if (d > n / 2) d -= n;
        if (d < -n / 2) d += n;
        it.style.setProperty("--d", d);
        it.style.setProperty("--a", Math.abs(d));
        it.toggleAttribute("data-far", Math.abs(d) > 2);
        it.toggleAttribute("data-front", d === 0);
      });
      dotButtons.forEach(function (b, k) { b.setAttribute("aria-current", String(k === at)); });
      ring.dispatchEvent(new CustomEvent("ring:show", { detail: at }));
    }
    function stop() { if (timer) { clearInterval(timer); timer = null; } }
    function play() {
      stop();
      if (still || held || !seen || n < 2) return;
      timer = setInterval(function () { show(at + 1); }, 3600);
    }
    function pick(i) { held = true; stop(); show(i); }
    ring.ringPick = pick;
    items.forEach(function (it, k) { it.addEventListener("click", function () { if (k !== at) pick(k); }); });
    var prev = ring.querySelector("[data-prev]"), next = ring.querySelector("[data-next]");
    if (prev) prev.addEventListener("click", function () { pick(at - 1); });
    if (next) next.addEventListener("click", function () { pick(at + 1); });
    var x0 = null;
    ring.addEventListener("pointerdown", function (e) { x0 = e.clientX; });
    ring.addEventListener("pointerup", function (e) {
      if (x0 === null) return;
      var dx = e.clientX - x0; x0 = null;
      if (Math.abs(dx) > 40) pick(at + (dx < 0 ? 1 : -1));
    });
    ring.addEventListener("mouseenter", stop);
    ring.addEventListener("mouseleave", play);
    if ("IntersectionObserver" in window) {
      new IntersectionObserver(function (entries) {
        seen = entries[0].isIntersecting;
        if (seen) play(); else stop();
      }, { threshold: 0.35 }).observe(ring);
    }
    show(0);
  });

  // What it keeps: the list and its carousel move together.
  var tour = document.getElementById("tour-ring");
  var stops = Array.prototype.slice.call(document.querySelectorAll(".stop"));
  if (tour) {
    stops.forEach(function (stop, k) {
      stop.addEventListener("click", function () { if (tour.ringPick) tour.ringPick(k); });
    });
    tour.addEventListener("ring:show", function (e) {
      stops.forEach(function (s, k) { s.setAttribute("aria-pressed", String(k === e.detail)); });
    });
  }
})();
