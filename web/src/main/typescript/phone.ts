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
    // The library lets a page change its country data (getCountryData()) before the first field is made.
    // The script changes the names there and sorts the countries in the order of the page language, so
    // the list has this order on computers and on phones. (The localizedCountries option would sort the
    // names by their character codes: a name that starts with an accented letter, such as Észtország or
    // Țările de Jos, would come after Z.) Romania stays at the top as the preferred country.
    const translateCountries = () => {
        if (!lang || lang === 'en' || !Intl.DisplayNames || !window.intlTelInputGlobals) {
            return;
        }
        try {
            // fallback 'none': no name (undefined) for a code that the browser does not know
            const regions = new Intl.DisplayNames([lang], { type: 'region', fallback: 'none' });
            const countries = window.intlTelInputGlobals.getCountryData();
            // All the names first: if the browser refuses a code, no country is changed
            const names = countries.map((country) => regions.of(country.iso2.toUpperCase()));
            countries.forEach((country, i) => {
                country.name = names[i] || country.name;
            });
            countries.sort((a, b) => a.name.localeCompare(b.name, lang));
        } catch (error) {
            // A language or a code that the browser does not accept (RangeError): keep the library's names
        }
    };
    translateCountries();

    // A stored number with a known code (+49...) takes the country of that code; any other number
    // starts with Romania. A number with an unknown code (+999...) fails the check below.
    const iti = window.intlTelInput(input, {
        initialCountry: COUNTRY,
        preferredCountries: [COUNTRY],
        utilsScript: 'https://cdn.jsdelivr.net/npm/intl-tel-input@18.1.1/build/js/utils.js'
    });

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
