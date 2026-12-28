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
