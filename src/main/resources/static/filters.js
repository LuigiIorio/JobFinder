// The menu "More languages": a search, and a chosen language goes up with the ones always in sight.
// Without this script the menu shows all the languages, and the chosen ones go up when the filters are saved.
const search = document.getElementById('find-language');
const menu = document.getElementById('more-languages');

const find = () => {
    const text = search.value.trim().toLowerCase();
    let found = 0;
    for (const label of menu.children) {
        label.hidden = !label.textContent.trim().toLowerCase().includes(text);
        found += label.hidden ? 0 : 1;
    }
    document.getElementById('no-language').textContent = found ? '' : 'No other language with this name';
};

search.hidden = false;
search.addEventListener('input', find);
search.addEventListener('keydown', event => {
    if (event.key === 'Enter') { // it would save the filters
        event.preventDefault();
    }
});
menu.addEventListener('change', event => {
    document.getElementById('languages').append(event.target.closest('label'));
    event.target.focus({preventScroll: true});
    search.value = '';
    find();
});
