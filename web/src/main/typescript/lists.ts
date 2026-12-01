// List pages (new design). The filters with data-submit-on-change are in submit-on-change.js, which
// every page loads.

// The selection bar of the vehicle list: shows how many rows are selected, with "select all" and "clear".
(function () {
    const bar = document.getElementById('selection-bar');
    if (!bar) {
        return;
    }
    const rows = Array.from(document.querySelectorAll<HTMLInputElement>('[data-select-row]'));
    const all = document.querySelector<HTMLInputElement>('[data-select-all]');
    // The page with the bar always has the count (with data-template) and the clear button
    const count = bar.querySelector<HTMLElement>('[data-selection-count]')!;
    const exportSelected = document.querySelector<HTMLButtonElement>('[data-export-selected]');

    const update = () => {
        const selected = rows.filter((row) => row.checked).length;
        bar.hidden = selected === 0;
        if (exportSelected) {
            exportSelected.disabled = selected === 0;
        }
        count.textContent = count.dataset.template!.replace('{n}', String(selected));
        if (all) {
            all.checked = selected > 0 && selected === rows.length;
            all.indeterminate = selected > 0 && selected < rows.length;
        }
    };
    const selectAll = (checked: boolean) => {
        rows.forEach((row) => { row.checked = checked; });
        update();
    };

    rows.forEach((row) => row.addEventListener('change', update));
    if (all) {
        all.addEventListener('change', () => selectAll(all.checked));
    }
    bar.querySelector('[data-clear-selection]')!.addEventListener('click', () => selectAll(false));
    update();
})();
