// Date fields in the page language. The browser's own date field follows the browser's language, not
// the page's (an English calendar on a Romanian page). This script turns each <input type="date"> into a
// text field that shows and reads the date as the page's language writes it (29.11.2026, 2026. 11. 29.,
// 29/11/2026), with a calendar in the same language. The original field stays in the form as a hidden
// field with the value yyyy-MM-dd, so the server, the other scripts (vehicle-form.js reads #date) and the
// page without JavaScript work as before. A field with data-today-button also has a Today button inside
// it, which sets today's date without the calendar.
(function () {
    const fields = document.querySelectorAll<HTMLInputElement>('input[type="date"]');
    if (!fields.length || !window.Intl) {
        return;
    }

    const lang = document.documentElement.lang || 'en';
    // English pages write the day before the month, as the rest of the app does (29 Nov 2026)
    const locale = lang === 'en' ? 'en-GB' : lang;
    const textHolder = document.getElementById('script-texts');
    const texts: DOMStringMap = textHolder ? textHolder.dataset : {};
    const text = (name: string, fallback: string) => texts[name] || fallback;

    const numeric = new Intl.DateTimeFormat(locale, { day: '2-digit', month: '2-digit', year: 'numeric' });
    const monthTitle = new Intl.DateTimeFormat(locale, { month: 'long', year: 'numeric' });
    const dayLabel = new Intl.DateTimeFormat(locale, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
    const weekdayShort = new Intl.DateTimeFormat(locale, { weekday: 'short' });
    const weekdayLong = new Intl.DateTimeFormat(locale, { weekday: 'long' });

    type DatePart = 'day' | 'month' | 'year';
    const isDatePart = (type: string): type is DatePart => type === 'day' || type === 'month' || type === 'year';
    // The order of day, month and year in this language (ro: day, month, year; hu: year, month, day)
    const order: DatePart[] = numeric.formatToParts(new Date(2026, 10, 29)).map((part) => part.type).filter(isDatePart);

    const pad = (number: number) => String(number).padStart(2, '0');
    const iso = (date: Date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
    // A year outside this range is a typing error (20266, 0999); the server accepts four-digit years only
    const FIRST_YEAR = 1900;
    const LAST_YEAR = 2100;
    const dateOf = (year: number, month: number, day: number): Date | null => {
        if (year < FIRST_YEAR || year > LAST_YEAR) {
            return null;
        }
        const date = new Date(year, month - 1, day);
        return date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day ? date : null;
    };
    const fromIso = (value: string): Date | null => {
        const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value || '');
        return match ? dateOf(Number(match[1]), Number(match[2]), Number(match[3])) : null;
    };
    const today = () => {
        const now = new Date();
        return new Date(now.getFullYear(), now.getMonth(), now.getDate());
    };
    const addDays = (date: Date, days: number) => new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
    // 31 Jan + 1 month = 28/29 Feb, so a month step never jumps over a month
    const addMonths = (date: Date, months: number) => {
        const first = new Date(date.getFullYear(), date.getMonth() + months, 1);
        const lastDay = new Date(first.getFullYear(), first.getMonth() + 1, 0).getDate();
        return new Date(first.getFullYear(), first.getMonth(), Math.min(date.getDate(), lastDay));
    };
    const sameDay = (a: Date | null, b: Date | null) => a !== null && b !== null && a.getTime() === b.getTime();
    const capitalize = (words: string) => words.charAt(0).toLocaleUpperCase(locale) + words.slice(1);

    /**
     * A typed date: three numbers in the order of the language, or the year first (2026-11-29). Six or
     * eight digits without separators (29112026, 291126) work too: a phone keypad may have no separator.
     */
    const parse = (typed: string): Date | null => {
        let groups: string[] = typed.match(/\d+/g) || [];
        if (groups.length === 1 && (groups[0].length === 6 || groups[0].length === 8)) {
            const digits = groups[0];
            const yearLength = digits.length - 4;
            let at = 0;
            groups = order.map((type) => {
                const length = type === 'year' ? yearLength : 2;
                const group = digits.slice(at, at + length);
                at += length;
                return group;
            });
        }
        if (groups.length !== 3) {
            return null;
        }
        const types: DatePart[] = groups[0].length === 4 ? ['year', 'month', 'day'] : order;
        const parts: Record<DatePart, string> = { day: '', month: '', year: '' };
        types.forEach((type, index) => { parts[type] = groups[index]; });
        // A two-digit year (29.11.26) is in this century
        const year = parts.year.length <= 2 ? 2000 + Number(parts.year) : Number(parts.year);
        return parts.year.length === 2 || parts.year.length === 4
            ? dateOf(year, Number(parts.month), Number(parts.day)) : null;
    };

    // The space between a calendar that does not fit and the edge of a narrow window, in px
    const EDGE = 8;
    // The week starts on Monday, as in Romania and Hungary; 30 Nov 2026 is a Monday
    const weekdays = Array.from({ length: 7 }, (_, index) => new Date(2026, 10, 30 + index));
    const example = numeric.format(new Date(2026, 10, 29));
    const invalidText = text('dateInvalid', 'Enter a date such as {example}.').replace('{example}', example);

    const element = <K extends keyof HTMLElementTagNameMap>(tag: K, className?: string, label?: string) => {
        const node = document.createElement(tag);
        if (className) {
            node.className = className;
        }
        if (label) {
            node.setAttribute('aria-label', label);
        }
        return node;
    };
    const iconButton = (className: string, icon: string, label: string) => {
        const button = element('button', className, label);
        button.type = 'button';
        const glyph = element('i', `bi ${icon}`);
        glyph.setAttribute('aria-hidden', 'true');
        button.append(glyph);
        return button;
    };

    fields.forEach((field) => {
        const name = field.id || field.name;
        const placeholder = field.getAttribute('placeholder');
        const wrapper = element('div', 'date-field');
        const input = element('input', field.className);
        input.type = 'text';
        input.id = `${name}-text`;
        input.autocomplete = 'off';
        input.placeholder = placeholder || example;
        input.required = field.required;
        if (field.classList.contains('w-auto')) {
            wrapper.classList.add('date-field-inline');
        }
        // The label now names the visible field; a field without a label keeps its placeholder as its name
        const labels = field.id ? Array.from(document.querySelectorAll<HTMLLabelElement>(`label[for="${field.id}"]`)) : [];
        labels.forEach((label) => { label.htmlFor = input.id; });
        if (!labels.length && placeholder) {
            input.setAttribute('aria-label', placeholder);
        }

        // "Choose a date: From date", so two calendar buttons on one page have different names
        const fieldName = labels.length ? (labels[0].textContent || '').trim() : placeholder;
        const chooseText = text('dateChoose', 'Choose a date');
        const toggle = iconButton('date-field-toggle', 'bi-calendar3', fieldName ? `${chooseText}: ${fieldName}` : chooseText);
        toggle.setAttribute('aria-haspopup', 'dialog');
        toggle.setAttribute('aria-expanded', 'false');
        toggle.setAttribute('aria-controls', `${name}-calendar`);

        const popup = element('div', 'date-picker', chooseText);
        popup.id = `${name}-calendar`;
        popup.setAttribute('role', 'dialog');
        // Focusable, so a click on its title or padding keeps the focus inside and does not close it
        popup.tabIndex = -1;
        popup.hidden = true;
        const head = element('div', 'date-picker-head');
        const previous = iconButton('date-picker-nav', 'bi-chevron-left', text('datePrevious', 'Previous month'));
        const next = iconButton('date-picker-nav', 'bi-chevron-right', text('dateNext', 'Next month'));
        const title = element('div', 'date-picker-title');
        title.id = `${name}-calendar-title`;
        title.setAttribute('aria-live', 'polite');
        head.append(previous, title, next);
        const grid = element('table', 'date-picker-grid');
        grid.setAttribute('role', 'grid');
        grid.setAttribute('aria-labelledby', title.id);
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
        const after = field.nextElementSibling;
        const serverMessage = after && after.matches('.invalid-feedback') ? after : null;
        field.before(wrapper);
        field.type = 'hidden';
        field.required = false;
        wrapper.append(input, toggle, field, popup);
        const buttons = [toggle];
        if (field.dataset.todayButton !== undefined) {
            const todayInField = element('button', 'btn btn-sm btn-outline-secondary date-field-today');
            todayInField.type = 'button';
            todayInField.textContent = text('dateToday', 'Today');
            todayInField.addEventListener('click', () => choose(today()));
            wrapper.classList.add('date-field-with-today');
            input.after(todayInField);
            buttons.push(todayInField);
        }
        if (serverMessage && field.classList.contains('is-invalid')) {
            serverMessage.classList.add('d-block');
        }

        let shown = today(); // the first day of the month in view (set again when the calendar opens)
        let focused = today(); // the day that the arrow keys move
        let changedSinceFinal = false; // a new value that no "change" event announced yet

        const show = (date: Date | null) => { input.value = date ? numeric.format(date) : ''; };
        const announceChange = () => {
            if (changedSinceFinal) {
                changedSinceFinal = false;
                field.dispatchEvent(new Event('change', { bubbles: true }));
            }
        };
        // "input" on every new value, as the browser's field; "change" only for a final choice (a day in the
        // calendar, or leaving the field), so a form that submits on change does not submit while typing
        const setValue = (date: Date | null, final: boolean) => {
            const value = date ? iso(date) : '';
            input.setCustomValidity('');
            input.classList.remove('is-invalid');
            if (serverMessage) {
                serverMessage.classList.remove('d-block');
            }
            if (field.value !== value) {
                field.value = value;
                field.dispatchEvent(new Event('input', { bubbles: true }));
                changedSinceFinal = true;
            }
            if (final) {
                announceChange();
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
                    button.classList.toggle('is-selected', sameDay(day, selected));
                    const cell = row.insertCell();
                    cell.setAttribute('role', 'gridcell');
                    cell.setAttribute('aria-selected', String(sameDay(day, selected)));
                    cell.append(button);
                    day = addDays(day, 1);
                }
            }
        };
        // render() always draws the focused day, so this button exists
        const focusedButton = () => days.querySelector<HTMLButtonElement>('[tabindex="0"]')!;

        const focusDay = (date: Date) => {
            focused = date;
            if (date.getMonth() !== shown.getMonth() || date.getFullYear() !== shown.getFullYear()) {
                shown = new Date(date.getFullYear(), date.getMonth(), 1);
            }
            render();
            focusedButton().focus();
        };

        const outside = (event: Event) => {
            if (!wrapper.contains(event.target as Node)) {
                close(false);
            }
        };
        const open = () => {
            focused = fromIso(field.value) || today();
            shown = new Date(focused.getFullYear(), focused.getMonth(), 1);
            render();
            popup.hidden = false;
            popup.classList.remove('date-picker-end');
            popup.style.left = '';
            // Near the right edge of the window the calendar opens towards the left; on a very narrow
            // screen it starts a little from the left edge of the window
            if (popup.getBoundingClientRect().right > document.documentElement.clientWidth) {
                popup.classList.add('date-picker-end');
                if (popup.getBoundingClientRect().left < 0) {
                    popup.classList.remove('date-picker-end');
                    popup.style.left = `${EDGE - wrapper.getBoundingClientRect().left}px`;
                }
            }
            toggle.setAttribute('aria-expanded', 'true');
            document.addEventListener('pointerdown', outside, true);
            focusedButton().focus();
        };
        function close(focusField: boolean) {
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
        function choose(date: Date | null) {
            setValue(date, true);
            show(date);
            close(true);
        }

        show(fromIso(field.value));
        // A mouse press on the calendar or a button of the field keeps the focus where it is. Safari and Firefox on
        // macOS do not focus a clicked button, so without this the calendar would close before the click.
        [popup, ...buttons].forEach((target) => target.addEventListener('mousedown', (event) => event.preventDefault()));
        toggle.addEventListener('click', () => (popup.hidden ? open() : close(true)));
        // A month step draws the days again; the focus moves to the same day in the new month
        const stepMonth = (months: number) => focusDay(addMonths(focused, months));
        previous.addEventListener('click', () => stepMonth(-1));
        next.addEventListener('click', () => stepMonth(1));
        todayButton.addEventListener('click', () => choose(today()));
        days.addEventListener('click', (event) => {
            const button = (event.target as Element).closest<HTMLButtonElement>('.date-picker-day');
            if (button && button.dataset.date) {
                choose(fromIso(button.dataset.date));
            }
        });
        const steps: Record<string, number> = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7 };
        days.addEventListener('keydown', (event) => {
            let target: Date | null = null;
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
        wrapper.addEventListener('keydown', (event) => {
            if (event.key === 'Escape' && !popup.hidden) {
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
            setValue(date, false);
        });
        // On leaving, a complete date is written in the page's format (1.12.26 → 01.12.2026) and announced
        input.addEventListener('change', () => {
            const date = fromIso(field.value);
            if (date) {
                show(date);
            }
            announceChange();
        });
    });
})();
