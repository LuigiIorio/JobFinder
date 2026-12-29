// A double click on "Log out", "Yes, delete everything" or "Send" sends the form once: the second one would answer that the visitor is not
// logged in any more, instead of saying what happened, or send the message again
let sent = false;
document.addEventListener('submit', event => {
    if (sent) {
        event.preventDefault();
    }
    sent = true;
});
addEventListener('pageshow', () => sent = false);
