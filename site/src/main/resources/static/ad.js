// "Summary" and "Full ad" stay open or closed as the visitor left them, for every ad. The choice is in a cookie, so the page already
// arrives right. Without this script they open and close, but nobody remembers it.
document.addEventListener('click', event => {
    const clicked = event.target.closest('.part > summary')?.parentElement;
    if (!clicked) {
        return;
    }
    const closed = [...clicked.closest('.ad').querySelectorAll('.part')]
        .filter(part => part === clicked ? part.open : !part.open) // the click has not changed it yet
        .map(part => part.dataset.part);
    const secure = location.protocol === 'https:' ? '; Secure' : '';
    document.cookie = `closed-parts=${closed.join('.')}; Path=/; Max-Age=${365 * 24 * 3600}; SameSite=Lax${secure}`;
});

// The button to choose a place can be clicked from the middle of the ad: the places open at the top of it
document.addEventListener('toggle', event => {
    const places = event.target;
    if (!places.open || !places.matches('.many > .places')) {
        return;
    }
    const top = places.closest('.open')?.getBoundingClientRect().top ?? 0;
    if (places.getBoundingClientRect().top < top) {
        places.scrollIntoView();
    }
}, true);

// What opens over the page, a menu of the filters or the box of "Hide" without a login, closes with Esc, with a click outside, and when
// Tab goes out of it: it would cover what has the focus. Not at every change of the focus: it changes also when the mouse goes down, and
// the page would move before the click is finished (changeTheTop in filters.js)
const closeOver = target => {
    for (const over of document.querySelectorAll('.menu[open], .needs-login[open]')) {
        if (!over.contains(target)) {
            over.open = false;
        }
    }
};
// A click can take away its own button, like the one of a chosen city: that one was not outside
document.addEventListener('click', event => event.target.isConnected && closeOver(event.target));
document.addEventListener('keyup', event => event.key === 'Tab' && closeOver(event.target));
document.addEventListener('keydown', event => {
    const over = document.querySelector('.menu[open], .needs-login[open]');
    if (event.key === 'Escape' && over && event.target.getAttribute('aria-expanded') !== 'true') { // the cities found by the search close first (cities.js)
        over.open = false;
        over.querySelector('summary').focus();
        event.stopPropagation(); // the next Esc goes back to the list (jobs.js)
    }
}, true);
