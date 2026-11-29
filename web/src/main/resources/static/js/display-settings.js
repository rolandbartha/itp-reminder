// Saves the Display settings on the profile page as soon as one of them changes.
document.querySelectorAll('form[data-auto-submit]').forEach((form) => {
    // requestSubmit() also runs the form checks; Safari before 16 has only submit().
    form.addEventListener('change', () => (form.requestSubmit ? form.requestSubmit() : form.submit()));
});
