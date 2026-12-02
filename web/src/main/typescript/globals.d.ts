// Types for the libraries that the page scripts use as globals. The templates load these libraries with
// their own <script> tags before the page scripts, so the scripts do not import them. This file declares
// only what the scripts use: add a member here when a script starts to use it.

/** Bootstrap 5.3: bootstrap.bundle.min.js from the webjar, loaded by the shared footer (fragments.html). */
declare namespace bootstrap {
    /** https://getbootstrap.com/docs/5.3/components/popovers/ */
    class Popover {
        constructor(element: Element | string, options?: object);
    }

    /** https://getbootstrap.com/docs/5.3/components/modal/ */
    class Modal {
        static getOrCreateInstance(element: Element | string): Modal;
        show(): void;
        hide(): void;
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

/** A country of the library's list (intlTelInputGlobals.getCountryData()). */
interface IntlTelInputCountry {
    /** Lower case: "ro" */
    iso2: string;
    /** The English name; a page can change it before the first field is made. */
    name: string;
    dialCode: string;
}

/** The functions of the library that do not belong to one field. */
interface IntlTelInputGlobals {
    /**
     * The library's own list of countries, in the order of the country list. A page can change the names
     * and the order before the first field is made (the library's documentation says so).
     */
    getCountryData(): IntlTelInputCountry[];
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
    /** Set by the same script as intlTelInput. */
    intlTelInputGlobals?: IntlTelInputGlobals;
    /** Set when utils.js (the number checks and formats) has loaded from the CDN. */
    intlTelInputUtils?: object;
}

/**
 * Intl.DisplayNames (ES2020): the names of regions, languages and scripts in a language. tsconfig.json has
 * only the ES2019 library types, so this declares the part that the scripts use. Older browsers (Safari
 * before 14.1) do not have it, so a script must check that it exists.
 * When "lib" in tsconfig.json is raised to ES2020 or later, remove this block: the library then declares
 * Intl.DisplayNames itself, and these declarations collide with it (TS2451, TS2717).
 * https://developer.mozilla.org/docs/Web/JavaScript/Reference/Global_Objects/Intl/DisplayNames
 */
declare namespace Intl {
    interface DisplayNamesOptions {
        type: 'region' | 'language' | 'script' | 'currency';
        /** 'code' (the default) returns the code when the browser has no name; 'none' returns undefined. */
        fallback?: 'code' | 'none';
    }

    interface DisplayNames {
        /** The name of a code ("RO" → "România" in Romanian); undefined with fallback 'none' and no name. */
        of(code: string): string | undefined;
    }

    const DisplayNames: (new (locales: string[], options: DisplayNamesOptions) => DisplayNames) | undefined;
}
