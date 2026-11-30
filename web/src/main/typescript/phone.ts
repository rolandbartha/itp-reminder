// The phone field of the vehicle form: a country list (intl-tel-input), a check of the number before
// the form is sent, and the number in international format for the server (+40744123456).
(function () {
    const input = document.querySelector<HTMLInputElement>('#phone');
    if (!input || !window.intlTelInput) {
        return;
    }
    // The app is for Romanian customers, so Romania is selected at the start and is first in the list.
    // There is no lookup of the visitor's country by IP address: it sent every visitor's address to a
    // third party (ipapi.co), and that service often refused (an error in the console on every form).
    const COUNTRY = 'ro';
    const lang = document.documentElement.lang;

    // The country names in the page language. The library has only English names, but the browser
    // knows the names of the regions in many languages. English pages keep the library's names, and so
    // do browsers without Intl.DisplayNames (Safari before 14.1).
    const countryNames = (): Record<string, string> | null => {
        if (!lang || lang === 'en' || !Intl.DisplayNames || !window.intlTelInputGlobals) {
            return null;
        }
        try {
            // fallback 'none': no name (undefined) for a code that the browser does not know
            const regions = new Intl.DisplayNames([lang], { type: 'region', fallback: 'none' });
            const names: Record<string, string> = {};
            window.intlTelInputGlobals.getCountryData().forEach((country) => {
                const name = regions.of(country.iso2.toUpperCase());
                if (name) {
                    names[country.iso2] = name;
                }
            });
            return names;
        } catch (error) {
            // A language that the browser does not accept (RangeError): keep the library's names
            return null;
        }
    };
    const localizedCountries = countryNames();

    // A stored number with a known code (+49...) takes the country of that code; any other number
    // starts with Romania. A number with an unknown code (+999...) fails the check below.
    const iti = window.intlTelInput(input, {
        initialCountry: COUNTRY,
        preferredCountries: [COUNTRY],
        localizedCountries: localizedCountries,
        utilsScript: 'https://cdn.jsdelivr.net/npm/intl-tel-input@18.1.1/build/js/utils.js'
    });

    // The library sorts the names by their character codes, so a name that starts with an accented letter
    // (Észtország, Țările de Jos) comes after Z. Sort the list in the order of the page language. Romania
    // stays at the top: the preferred countries and the line under them are not in this sort.
    const countryList = input.closest('.iti')?.querySelector('.iti__country-list');
    if (localizedCountries && countryList) {
        const nameOf = (item: Element) => item.querySelector('.iti__country-name')?.textContent || '';
        Array.from(countryList.querySelectorAll('.iti__standard'))
            .sort((a, b) => nameOf(a).localeCompare(nameOf(b), lang))
            .forEach((item) => countryList.appendChild(item));
    }

    // Typing a code the list does not know ("+999") clears the country; a national number typed over it
    // is then Romanian again, so the check below can test it.
    const selectRomaniaIfNone = () => {
        if (!iti.getSelectedCountryData().iso2 && !input.value.trim().startsWith('+')) {
            iti.setCountry(COUNTRY);
        }
    };

    // One message at a time under the field: the server's (for example "A phone number is required!")
    // or the check below. intl-tel-input moves the field into a .iti box, so Bootstrap's
    // ".is-invalid ~ .invalid-feedback" no longer shows the server's message: this script does.
    const box = input.closest('.iti') || input;
    const next = box.nextElementSibling;
    const serverMessage = next && next.matches('.invalid-feedback') ? next : null;
    const showServerMessage = (shown: boolean) => {
        if (serverMessage) {
            serverMessage.classList.toggle('d-block', shown);
        }
    };
    showServerMessage(input.classList.contains('is-invalid'));

    // The message of the check, in the page language (from the shared footer)
    const texts = document.getElementById('script-texts');
    const invalidText = (texts && texts.dataset.phoneInvalid) || 'This is not a valid phone number.';
    let feedback: HTMLDivElement | null = null;
    const markInvalid = (invalid: boolean) => {
        input.classList.toggle('is-invalid', invalid);
        if (invalid) {
            // Only showError() marks the field invalid, after it made the feedback element
            input.setAttribute('aria-invalid', 'true');
            input.setAttribute('aria-describedby', feedback!.id);
        } else {
            input.removeAttribute('aria-invalid');
            input.removeAttribute('aria-describedby');
        }
    };
    const showError = () => {
        showServerMessage(false);
        if (!feedback) {
            feedback = document.createElement('div');
            feedback.id = 'phone-check';
            feedback.className = 'invalid-feedback d-block';
            box.after(feedback);
        }
        feedback.textContent = invalidText;
        markInvalid(true);
    };
    const hideError = () => {
        if (feedback) {
            feedback.remove();
            feedback = null;
            markInvalid(false);
        }
    };
    // Typing answers both messages. Another country changes only the result of the check, so the
    // server's "required" message stays.
    input.addEventListener('input', () => {
        hideError();
        showServerMessage(false);
        markInvalid(false);
    });
    input.addEventListener('countrychange', hideError);

    // The field is in the vehicle form
    input.form!.addEventListener('submit', (event) => {
        selectRomaniaIfNone();
        // isValidNumber() needs utils.js from the CDN; without it the server gets the typed value
        if (input.value.trim() && window.intlTelInputUtils && !iti.isValidNumber()) {
            // A national number such as 0744 123 456 with the wrong country would be saved as +1...
            event.preventDefault();
            showError();
            input.focus();
            return;
        }
        // getNumber() returns "" until utils.js has loaded, so keep the typed value then
        input.value = iti.getNumber() || input.value;
    });
})();
