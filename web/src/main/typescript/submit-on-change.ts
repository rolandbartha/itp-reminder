// Applies a choice at once: a field with data-submit-on-change (the list filters, the page size) or
// any field of a form with data-auto-submit (the Display settings on the profile) sends its form when
// it changes. field.form is also set for a field outside the form that names it with form="...".
//
// A choice with the mouse, a finger or a pen sends the form at once. A keyboard change of a <select>
// or a radio button waits until the user presses Enter or leaves the field (for radio buttons: the
// group). The arrow keys and type-ahead step through the options and fire "change" at each step (a
// closed <select> in Firefox on Windows, radio buttons in every browser), so an instant submit would
// reload the page, and lose the focus, before the user reaches the option.
(function () {
    // A field that fires "change". The target of a keydown or focusout event can also be another element
    // (a link, the page): then it has no type "radio" and is never the pending field.
    type Field = HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement;
    // A field that sends its form when it changes (autoSubmits() is true)
    type AutoSubmitField = Field & { form: HTMLFormElement };

    // The keys that move to another option of a <select> or a radio group
    const STEP_KEYS = new Set(['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'Home', 'End', 'PageUp', 'PageDown']);
    // The last input was a key that steps through options (true), or a pointer or another key (false).
    // A <select> that the keyboard opens (Space, F4, Alt+Arrow) fires "change" when the user picks an
    // option in its list, so that change is a final choice too.
    let stepping = false;
    // The field with a keyboard change that is not sent yet
    let pending: AutoSubmitField | null = null;

    const autoSubmits = (field: Field): field is AutoSubmitField => field.form != null
        && (field.matches('[data-submit-on-change]') || field.form.matches('[data-auto-submit]'));
    const stepsThroughOptions = (field: Field) => field.tagName === 'SELECT' || field.type === 'radio';
    // Two radio buttons of one group count as one field
    const sameField = (a: Field | null, b: Field | null) => a === b
        || (a != null && b != null && a.type === 'radio' && b.type === 'radio' && a.name === b.name && a.form === b.form);
    // requestSubmit() also runs the form checks; Safari before 16 has only submit().
    const submit = (form: HTMLFormElement) => (form.requestSubmit ? form.requestSubmit() : form.submit());
    // Only called when a field is pending
    const sendPending = () => {
        const form = pending!.form;
        pending = null;
        submit(form);
    };

    document.addEventListener('pointerdown', () => { stepping = false; }, true);

    document.addEventListener('keydown', (event) => {
        // Some keydown events have no key, for example from Chrome's autofill
        const key = event.key || '';
        const typeAhead = key.length === 1 && key !== ' ' && !event.ctrlKey && !event.altKey && !event.metaKey;
        stepping = (STEP_KEYS.has(key) && !event.altKey) || typeAhead;
        if (key === 'Enter' && pending && sameField(event.target as Field | null, pending)) {
            event.preventDefault();
            sendPending();
        }
    }, true);

    document.addEventListener('change', (event) => {
        const field = event.target as Field;
        if (!autoSubmits(field)) {
            return;
        }
        if (stepping && stepsThroughOptions(field)) {
            pending = field;
            return;
        }
        pending = null;
        submit(field.form);
    });

    document.addEventListener('focusout', (event) => {
        // Moving to another radio button of the group, or to another window, is not leaving the field
        if (pending && sameField(event.target as Field | null, pending) && !sameField(event.relatedTarget as Field | null, pending)
            && document.hasFocus()) {
            sendPending();
        }
    });
})();
