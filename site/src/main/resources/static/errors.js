// Tells JobFinder when one of its own scripts breaks, or when it answers with an error instead of a script or the style: the visitor sees a button
// that does nothing, and without this nobody would know. It says only what broke and on which page, nothing about the visitor (/privacy).
// It is the first script of every page, so it hears the others.
const alreadySaid = new Set(); // a script can break at every move of the mouse
const broken = (what, file, line = 0) => {
    const ours = new URL(file, location).origin === location.origin; // not the extensions of the browser
    if (ours && !alreadySaid.has(file + line)) {
        alreadySaid.add(file + line);
        navigator.sendBeacon('/script-error', new URLSearchParams({what, file: new URL(file, location).pathname, line, page: location.pathname}));
    }
};

addEventListener('error', event => {
    const file = event.target.src ?? event.target.href;
    if (event.target === window) {
        event.filename && broken(event.message, event.filename, event.lineno);
    } else if (file && event.target.matches('script, link[rel="stylesheet"]')) {
        // Asked again: a bad connection, or a program of the visitor that blocks it, is not a mistake of the site
        fetch(file, {cache: 'no-store'}).then(answer => answer.ok || broken(`The answer is ${answer.status}`, file)).catch(() => null);
    }
}, true);

// The same, inside something that waits for an answer
addEventListener('unhandledrejection', event => {
    const place = /(https?:\/\/\S+?):(\d+):\d+/.exec(event.reason?.stack ?? '');
    if (place) {
        broken(String(event.reason), place[1], place[2]);
    }
});
