// List pages (new design).

// Filters with data-submit-on-change apply as soon as they change. field.form is also set for a
// field outside the form that names it with form="...", such as the page size in the table footer.
document.querySelectorAll('[data-submit-on-change]').forEach((field) => {
    // requestSubmit() also runs the form checks; Safari before 16 has only submit().
    field.addEventListener('change', () => {
        const form = field.form;
        if (form) {
            form.requestSubmit ? form.requestSubmit() : form.submit();
        }
    });
});

// The selection bar of the vehicle list: shows how many rows are selected, with "select all" and "clear".
(function () {
    const bar = document.getElementById('selection-bar');
    if (!bar) {
        return;
    }
    const rows = Array.from(document.querySelectorAll('[data-select-row]'));
    const all = document.querySelector('[data-select-all]');
    const count = bar.querySelector('[data-selection-count]');
    const exportSelected = document.querySelector('[data-export-selected]');

    const update = () => {
        const selected = rows.filter((row) => row.checked).length;
        bar.hidden = selected === 0;
        if (exportSelected) {
            exportSelected.disabled = selected === 0;
        }
        count.textContent = count.dataset.template.replace('{n}', String(selected));
        if (all) {
            all.checked = selected > 0 && selected === rows.length;
            all.indeterminate = selected > 0 && selected < rows.length;
        }
    };
    const selectAll = (checked) => {
        rows.forEach((row) => { row.checked = checked; });
        update();
    };

    rows.forEach((row) => row.addEventListener('change', update));
    if (all) {
        all.addEventListener('change', () => selectAll(all.checked));
    }
    bar.querySelector('[data-clear-selection]').addEventListener('click', () => selectAll(false));
    update();
})();
