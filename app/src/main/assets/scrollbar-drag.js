(function() {
    // The dashboard hides the terminal scrollbar (pointer-events: none) and turns every vertical
    // swipe into a scroll, so the thumb on the right edge can't be dragged by touch. Take over
    // touches that start on that strip and move the terminal with synthetic wheel events,
    // steering until the thumb sits under the finger.
    if (window.__hrScrollbarDrag) return;
    window.__hrScrollbarDrag = true;

    var GRAB = 18; // CSS px of slack around the thumb strip, so a thumb is easy to hit.
    var drag = null;

    function parts(target) {
        var host = target && target.closest ? target.closest('.xterm-scrollable-element') : null;
        if (!host) return null;
        var bar = host.querySelector('.scrollbar.vertical');
        var thumb = bar && bar.querySelector('.slider');
        return thumb ? {host: host, bar: bar, thumb: thumb} : null;
    }

    function hit(p, x, y) {
        var b = p.bar.getBoundingClientRect();
        var t = p.thumb.getBoundingClientRect();
        if (b.height <= 0 || t.height <= 0 || t.height >= b.height - 1) return false; // nothing to scroll
        return x >= b.left - GRAB && x <= b.right + GRAB && y >= b.top && y <= b.bottom;
    }

    // Wheel events must go to .xterm-viewport; other targets also reach the terminal app's own handler.
    function wheel(p, dy) {
        var v = p.host.querySelector('.xterm-viewport') || p.host;
        var r = v.getBoundingClientRect();
        v.dispatchEvent(new WheelEvent('wheel', {
            deltaY: dy, deltaMode: 0, bubbles: true, cancelable: true,
            clientX: r.left + 20, clientY: r.top + r.height / 2
        }));
    }

    function thumbTop(p) {
        return p.thumb.getBoundingClientRect().top - p.bar.getBoundingClientRect().top;
    }

    // Move the thumb toward `want` (a top offset in px). The wheel-to-thumb gain depends on the
    // terminal's size and history, so it is learned from each step instead of assumed.
    function follow(want) {
        var p = drag.p;
        var max = p.bar.getBoundingClientRect().height - p.thumb.getBoundingClientRect().height;
        want = Math.max(0, Math.min(max, want));
        for (var i = 0; i < 5; i++) {
            var before = thumbTop(p);
            var err = want - before;
            if (Math.abs(err) < 1) return;
            var dy = err / drag.gain;
            wheel(p, dy);
            var moved = thumbTop(p) - before;
            if (Math.abs(moved) < 0.01) return; // at an end of the range
            var gain = moved / dy;
            if (gain > 0 && isFinite(gain)) drag.gain = gain;
        }
    }

    window.addEventListener('touchstart', function(e) {
        if (e.touches.length !== 1) return;
        var touch = e.touches[0];
        var p = parts(e.target);
        if (!p || !hit(p, touch.clientX, touch.clientY)) return;
        var b = p.bar.getBoundingClientRect();
        var t = p.thumb.getBoundingClientRect();
        var onThumb = touch.clientY >= t.top - GRAB && touch.clientY <= t.bottom + GRAB;
        // Touching the track jumps the thumb under the finger; touching the thumb keeps its offset.
        drag = {p: p, gain: 0.1, grab: onThumb ? touch.clientY - t.top : t.height / 2, id: touch.identifier};
        e.preventDefault();
        e.stopImmediatePropagation();
        follow(touch.clientY - drag.grab - b.top);
    }, {capture: true, passive: false});

    window.addEventListener('touchmove', function(e) {
        if (!drag) return;
        for (var i = 0; i < e.touches.length; i++) {
            if (e.touches[i].identifier !== drag.id) continue;
            e.preventDefault();
            e.stopImmediatePropagation();
            var b = drag.p.bar.getBoundingClientRect();
            follow(e.touches[i].clientY - drag.grab - b.top);
            return;
        }
    }, {capture: true, passive: false});

    function end(e) {
        if (!drag) return;
        e.preventDefault();
        e.stopImmediatePropagation();
        drag = null;
    }
    window.addEventListener('touchend', end, {capture: true, passive: false});
    window.addEventListener('touchcancel', end, {capture: true, passive: false});
})();
