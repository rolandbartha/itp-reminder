// Date fields in the page language. The browser's own date field follows the browser's language, not
// the page's (an English calendar on a Romanian page). This script turns each <input type="date"> into a
// text field that shows and reads the date as the page's language writes it (29.11.2026, 2026. 11. 29.,
// 29/11/2026), with a calendar in the same language. The original field stays in the form as a hidden
// field with the value yyyy-MM-dd, so the server, the other scripts (vehicle-form.js reads #date) and the
// page without JavaScript work as before.
(function () {
    const fields = document.querySelectorAll('input[type="date"]');
    if (!fields.length || !window.Intl) {
        return;
    }

    const lang = document.documentElement.lang || 'en';
    // English pages write the day before the month, as the rest of the app does (29 Nov 2026)
    const locale = lang === 'en' ? 'en-GB' : lang;
    const texts = (document.getElementById('script-texts') || { dataset: {} }).dataset;
    const text = (name, fallback) => texts[name] || fallback;

    const numeric = new Intl.DateTimeFormat(locale, { day: '2-digit', month: '2-digit', year: 'numeric' });
    const monthTitle = new Intl.DateTimeFormat(locale, { month: 'long', year: 'numeric' });
    const dayLabel = new Intl.DateTimeFormat(locale, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
    const weekdayShort = new Intl.DateTimeFormat(locale, { weekday: 'short' });
    const weekdayLong = new Intl.DateTimeFormat(locale, { weekday: 'long' });
    // The order of day, month and year in this language (ro: day, month, year; hu: year, month, day)
    const order = numeric.formatToParts(new Date(2026, 10, 29))
        .map((part) => part.type).filter((type) => type === 'day' || type === 'month' || type === 'year');

    const pad = (number) => String(number).padStart(2, '0');
    const iso = (date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
    const dateOf = (year, month, day) => {
        const date = new Date(year, month - 1, day);
        return date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day ? date : null;
    };
    const fromIso = (value) => {
        const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value || '');
        return match ? dateOf(Number(match[1]), Number(match[2]), Number(match[3])) : null;
    };
    const today = () => {
        const now = new Date();
        return new Date(now.getFullYear(), now.getMonth(), now.getDate());
    };
    const addDays = (date, days) => new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
    // 31 Jan + 1 month = 28/29 Feb, so a month step never jumps over a month
    const addMonths = (date, months) => {
        const first = new Date(date.getFullYear(), date.getMonth() + months, 1);
        const lastDay = new Date(first.getFullYear(), first.getMonth() + 1, 0).getDate();
        return new Date(first.getFullYear(), first.getMonth(), Math.min(date.getDate(), lastDay));
    };
    const sameDay = (a, b) => a && b && a.getTime() === b.getTime();
    const capitalize = (words) => words.charAt(0).toLocaleUpperCase(locale) + words.slice(1);

    /** A typed date: three numbers in the order of the language, or the year first (2026-11-29). */
    const parse = (typed) => {
        const groups = typed.match(/\d+/g) || [];
        if (groups.length !== 3) {
            return null;
        }
        const types = groups[0].length === 4 ? ['year', 'month', 'day'] : order;
        const parts = {};
        types.forEach((type, index) => { parts[type] = groups[index]; });
        // A two-digit year (29.11.26) is in this century
        const year = parts.year.length <= 2 ? 2000 + Number(parts.year) : Number(parts.year);
        return parts.year.length === 3 ? null : dateOf(year, Number(parts.month), Number(parts.day));
    };

    // The week starts on Monday, as in Romania and Hungary; 30 Nov 2026 is a Monday
    const weekdays = Array.from({ length: 7 }, (_, index) => new Date(2026, 10, 30 + index));
    const example = numeric.format(new Date(2026, 10, 29));
    const invalidText = text('dateInvalid', 'Enter a date such as {example}.').replace('{example}', example);

    const element = (tag, className, label) => {
        const node = document.createElement(tag);
        if (className) {
            node.className = className;
        }
        if (label) {
            node.setAttribute('aria-label', label);
        }
        return node;
    };
    const iconButton = (className, icon, label) => {
        const button = element('button', className, label);
        button.type = 'button';
        const glyph = element('i', `bi ${icon}`);
        glyph.setAttribute('aria-hidden', 'true');
        button.append(glyph);
        return button;
    };

    fields.forEach((field) => {
        const name = field.id || field.name;
        const wrapper = element('div', 'date-field');
        const input = element('input', field.className);
        input.type = 'text';
        input.id = `${name}-text`;
        input.inputMode = 'numeric';
        input.autocomplete = 'off';
        input.placeholder = field.getAttribute('placeholder') || example;
        input.required = field.required;
        if (field.classList.contains('w-auto')) {
            wrapper.classList.add('date-field-inline');
        }
        // The label now names the visible field; a field without a label keeps its placeholder as its name
        const labels = field.id ? document.querySelectorAll(`label[for="${field.id}"]`) : [];
        labels.forEach((label) => { label.htmlFor = input.id; });
        if (!labels.length && field.getAttribute('placeholder')) {
            input.setAttribute('aria-label', field.getAttribute('placeholder'));
        }

        const toggle = iconButton('date-field-toggle', 'bi-calendar3', text('dateChoose', 'Choose a date'));
        toggle.setAttribute('aria-haspopup', 'dialog');
        toggle.setAttribute('aria-expanded', 'false');

        const popup = element('div', 'date-picker', text('dateChoose', 'Choose a date'));
        popup.setAttribute('role', 'dialog');
        popup.hidden = true;
        const head = element('div', 'date-picker-head');
        const previous = iconButton('date-picker-nav', 'bi-chevron-left', text('datePrevious', 'Previous month'));
        const next = iconButton('date-picker-nav', 'bi-chevron-right', text('dateNext', 'Next month'));
        const title = element('div', 'date-picker-title');
        title.setAttribute('aria-live', 'polite');
        head.append(previous, title, next);
        const grid = element('table', 'date-picker-grid');
        grid.setAttribute('role', 'grid');
        const headRow = grid.createTHead().insertRow();
        weekdays.forEach((day) => {
            const cell = element('th');
            cell.scope = 'col';
            const short = element('abbr');
            short.title = weekdayLong.format(day);
            short.textContent = weekdayShort.format(day).replace(/\.$/, '');
            cell.append(short);
            headRow.append(cell);
        });
        const days = grid.createTBody();
        const foot = element('div', 'date-picker-foot');
        const todayButton = element('button', 'btn btn-sm btn-link');
        todayButton.type = 'button';
        todayButton.textContent = text('dateToday', 'Today');
        foot.append(todayButton);
        // A required date cannot be cleared
        if (!field.required) {
            const clear = element('button', 'btn btn-sm btn-link');
            clear.type = 'button';
            clear.textContent = text('dateClear', 'Clear');
            clear.addEventListener('click', () => choose(null));
            foot.append(clear);
        }
        popup.append(head, grid, foot);

        // The server's message for this field (for example "A date is required!") follows the field
        const serverMessage = field.nextElementSibling && field.nextElementSibling.matches('.invalid-feedback')
            ? field.nextElementSibling : null;
        field.before(wrapper);
        field.type = 'hidden';
        field.required = false;
        wrapper.append(input, toggle, field, popup);
        if (serverMessage && field.classList.contains('is-invalid')) {
            serverMessage.classList.add('d-block');
        }

        let shown; // the first day of the month in view
        let focused; // the day that the arrow keys move

        const show = (date) => { input.value = date ? numeric.format(date) : ''; };
        const setValue = (date) => {
            const value = date ? iso(date) : '';
            input.setCustomValidity('');
            input.classList.remove('is-invalid');
            if (serverMessage) {
                serverMessage.classList.remove('d-block');
            }
            if (field.value !== value) {
                field.value = value;
                // The same events as the browser's field, for the scripts that listen to it
                field.dispatchEvent(new Event('input', { bubbles: true }));
                field.dispatchEvent(new Event('change', { bubbles: true }));
            }
        };

        const render = () => {
            title.textContent = capitalize(monthTitle.format(shown));
            const selected = fromIso(field.value);
            const now = today();
            const first = new Date(shown.getFullYear(), shown.getMonth(), 1);
            let day = addDays(first, -((first.getDay() + 6) % 7));
            days.replaceChildren();
            // Always six weeks, so the calendar keeps its height from month to month
            for (let week = 0; week < 6; week++) {
                const row = days.insertRow();
                for (let weekday = 0; weekday < 7; weekday++) {
                    const button = element('button', 'date-picker-day', dayLabel.format(day));
                    button.type = 'button';
                    button.textContent = String(day.getDate());
                    button.dataset.date = iso(day);
                    button.tabIndex = sameDay(day, focused) ? 0 : -1;
                    button.classList.toggle('is-other-month', day.getMonth() !== shown.getMonth());
                    if (sameDay(day, now)) {
                        button.setAttribute('aria-current', 'date');
                    }
                    button.setAttribute('aria-pressed', String(sameDay(day, selected)));
                    row.insertCell().append(button);
                    day = addDays(day, 1);
                }
            }
        };

        const focusDay = (date) => {
            focused = date;
            if (date.getMonth() !== shown.getMonth() || date.getFullYear() !== shown.getFullYear()) {
                shown = new Date(date.getFullYear(), date.getMonth(), 1);
            }
            render();
            days.querySelector(`[data-date="${iso(date)}"]`).focus();
        };

        const outside = (event) => {
            if (!wrapper.contains(event.target)) {
                close(false);
            }
        };
        const open = () => {
            focused = fromIso(field.value) || today();
            shown = new Date(focused.getFullYear(), focused.getMonth(), 1);
            render();
            popup.hidden = false;
            popup.classList.remove('date-picker-end');
            // Near the right edge of the window the calendar opens towards the left
            if (popup.getBoundingClientRect().right > document.documentElement.clientWidth) {
                popup.classList.add('date-picker-end');
            }
            toggle.setAttribute('aria-expanded', 'true');
            document.addEventListener('pointerdown', outside, true);
            days.querySelector('[tabindex="0"]').focus();
        };
        function close(focusField) {
            if (popup.hidden) {
                return;
            }
            popup.hidden = true;
            toggle.setAttribute('aria-expanded', 'false');
            document.removeEventListener('pointerdown', outside, true);
            if (focusField) {
                input.focus();
            }
        }
        function choose(date) {
            setValue(date);
            show(date);
            close(true);
        }

        show(fromIso(field.value));
        toggle.addEventListener('click', () => (popup.hidden ? open() : close(true)));
        previous.addEventListener('click', () => { shown = addMonths(shown, -1); focused = addMonths(focused, -1); render(); });
        next.addEventListener('click', () => { shown = addMonths(shown, 1); focused = addMonths(focused, 1); render(); });
        todayButton.addEventListener('click', () => choose(today()));
        days.addEventListener('click', (event) => {
            const button = event.target.closest('.date-picker-day');
            if (button) {
                choose(fromIso(button.dataset.date));
            }
        });
        days.addEventListener('keydown', (event) => {
            const steps = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7 };
            let target = null;
            if (event.key in steps) {
                target = addDays(focused, steps[event.key]);
            } else if (event.key === 'Home') {
                target = addDays(focused, -((focused.getDay() + 6) % 7));
            } else if (event.key === 'End') {
                target = addDays(focused, 6 - ((focused.getDay() + 6) % 7));
            } else if (event.key === 'PageUp' || event.key === 'PageDown') {
                // Shift moves a year, as in most calendars
                const months = (event.shiftKey ? 12 : 1) * (event.key === 'PageUp' ? -1 : 1);
                target = addMonths(focused, months);
            }
            if (target) {
                event.preventDefault();
                focusDay(target);
            }
        });
        popup.addEventListener('keydown', (event) => {
            if (event.key === 'Escape') {
                event.preventDefault();
                close(true);
            }
        });
        // Leaving the field and its calendar with Tab closes the calendar. The check waits a moment: a
        // month change draws the days again, so the focused day disappears before the new one gets focus.
        wrapper.addEventListener('focusout', () => {
            setTimeout(() => {
                if (!wrapper.contains(document.activeElement)) {
                    close(false);
                }
            });
        });

        input.addEventListener('keydown', (event) => {
            if (event.key === 'ArrowDown' && popup.hidden) {
                event.preventDefault();
                open();
            }
        });
        // A typed date counts as soon as it is complete; until then the form cannot be sent with it
        input.addEventListener('input', () => {
            const typed = input.value.trim();
            const date = typed ? parse(typed) : null;
            if (typed && !date) {
                if (field.value) {
                    field.value = '';
                    field.dispatchEvent(new Event('input', { bubbles: true }));
                }
                input.setCustomValidity(invalidText);
                return;
            }
            setValue(date);
        });
        // On leaving, a complete date is written in the page's format (1.12.26 → 01.12.2026)
        input.addEventListener('change', () => {
            const date = fromIso(field.value);
            if (date) {
                show(date);
            }
        });
    });
})();
