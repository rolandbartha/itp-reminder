    function checkPasswordStrength(forceEnable) {
        const password = document.getElementById('password').value;
        const strengthBar = document.getElementById('passwordStrengthBar');
        const strengthText = document.getElementById('passwordStrengthText');
        const submitBtn = document.getElementById('submitBtn');

        let strength = 0;

        if (password.length >= 8) strength++;
        if (/[A-Z]/.test(password)) strength++;
        if (/[0-9]/.test(password)) strength++;
        if (/[^A-Za-z0-9]/.test(password)) strength++;
        if (password.length >= 12) strength++;

        let width = strength * 20;
        strengthBar.style.width = width + '%';

        const colors = ['#dc3545', '#fd7e14', '#ffc107', '#0d6efd', '#198754'];
        // The page gives the labels in its language: data-labels="Very Weak|Weak|Moderate|Good|Strong"
        const texts = (strengthText.dataset.labels || 'Very Weak|Weak|Moderate|Good|Strong').split('|');

        strengthBar.className = 'progress-bar';
        if (strength > 0) {
            strengthBar.style.backgroundColor = colors[strength - 1];
            strengthText.textContent = texts[strength - 1];
        } else {
            strengthBar.style.width = '0%';
            strengthText.textContent = '';
        }
        submitBtn.disabled = !(forceEnable && password.length == 0 || strength >= 3);
    }

// The password field runs the check on each change. data-optional="true" (edit page): an empty field
// keeps the old password, so Save stays enabled.
(function () {
    const field = document.getElementById('password');
    if (field) {
        field.addEventListener('input', () => checkPasswordStrength(field.dataset.optional === 'true'));
    }
})();
