// "Apply" does two things with one click: the ad opens in a new tab, and this page goes on to show the job as applied.
// Without this script the button still opens the ad and marks the job, only this page stays as it was.
document.addEventListener('submit', event => {
    const button = event.submitter;
    if (!button || !button.dataset.ad) {
        return;
    }
    if (event.target.dataset.sent) { // a double click must not open the ad twice
        event.preventDefault();
        return;
    }
    event.target.dataset.sent = 'yes';
    window.open(button.dataset.ad, '_blank', 'noopener');
    button.removeAttribute('formaction');
    button.removeAttribute('formtarget');
});
