(function() {
    // xterm.js assumes an IME composition starts at the END of its hidden textarea and, when the
    // composition ends, sends everything after the old end of the text. The dashboard never empties
    // that textarea, so after the cursor is moved into the middle of the prompt (Gboard's arrow
    // keys) the inserted text is cut at the wrong place and arrives scrambled, e.g. inserting "な"
    // into "あか|さた" sent "た" then "な". Empty the textarea once each composition is finished so
    // every composition starts from a clean slate.
    if (window.__hrImeClear) return;
    window.__hrImeClear = true;

    var composing = false;
    var timer = null;

    function isTerminalInput(el) {
        return !!el && el.classList && el.classList.contains('xterm-helper-textarea');
    }

    document.addEventListener('compositionstart', function(e) {
        if (!isTerminalInput(e.target)) return;
        composing = true;
        clearTimeout(timer);
    }, true);

    document.addEventListener('compositionend', function(e) {
        var ta = e.target;
        if (!isTerminalInput(ta)) return;
        composing = false;
        clearTimeout(timer);
        // xterm reads the textarea from its own timeout(0); clear well after that.
        timer = setTimeout(function() {
            if (!composing && ta.value !== '') ta.value = '';
        }, 60);
    }, true);
})();
