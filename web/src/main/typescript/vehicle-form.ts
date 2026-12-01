// Vehicle form: the duration buttons set the months field, and the button that matches the field
// is marked. With the new design it also shows the expiry day. The expiry is the inspection date
// plus the months, as on the server: a day that does not exist in the target month becomes the
// last day of that month (31 Jan + 1 month = 28/29 Feb).
(function () {
    const date = document.getElementById('date') as HTMLInputElement | null;
    const duration = document.getElementById('duration') as HTMLInputElement | null;
    if (!date || !duration) {
        return;
    }
    const hint = document.getElementById('expiry-hint');
    const presets = document.querySelectorAll<HTMLButtonElement>('[data-months]');
    // English pages write the day before the month, as the date field does (date-picker.ts)
    const lang = document.documentElement.lang;
    const format = new Intl.DateTimeFormat(lang === 'en' ? 'en-GB' : lang || undefined,
        { day: 'numeric', month: 'long', year: 'numeric' });

    const addMonths = (day: Date, months: number) => {
        const result = new Date(day.getFullYear(), day.getMonth() + months, 1);
        const lastDay = new Date(result.getFullYear(), result.getMonth() + 1, 0).getDate();
        result.setDate(Math.min(day.getDate(), lastDay));
        return result;
    };

    const update = () => {
        const months = parseInt(duration.value, 10);
        presets.forEach((button) => button.setAttribute('aria-pressed', String(Number(button.dataset.months) === months)));
        if (!hint) {
            return;
        }
        if (!date.value || !months) {
            hint.hidden = true;
            return;
        }
        const [year, month, day] = date.value.split('-').map(Number);
        const expiry = addMonths(new Date(year, month - 1, day), months);
        // The hint has a <span> for the text and data-template="... {date}"
        hint.querySelector('span')!.textContent = hint.dataset.template!.replace('{date}', format.format(expiry));
        hint.hidden = false;
    };

    // A duration button sets the months field, as if the user had typed the value.
    presets.forEach((button) => button.addEventListener('click', () => {
        // The selector [data-months] finds only buttons with the attribute
        duration.value = button.dataset.months!;
        duration.dispatchEvent(new Event('input'));
    }));

    date.addEventListener('input', update);
    duration.addEventListener('input', update);
    update();
})();
