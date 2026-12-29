// Says to JobFinder that a page was opened, that an ad was opened next to the list, or that "Apply" was clicked, to count the visits.
// No cookie, no number for the visitor, no other company. If this fails nothing happens. What is saved is in /privacy.
const seen = what => {
    try {
        // Written by the private page with the numbers, so my own visits are not counted. A browser guided by a program is not a visitor
        if (localStorage.getItem('not-counted') || navigator.webdriver) {
            return;
        }
    } catch {
        // The browser keeps nothing for this site: it is counted
    }
    const before = document.referrer ? new URL(document.referrer).hostname : '';
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone ?? '';
    navigator.sendBeacon('/seen', new URLSearchParams({...what, from: before, zone}));
};

const pageOpened = () => {
    // The page of an ad, or the list with an ad chosen by a link from outside. Without a link the first ad opens on its own: not counted
    const linked = new URL(location).searchParams.has('job') && matchMedia('(min-width: 60rem)').matches
        && !(document.referrer && new URL(document.referrer).hostname === location.hostname);
    seen({page: true, ad: /^\/postings\/\d+$/.test(location.pathname) || linked});
};

// Some browsers prepare a page before the click: it counts only if it is really opened
if (document.prerendering) {
    document.addEventListener('prerenderingchange', pageOpened, {once: true});
} else {
    pageOpened();
}

document.addEventListener('ad-opened', () => seen({ad: true}));

// Without a login "Apply" is a link, also opened with the middle button. With a login it is the button of a form
const applyLink = event => {
    if (event.target.closest('a[data-apply]')) {
        seen({apply: true});
    }
};
document.addEventListener('click', applyLink);
document.addEventListener('auxclick', event => event.button === 1 && applyLink(event));
document.addEventListener('submit', event => {
    if (event.submitter?.dataset.ad && !event.defaultPrevented) { // apply.js stops a double click
        seen({apply: true});
    }
});
