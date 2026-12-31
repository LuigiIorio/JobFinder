// Says to JobFinder that a page was opened, that an ad was opened next to the list, that a filter was changed, or that
// "Apply" was clicked, to count the visits.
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

// ["cities:Berlin", "levels:JUNIOR"]
const chosenIn = address => [...new URL(address, location).searchParams].filter(([kind]) => !['where', 'days', 'more', 'page'].includes(kind))
    .flatMap(([kind, values]) => values.split(',').map(value => `${kind}:${value}`)).sort();

// With "Last 24 hours" or "Last 7 days" an empty list only says that nothing is new: it does not count as a search that finds nothing
document.addEventListener('searched', event => {
    const before = chosenIn(event.detail.before);
    const now = chosenIn(event.detail.now);
    if (before.join() === now.join()) { // "Some cities" without a city yet
        return;
    }
    const {days, ...filters} = Object.fromEntries(new URL(event.detail.now, location).searchParams);
    seen({...filters, search: true, chosen: now.filter(filter => !before.includes(filter)), nothing: !days && document.querySelector('#list .empty') !== null});
});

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
