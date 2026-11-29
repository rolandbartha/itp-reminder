// Turns the note icons in the entries tables into Bootstrap popovers that show the vehicle details
document.querySelectorAll('[data-bs-toggle="popover"]').forEach((el) => new bootstrap.Popover(el));
