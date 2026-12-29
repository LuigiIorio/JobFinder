// Light or dark: the button at the top right of every page. Who never clicks it follows the device, as before. A click is remembered
// in this browser (localStorage, "theme") and is never sent to JobFinder: it is in /privacy.
// The head of every page loads this file without "defer", so it runs before anything is drawn: a page never opens with the wrong
// colors, not even on a slow connection. Without this script there is no button, and the site follows the device.
const html = document.documentElement;
const deviceIsDark = matchMedia('(prefers-color-scheme: dark)');

/** What the visitor chose goes on the page, and jobfinder.css does the rest. Without a choice the device decides. */
const readTheChoice = () => {
    let saved;
    try {
        saved = localStorage.getItem('theme');
    } catch {
        return; // the browser keeps nothing for this site: a click lasts until the page changes
    }
    if (saved === 'light' || saved === 'dark') {
        html.dataset.theme = saved;
    } else {
        delete html.dataset.theme;
    }
};

const themeNow = () => html.dataset.theme ?? (deviceIsDark.matches ? 'dark' : 'light');

/** The button says what is on now to who listens to the page, and what a click does to who sees it. Then it can be shown. */
const tellTheButton = () => {
    const button = document.getElementById('theme');
    if (!button) {
        return; // the top of the page is not there yet
    }
    const dark = themeNow() === 'dark';
    button.setAttribute('aria-pressed', dark);
    button.title = dark ? 'Switch to the light theme' : 'Switch to the dark theme';
    button.hidden = false;
};

readTheChoice();

// As soon as the page is all there, before the other scripts: the button must not arrive late and move the links
document.addEventListener('readystatechange', tellTheButton);

document.addEventListener('click', event => {
    if (!event.target.closest('#theme')) {
        return;
    }
    const chosen = themeNow() === 'dark' ? 'light' : 'dark';
    html.dataset.theme = chosen;
    try {
        localStorage.setItem('theme', chosen);
    } catch {
        // not remembered: see above
    }
    tellTheButton();
});

// Without a choice the device can change while the page is open, for example in the evening
deviceIsDark.addEventListener('change', tellTheButton);

// A click in another tab changes this one too. And "back" can bring a page as it was before the click
const changedElsewhere = () => {
    readTheChoice();
    tellTheButton();
};
addEventListener('storage', event => (event.key === 'theme' || event.key === null) && changedElsewhere());
addEventListener('pageshow', event => event.persisted && changedElsewhere());
