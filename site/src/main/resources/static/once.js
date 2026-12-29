// A double click on "Log out" or on "Yes, delete everything" sends the form once: the second one would answer that the visitor is not
// logged in any more, instead of saying what happened
let sent = false;
document.addEventListener('submit', event => {
    if (sent) {
        event.preventDefault();
    }
    sent = true;
});
addEventListener('pageshow', () => sent = false);
