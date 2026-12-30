// The search of a city in "Where". The chosen cities are always the ticked boxes named "cities", the same ones that the form sends without
// this script: the search ticks them, and the chips under it only show which ones are ticked.
const cityField = document.getElementById('find-city');
const foundCities = document.getElementById('found-cities');
const chips = document.getElementById('chosen-cities');
const noCity = document.getElementById('no-city'); // no city with open jobs has this name
const wrongName = document.getElementById('wrong-name');
const noJobs = document.getElementById('no-jobs'); // the name is right
const noCities = document.getElementById('no-cities'); // the server did not answer
const sameCity = document.getElementById('same-city');
const otherCities = document.getElementById('other-cities');
const someCities = document.getElementById('where-cities');
const whereMenu = cityField.closest('.menu');
const MOST_FOUND = 8;
const AFTER_THE_LAST_LETTER = 300; // milliseconds: while a name is half written it is not a wrong one

let openCities = null; // the ones with open jobs, null until they are here
let loadingCities = false;
let found = [];
let active = 0; // the one that Enter chooses
let nextQuestion = null;

// Letters that are not a letter with an accent for Unicode. The server has the same ones (PlainName)
const LETTERS = {ß: 'ss', æ: 'ae', œ: 'oe', ø: 'o', đ: 'd', ð: 'd', þ: 'th', ł: 'l', ı: 'i', ħ: 'h'};

/** "Łódź" is "lodz", "Cluj-Napoca, Romania" is "cluj napoca romania". */
const plain = text => text.toLowerCase().normalize('NFKD').replace(/\p{M}/gu, '').replace(/[ßæœøđðþłıħ]/g, letter => LETTERS[letter])
    .replace(/[^\p{L}\p{N}]+/gu, ' ').trim();

const say = text => document.getElementById('city-said').textContent = text;

const cityBoxes = () => [...filters.querySelectorAll('input[name=cities]')];

const chosenCities = () => someCities.checked ? cityBoxes().filter(box => box.checked) : [];

/** @param places the city with its region and country, and without the region: people do not know that they need it */
const readable = ({key, name}) => {
    const parts = name.split(', ');
    return {key, name, places: [plain(name), plain(`${parts[0]} ${parts.at(-1)}`)], length: plain(parts[0]).length};
};

/** Where in the name of the city a word starts like this text, -1 if none does. The country can follow, but it is not enough. */
const foundAt = (city, text) => {
    const at = city.places.map(place => ` ${place}`.indexOf(` ${text}`)).filter(start => start >= 0 && start < city.length);
    return at.length ? Math.min(...at) : -1;
};

const makeActive = index => {
    active = index;
    [...foundCities.children].forEach((option, i) => option.setAttribute('aria-selected', i === index));
    cityField.setAttribute('aria-activedescendant', foundCities.children[index].id);
};

const closeFound = () => {
    foundCities.hidden = true;
    cityField.setAttribute('aria-expanded', false);
    cityField.removeAttribute('aria-activedescendant');
    whereMenu.lastElementChild.style.minHeight = '';
};

const showFound = () => {
    foundCities.replaceChildren(...found.map((city, i) => {
        const option = document.createElement('li');
        option.id = `found-city-${i}`;
        option.setAttribute('role', 'option');
        option.textContent = city.name;
        return option;
    }));
    foundCities.hidden = false;
    foundCities.scrollTop = 0;
    // They open over the rest of the menu, that can be too low for them
    whereMenu.lastElementChild.style.minHeight = `min(${foundCities.offsetHeight}px + 4.75rem, 60vh)`;
    foundCities.scrollIntoView({block: 'nearest'}); // on a phone they can open under the end of the screen
    cityField.setAttribute('aria-expanded', true);
    makeActive(0);
    say(found.length === 1 ? '1 city' : `${found.length} cities`);
};

/** Only who wrote a wrong name must write another one: "Gdynia" is right, there are just no jobs there. */
const showNoCity = async () => {
    const text = cityField.value;
    const answer = await fetch(`/cities/known?${new URLSearchParams({name: text})}`, {credentials: 'omit'}).catch(() => null);
    const known = answer?.ok ? await answer.json().catch(() => null) : null;
    if (cityField.value !== text) {
        return;
    }
    wrongName.hidden = known !== false; // without an answer there is only the button
    noJobs.hidden = known !== true;
    noCity.hidden = false;
    say(known === null ? '' : (known ? noJobs : wrongName).textContent);
};

/** Shows what there is for the text in the field. */
const findCities = () => {
    const text = plain(cityField.value);
    clearTimeout(nextQuestion);
    closeFound();
    noCity.hidden = true;
    sameCity.hidden = true;
    say('');
    if (!text) {
        noCities.hidden = true;
        return;
    }
    if (!openCities) { // "No city found" would be false
        loadCities();
        return;
    }
    const all = openCities.map(city => ({city, at: foundAt(city, text)})).filter(({at}) => at >= 0)
        .sort((one, other) => (one.at > 0) - (other.at > 0)).map(({city}) => city); // the others stay as they are: the most jobs first
    if (!all.length) { // "Frankfurt am Main" is only Frankfurt here
        all.push(...openCities.filter(city => text.startsWith(`${city.places[0].slice(0, city.length)} `)));
    }
    const chosen = chosenCities();
    found = all.filter(city => !chosen.some(box => box.value === city.key)).slice(0, MOST_FOUND);
    if (found.length) {
        showFound();
    } else if (all.length) {
        sameCity.textContent = `${all[0].name} is already chosen.`;
        sameCity.hidden = false;
        say(sameCity.textContent);
    } else {
        nextQuestion = setTimeout(showNoCity, AFTER_THE_LAST_LETTER);
    }
};

const loadCities = async () => {
    if (openCities || loadingCities) {
        return;
    }
    loadingCities = true;
    try {
        // The same for everybody. And while a new version goes online, an old copy that does not have them would make the browser ask for a password
        const answer = await fetch('/cities', {credentials: 'omit'});
        openCities = answer.ok ? (await answer.json()).map(readable) : null;
    } catch {
        // No connection: the next letter tries again
    }
    loadingCities = false;
    noCities.hidden = openCities !== null || !plain(cityField.value);
    if (!noCities.hidden) {
        say(noCities.querySelector('span').textContent);
    } else if (document.activeElement === cityField) { // the text was typed before they were here
        findCities();
    }
};

const showChips = () => chips.replaceChildren(...chosenCities().map(box => {
    const chip = document.createElement('button');
    chip.type = 'button';
    chip.textContent = box.dataset.name;
    chip.setAttribute('aria-label', `Remove ${box.dataset.name}`);
    return chip;
}));

/** From here on it is like a click on the box: the list and the chips follow it. */
const tick = (box, checked) => {
    box.checked = checked;
    box.dispatchEvent(new Event('change', {bubbles: true}));
};

const newCityBox = ({key, name}) => {
    const label = document.createElement('label');
    const box = document.createElement('input');
    box.type = 'checkbox';
    box.name = 'cities';
    box.value = key;
    box.dataset.name = name;
    label.append(box, name);
    otherCities.append(label);
    return box;
};

const chooseCity = city => {
    if (!someCities.checked) {
        // The ones of before "All countries" have no chip: they must not come back on their own
        cityBoxes().forEach(box => box.checked = false);
        someCities.checked = true;
    }
    const box = cityBoxes().find(one => one.value === city.key) ?? newCityBox(city);
    tick(box, true);
    cityField.value = '';
    findCities();
    say(`${box.dataset.name} added`);
};

document.getElementById('city-search').hidden = false;
otherCities.hidden = true; // the chips show them
showChips();
filters.addEventListener('change', event => {
    if (event.target.name) { // not the text of the search: it changes when the mouse goes down on a chip, that must still be there for the click
        showChips();
    }
});

whereMenu.addEventListener('toggle', () => {
    if (whereMenu.open) {
        loadCities();
    } else {
        cityField.value = '';
        findCities();
    }
});

cityField.addEventListener('input', findCities);
cityField.addEventListener('focus', findCities);
cityField.addEventListener('blur', closeFound);
cityField.addEventListener('keydown', event => {
    const step = {ArrowDown: 1, ArrowUp: -1}[event.key];
    if (event.isComposing) { // the keys are for the letter that is being written
        return;
    }
    if (event.key === 'Enter') {
        event.preventDefault(); // it would send the filters
        if (!foundCities.hidden) {
            chooseCity(found[active]);
        }
    } else if (event.key === 'Escape' && !foundCities.hidden) {
        event.preventDefault();
        closeFound();
    } else if (step) {
        event.preventDefault();
        if (foundCities.hidden) {
            findCities();
        } else {
            makeActive((active + step + found.length) % found.length);
            foundCities.children[active].scrollIntoView({block: 'nearest'});
        }
    }
});

foundCities.addEventListener('mousedown', event => event.preventDefault()); // the field would lose the focus, and the cities close before the click
foundCities.addEventListener('click', event => {
    const option = event.target.closest('li');
    if (option) {
        chooseCity(found[[...foundCities.children].indexOf(option)]);
    }
});

chips.addEventListener('click', event => {
    const at = [...chips.children].indexOf(event.target);
    if (at < 0) {
        return;
    }
    const box = chosenCities()[at];
    tick(box, false);
    (chips.children[at] ?? chips.lastElementChild ?? cityField).focus();
    say(`${box.dataset.name} removed`);
});

noCity.querySelector('button').addEventListener('click', () => {
    cityField.value = '';
    findCities();
    tick(document.getElementById('where-countries'), true);
    filters.querySelector('input[name=countries]').focus({focusVisible: true}); // also after a click: this is where to go on
});
noCities.querySelector('button').addEventListener('click', () => cityField.focus());
