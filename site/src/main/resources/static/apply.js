// "Apply" does two things with one click: the ad opens in a new tab, and this page goes on to show the job as applied.
// Without this script the button still opens the ad and marks the job, only this page stays as it was.
// After "Apply" or "Hide" the next job opens with its buttons in the same place: a second click, without moving the mouse, is still for
// the job before
const opened = performance.now();
let moved = false;
let mouse = null; // the browser says where the mouse is also when it is still
document.addEventListener('mousemove', event => {
    const now = `${event.screenX} ${event.screenY}`;
    moved ||= mouse !== null && mouse !== now;
    mouse = now;
});
document.addEventListener('click', event => {
    if (!moved && event.detail > 0 && performance.now() - opened < 1500 && event.target.closest('.mark button')) {
        event.preventDefault();
        event.stopImmediatePropagation();
    }
}, true);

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
