// A click on a card opens the ad next to the list, and the page is not loaded again. The address changes, so the link can be sent
// to somebody and "back" works. Without this script, and on a narrow screen, a card opens the page of the ad.
const list = document.getElementById('list');
const open = document.getElementById('open');
const twoColumns = matchMedia('(min-width: 60rem)');
const LIST_TITLE = 'JobFinder - Developer jobs in Europe'; // the one of results.html
let asked = 0;
let onItsWay = null;

const cards = () => [...list.querySelectorAll('a[data-job]')];

const choose = id => {
    for (const card of cards()) {
        if (card.dataset.job === id) {
            card.setAttribute('aria-current', 'true');
        } else {
            card.removeAttribute('aria-current');
        }
    }
};

/** @return false if the ad could not be opened here, or if another one was asked in the meantime */
const show = async id => {
    const mine = ++asked;
    choose(id);
    open.inert = true; // until the new ad arrives, "Hide" and "Apply" here are the ones of the old ad
    onItsWay?.abort(); // an answer that nobody reads would keep its connection, and the browser has only a few
    onItsWay = new AbortController();
    const answer = await fetch(`/postings/${id}/panel${new URL(list.dataset.list, location).search}`, {signal: onItsWay.signal}).catch(() => null);
    if (mine !== asked) {
        return false;
    }
    if (!answer || !answer.ok) {
        location.assign(`/postings/${id}`);
        return false;
    }
    const ad = await answer.text().catch(() => null);
    if (mine !== asked) {
        return false;
    }
    if (ad === null) {
        location.assign(`/postings/${id}`);
        return false;
    }
    open.innerHTML = ad;
    open.inert = false;
    open.scrollTop = 0;
    document.title = `${open.querySelector('[data-title]').dataset.title} - JobFinder`;
    return true;
};

const addressOf = id => {
    const address = new URL(list.dataset.list, location);
    address.searchParams.set('job', id);
    return address;
};

list.addEventListener('click', async event => {
    if (event.target.closest('.age')) { // it is over the link of the card, to show the whole date
        event.target.closest('.card').querySelector('a[data-job]').click();
        return;
    }
    const card = event.target.closest('a[data-job]');
    if (!card || !twoColumns.matches || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) {
        return;
    }
    event.preventDefault();
    const id = card.dataset.job;
    const another = new URL(location).searchParams.get('job') !== id;
    if (another) {
        history.pushState(null, '', addressOf(id));
    }
    if (!await show(id)) {
        return;
    }
    if (another) {
        document.dispatchEvent(new Event('ad-opened')); // seen.js counts it
    }
    if (event.detail === 0) { // from the keyboard: the reader goes on in the ad
        open.querySelector('h2').focus({preventScroll: true});
    }
});

// The arrows go from one card to the other, Esc goes back from the ad to its card
list.addEventListener('keydown', event => {
    const all = cards();
    const next = all.indexOf(document.activeElement) + {ArrowDown: 1, ArrowUp: -1}[event.key];
    if (all.includes(document.activeElement) && all[next]) {
        event.preventDefault();
        all[next].focus();
    }
});
open.addEventListener('keydown', event => {
    if (event.key === 'Escape') {
        list.querySelector('[aria-current="true"]')?.focus();
    }
});

// What the list shows, whatever ad is open and in whatever order the address says it
const listOf = address => {
    const parameters = new URL(address, location).searchParams;
    ['job', 'marked', 'expired'].forEach(name => parameters.delete(name));
    parameters.delete('where', 'EVERYWHERE');
    parameters.sort();
    return parameters.toString();
};

// The saved filters are the last ones chosen in any tab. From now on this tab keeps the ones it shows, also after "reload".
// A list with an address of its own (/jobs/berlin) has always the same ones, and its address is good to share as it is
if (location.pathname === '/' && !new URL(location).searchParams.has('where') && !document.getElementById('clear').hidden) {
    const id = new URL(location).searchParams.get('job');
    history.replaceState(null, '', id ? addressOf(id) : list.dataset.list);
}

// A list with an address of its own (/jobs/berlin) does not say its filters there. Null as soon as the list is another one
let ownPage = location.pathname === '/' ? null : {path: location.pathname, title: document.title};

addEventListener('popstate', async () => {
    const backToOwnPage = ownPage !== null && location.pathname === ownPage.path;
    if (!backToOwnPage && (location.pathname !== '/' || listOf(location) !== listOf(list.dataset.list))) { // the filters have changed since then
        location.reload();
        return;
    }
    const chosen = new URL(location).searchParams.get('job');
    const id = chosen ?? cards()[0]?.dataset.job;
    if (id && await show(id) && (backToOwnPage || !chosen)) { // the first ad opened on its own: the page is still the list
        document.title = backToOwnPage ? ownPage.title : LIST_TITLE;
    }
});

// The open ad, or the line to undo a "Hide", can be far down in the list: only the list scrolls, not the page
const start = list.querySelector('.just-marked') ?? list.querySelector('[aria-current="true"]')?.closest('.card');
if (start && start.offsetTop + start.offsetHeight > list.offsetTop + list.clientHeight) {
    list.scrollTop = start.offsetTop - list.offsetTop - list.clientHeight / 3;
}
const linked = new URL(location).searchParams.get('job');
if (linked && !twoColumns.matches) {
    location.replace(`/postings/${linked}`);
}

// With other filters the first ad of the new list is open: one asked before them, still arriving, must not take its place
document.addEventListener('list-changed', () => {
    ownPage = null;
    asked++;
    onItsWay?.abort();
    open.inert = false;
});
