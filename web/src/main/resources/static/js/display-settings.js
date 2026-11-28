// Saves the Display settings on the profile page as soon as one of them changes.
document.querySelectorAll('form[data-auto-submit]').forEach((form) => {
    form.addEventListener('change', () => form.requestSubmit());
});
