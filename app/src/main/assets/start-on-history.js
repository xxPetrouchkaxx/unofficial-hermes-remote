(function() {
    // The app opens <server>/sessions?hr=history. The dashboard shows the Sessions page's Overview tab first and
    // keeps the tab only in memory (no URL), so switch to History once, then drop the marker so a reload or a
    // later visit to Sessions behaves as usual. The tab labels are translated, so pick the control by shape:
    // a two-option radio group on the page, History being the second option.
    if (location.pathname.replace(/\/+$/, '') !== '/sessions') return;
    var params = new URLSearchParams(location.search);
    if (params.get('hr') !== 'history') return;
    if (window.__hrStartHistory) return;
    window.__hrStartHistory = true;

    function clean() {
        try {
            params.delete('hr');
            var q = params.toString();
            history.replaceState(history.state, '', location.pathname + (q ? '?' + q : '') + location.hash);
        } catch (e) { /* the marker is harmless if it stays */ }
    }

    function tryClick() {
        var groups = document.querySelectorAll('[role="radiogroup"]');
        for (var i = 0; i < groups.length; i++) {
            var radios = groups[i].querySelectorAll('[role="radio"]');
            if (radios.length !== 2) continue;
            if (radios[1].getAttribute('aria-checked') !== 'true') radios[1].click();
            return true;
        }
        return false;
    }

    var tries = 0;
    var timer = setInterval(function() {
        tries++;
        if (tryClick() || tries > 100) {   // the page renders asynchronously; give up after ~10 s
            clearInterval(timer);
            clean();
        }
    }, 100);
})();
