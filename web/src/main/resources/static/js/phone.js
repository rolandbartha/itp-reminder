// The phone field of the vehicle form: a country list (intl-tel-input), a check of the number before
// the form is sent, and the number in international format for the server (+40744123456).
(function () {
    const input = document.querySelector('#phone');
    if (!input || !window.intlTelInput) {
        return;
    }
    // The app is for Romania: the country when the lookup by IP address fails
    const FALLBACK_COUNTRY = 'ro';
    // The lookup result is kept for this browser session, so a refusal (for example 429, too many
    // requests) is not asked again on every form
    const COUNTRY_KEY = 'itp.phoneCountry';

    const remembered = () => {
        try {
            return sessionStorage.getItem(COUNTRY_KEY);
        } catch (e) {
            return null; // storage blocked: look the country up again
        }
    };
    const remember = (country) => {
        try {
            sessionStorage.setItem(COUNTRY_KEY, country);
        } catch (e) {
            // storage blocked: nothing to keep
        }
    };
    // Never rejects: any failure (no answer, an error status, no CORS header, an odd answer) gives Romania
    const lookUpCountry = () => fetch('https://ipapi.co/json')
        .then((response) => (response.ok ? response.json() : null))
        .then((data) => (data && /^[A-Za-z]{2}$/.test(data.country_code) ? data.country_code : FALLBACK_COUNTRY))
        .catch(() => FALLBACK_COUNTRY);

    const iti = window.intlTelInput(input, {
        initialCountry: 'auto',
        utilsScript: 'https://cdn.jsdelivr.net/npm/intl-tel-input@18.1.1/build/js/utils.js',
        geoIpLookup: (callback) => {
            const known = remembered();
            if (known) {
                callback(known);
                return;
            }
            lookUpCountry().then((country) => {
                remember(country);
                callback(country);
                selectCountryIfNone(country);
            });
        }
    });

    // With initialCountry "auto", intl-tel-input picks a country only for an empty field or a number
    // with "+". For a number such as "0744123456" (for example from an Excel import), or one typed
    // before the lookup answers, no country is chosen, and then no number is valid. Such a number is
    // Romanian, or from the country of the lookup. A number with "+" keeps the country of its code.
    function selectCountryIfNone(country) {
        if (!iti.getSelectedCountryData().iso2 && !input.value.trim().startsWith('+')) {
            iti.setCountry(country);
        }
    }
    selectCountryIfNone(remembered() || FALLBACK_COUNTRY);

    // One message at a time under the field: the server's (for example "A phone number is required!")
    // or the check below. intl-tel-input moves the field into a .iti box, so Bootstrap's
    // ".is-invalid ~ .invalid-feedback" no longer shows the server's message: this script does.
    const box = input.closest('.iti') || input;
    const next = box.nextElementSibling;
    const serverMessage = next && next.matches('.invalid-feedback') ? next : null;
    const showServerMessage = (shown) => {
        if (serverMessage) {
            serverMessage.classList.toggle('d-block', shown);
        }
    };
    showServerMessage(input.classList.contains('is-invalid'));

    // The message of the check, in the page language (from the shared footer)
    const texts = document.getElementById('script-texts');
    const invalidText = (texts && texts.dataset.phoneInvalid) || 'This is not a valid phone number.';
    let feedback = null;
    const markInvalid = (invalid) => {
        input.classList.toggle('is-invalid', invalid);
        if (invalid) {
            input.setAttribute('aria-invalid', 'true');
            input.setAttribute('aria-describedby', feedback.id);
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
    // Typing answers both messages. Another country changes only the result of the check (the lookup
    // can change the country while the server's "required" message must stay).
    input.addEventListener('input', () => {
        hideError();
        showServerMessage(false);
        markInvalid(false);
    });
    input.addEventListener('countrychange', hideError);

    input.form.addEventListener('submit', (event) => {
        // A code the list does not know ("+999") clears the country; a national number is then Romanian
        selectCountryIfNone(FALLBACK_COUNTRY);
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
