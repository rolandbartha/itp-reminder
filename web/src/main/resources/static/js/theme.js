// Runs in <head>, before the page is drawn. With the "system" theme, it uses the light or dark
// setting of the device and follows it when it changes. The server already sets the other themes.
(function () {
    const root = document.documentElement;
    if (root.dataset.themePreference !== 'system') {
        return;
    }
    const darkDevice = window.matchMedia('(prefers-color-scheme: dark)');
    const apply = () => root.setAttribute('data-bs-theme', darkDevice.matches ? 'dark' : 'light');
    apply();
    darkDevice.addEventListener('change', apply);
})();
