(function() {
    // The chat page's "Model & tools" panel lists recent sessions. Scheduled (cron) runs pile up there
    // and bury real conversations. The dashboard API can leave them out (exclude_sources=cron, which
    // the desktop app uses for its own recents list), so ask for that on the one request that feeds
    // the panel: the session list sorted by recent activity. The Sessions page (order=created) and
    // any request that already filters by source are left alone.
    if (window.__hrHideCron) return;
    window.__hrHideCron = true;

    var original = window.fetch;
    if (typeof original !== 'function') return;

    function rewrite(input) {
        try {
            var raw = typeof input === 'string' ? input : (input && input.url) || String(input);
            var url = new URL(raw, location.href);
            if (url.origin !== location.origin || !/\/api\/sessions$/.test(url.pathname)) return null;
            var q = url.searchParams;
            if (q.get('order') !== 'recent') return null;
            if (q.has('source') || q.has('sources') || q.has('exclude_sources')) return null;
            q.set('exclude_sources', 'cron');
            return url.toString();
        } catch (e) {
            return null;
        }
    }

    window.fetch = function(input, init) {
        var method = ((init && init.method) || (input && input.method) || 'GET').toUpperCase();
        if (method === 'GET') {
            var next = rewrite(input);
            if (next) {
                // A Request keeps its headers/credentials; copy it onto the new URL.
                input = typeof input === 'string' ? next : new Request(next, input);
            }
        }
        return original.call(this, input, init);
    };
})();
