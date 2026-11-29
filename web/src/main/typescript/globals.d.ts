// Types for the libraries that the page scripts use as globals. The templates load these libraries with
// their own <script> tags before the page scripts, so the scripts do not import them. This file declares
// only what the scripts use: add a member here when a script starts to use it.

/** Bootstrap 5.3: bootstrap.bundle.min.js from the webjar, loaded by the shared footer (fragments.html). */
declare namespace bootstrap {
    /** https://getbootstrap.com/docs/5.3/components/popovers/ */
    class Popover {
        constructor(element: Element | string, options?: object);
    }
}

/** intl-tel-input 18.1.1, loaded from jsDelivr by the vehicle form (entries/form.html). */
interface IntlTelInputOptions {
    initialCountry?: string;
    preferredCountries?: string[];
    utilsScript?: string;
}

interface IntlTelInputCountryData {
    /** Missing when no country is selected, for example after the user typed an unknown code ("+999"). */
    iso2?: string;
    name?: string;
    dialCode?: string;
}

/** The object that intlTelInput() returns for a field. */
interface IntlTelInput {
    getSelectedCountryData(): IntlTelInputCountryData;
    setCountry(iso2: string): void;
    /** null until utils.js has loaded. */
    isValidNumber(): boolean | null;
    /** The number in international format (+40744123456), or "" until utils.js has loaded. */
    getNumber(): string;
}

interface Window {
    /** Missing when the script from the CDN did not load. */
    intlTelInput?: (input: HTMLInputElement, options?: IntlTelInputOptions) => IntlTelInput;
    /** Set when utils.js (the number checks and formats) has loaded from the CDN. */
    intlTelInputUtils?: object;
}
