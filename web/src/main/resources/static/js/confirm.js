// Asks before a form with data-confirm is sent, for example "Delete this vehicle?".
// The question is in an attribute, so translated text cannot break the script.
document.addEventListener('submit', (event) => {
    const question = event.target.dataset.confirm;
    if (question && !window.confirm(question)) {
        event.preventDefault();
    }
});
