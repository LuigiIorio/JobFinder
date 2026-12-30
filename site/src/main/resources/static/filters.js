// The list changes as soon as a filter is chosen. Without this script there is a button.
const filters = document.getElementById('filters');
let updating = false;
let changedAgain = false;
let topOfThePage = null;
let period = -1; // "All", "Last 24 hours" or "Last 7 days", clicked while the list was changing

// Everything in the page that has the filters in its address, or shows them. ListPagesTest fails if something is missing here: its links
// would bring back the filters of before
const CHANGES = ['count', 'period', 'unsure', 'list', 'open', 'places-chosen', 'languages-chosen', 'relocation-chosen'];

// The example of the first visit goes away with the first filter. Not while a menu is open: it would move away from under the mouse
const changeTheTop = () => {
    if (topOfThePage && !filters.querySelector('.menu[open]')) {
        document.getElementById('welcome').replaceChildren(...topOfThePage.getElementById('welcome').childNodes);
        document.getElementById('difference').className = topOfThePage.getElementById('difference').className;
        topOfThePage = null;
    }
};
filters.addEventListener('toggle', changeTheTop, true);

// The X closes it without loading the page again
document.getElementById('close-welcome')?.addEventListener('submit', async event => {
    event.preventDefault();
    const form = event.target;
    const answer = await fetch(form.action, {method: 'POST', body: new URLSearchParams(new FormData(form))}).catch(() => null);
    if (!answer || !answer.ok) {
        form.submit();
        return;
    }
    topOfThePage = new DOMParser().parseFromString(await answer.text(), 'text/html');
    changeTheTop();
    filters.querySelector('summary').focus({preventScroll: true});
});

const update = async () => {
    if (updating) { // one at a time, or an old answer could arrive after a new one
        changedAgain = true;
        return;
    }
    updating = true;
    const before = document.getElementById('list').dataset.list;
    try {
        do {
            changedAgain = false;
            const answer = await fetch(filters.action, {method: 'POST', body: new URLSearchParams(new FormData(filters))});
            if (!answer.ok || new URL(answer.url).searchParams.has('expired')) {
                location.assign(answer.ok ? answer.url : '/');
                return;
            }
            const page = new DOMParser().parseFromString(await answer.text(), 'text/html');
            if (changedAgain) {
                continue;
            }
            for (const id of CHANGES) {
                document.getElementById(id).replaceChildren(...page.getElementById(id).childNodes);
            }
            document.dispatchEvent(new Event('list-changed')); // jobs.js stops the ad that was arriving
            topOfThePage = page;
            changeTheTop();
            document.getElementById('list').dataset.list = page.getElementById('list').dataset.list;
            document.getElementById('clear').hidden = page.getElementById('clear').hidden;
            document.getElementById('list').scrollTop = 0;
            document.getElementById('open').scrollTop = 0;
            history.replaceState(null, '', answer.url);
            document.title = page.title;
            document.dispatchEvent(new CustomEvent('searched', {detail: {before, now: document.getElementById('list').dataset.list}})); // seen.js counts it
        } while (changedAgain);
    } catch { // no connection: the browser says it better than we can
        filters.submit();
    } finally {
        updating = false;
    }
    if (period >= 0) {
        document.querySelectorAll('#period a')[period].click();
        period = -1;
    }
};

// Until the new list is here, these links still have the filters of before: the period waits for it, the others are about a list that goes away
document.addEventListener('click', event => {
    const link = event.target.closest('#period a, #unsure a, .pages a');
    if (updating && link) {
        event.preventDefault();
        period = [...document.querySelectorAll('#period a')].indexOf(link);
    }
});

filters.addEventListener('change', event => {
    if (event.target.name) { // not the search of a language
        update();
    }
});

// An open menu closes with Esc, or with a click outside. The box of "Hide" without a login too
document.addEventListener('keydown', event => {
    const menu = filters.querySelector('.menu[open]');
    if (event.key === 'Escape' && menu) {
        menu.open = false;
        menu.querySelector('summary').focus();
        event.stopImmediatePropagation();
    }
});
document.addEventListener('click', event => {
    for (const menu of document.querySelectorAll('.menu[open], .needs-login[open]')) {
        if (!menu.contains(event.target)) {
            menu.open = false;
        }
    }
});

// "More languages": a search, and a chosen language goes up with the ones always in sight
const search = document.getElementById('find-language');
const others = document.getElementById('more-languages');

const find = () => {
    const text = search.value.trim().toLowerCase();
    let found = 0;
    for (const label of others.children) {
        label.hidden = !label.textContent.trim().toLowerCase().includes(text);
        found += label.hidden ? 0 : 1;
    }
    document.getElementById('no-language').textContent = found ? '' : 'No other language with this name';
};

search.hidden = false;
search.addEventListener('input', find);
search.addEventListener('keydown', event => {
    if (event.key === 'Enter') { // it would send the filters
        event.preventDefault();
    }
});
others.addEventListener('change', event => {
    document.getElementById('languages').append(event.target.closest('label'));
    event.target.focus({preventScroll: true});
    search.value = '';
    find();
});
