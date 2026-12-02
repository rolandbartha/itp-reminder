// Asks before a form with data-confirm is sent, for example "Delete this vehicle?". The question opens
// inside the page (#confirm-dialog in the shared footer), so it has the design, the theme and the
// language of the page, which the browser's own confirm() box does not.
// The texts are in attributes, so translated text cannot break the script:
//   data-confirm       the question
//   data-confirm-item  what the question is about, for example the plate (optional)
// The button that says yes has the text of the form's own button ("Delete", "Disable 2FA").
(function () {
    // The shared footer has the dialog on every page that loads this script
    const dialog = document.getElementById('confirm-dialog')!;
    const question = document.getElementById('confirm-question')!;
    const item = document.getElementById('confirm-item')!;
    const yes = dialog.querySelector<HTMLButtonElement>('[data-confirm-yes]')!;
    const cancel = dialog.querySelector<HTMLButtonElement>('[data-bs-dismiss]')!;
    const page = document.documentElement;

    // The second click of a double click on Delete is not an answer: the dialog can open under the mouse or
    // the finger. A double click takes at most 500 ms (the default of Windows).
    const DOUBLE_CLICK_MS = 500;

    // The form that waits for the answer, and the element that gets the focus back after it
    let waiting: HTMLFormElement | null = null;
    let opener: Element | null | undefined = null;
    let openedAt = 0;
    const isSecondClick = () => performance.now() - openedAt < DOUBLE_CLICK_MS;

    document.addEventListener('submit', (event) => {
        // The target of a submit event is the form
        const form = event.target as HTMLFormElement;
        if (!form.dataset.confirm || event.defaultPrevented) {
            return;
        }
        // First of all: an error below must not send the form without an answer
        event.preventDefault();
        waiting = form;
        openedAt = performance.now();
        question.textContent = form.dataset.confirm;
        item.textContent = form.dataset.confirmItem || '';
        item.hidden = !form.dataset.confirmItem;
        // form.elements also has a button outside the form that names it with form="..."
        const button = Array.from(form.elements).find((field) => field.matches('[type="submit"]'));
        // Safari does not focus a button that the mouse presses: the active element is then <body>
        opener = document.activeElement === document.body ? button : document.activeElement;
        yes.textContent = ((button && button.textContent) || form.dataset.confirm).trim();
        // While the dialog is open, the page gives the strip of its scrollbar to the dark background and keeps
        // the same space as padding, so nothing moves (style.css)
        if (!page.classList.contains('dialog-open')) {
            const strip = window.innerWidth - document.body.getBoundingClientRect().width;
            page.style.setProperty('--scrollbar-strip', `${Math.max(0, strip)}px`);
            page.classList.add('dialog-open');
        }
        bootstrap.Modal.getOrCreateInstance(dialog).show();
    });

    yes.addEventListener('click', () => {
        if (isSecondClick()) {
            return;
        }
        // A double click sends the form once
        const form = waiting;
        waiting = null;
        bootstrap.Modal.getOrCreateInstance(dialog).hide();
        if (form) {
            // submit() fires no submit event, so the question does not come again; the browser checked the
            // fields before the first submit event
            form.submit();
        }
    });

    // A click next to the dialog closes it, but not the second click. This listener runs before the one of
    // Bootstrap, which is added when the dialog opens for the first time.
    dialog.addEventListener('mousedown', (event) => {
        if (event.target === dialog && isSecondClick()) {
            event.stopImmediatePropagation();
        }
    });

    // Enter right after the question opens must not delete anything
    dialog.addEventListener('shown.bs.modal', () => cancel.focus());
    // Bootstrap sets aria-hidden on the dialog when it closes. The focus must leave the dialog before that:
    // the browser refuses to hide an element with the focus from a screen reader, and logs a warning.
    dialog.addEventListener('hide.bs.modal', () => {
        if (document.activeElement instanceof HTMLElement && dialog.contains(document.activeElement)) {
            document.activeElement.blur();
        }
    });
    // After every answer, also Esc and a click next to the dialog
    dialog.addEventListener('hidden.bs.modal', () => {
        waiting = null;
        page.classList.remove('dialog-open');
        if (opener instanceof HTMLElement) {
            opener.focus();
        }
    });
})();
