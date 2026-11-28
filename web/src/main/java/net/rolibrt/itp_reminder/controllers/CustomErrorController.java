package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/error")
public class CustomErrorController implements ErrorController {

    // The servlet container forwards every error (sendError, uncaught exception) to /error.
    // This class replaces Spring Boot's BasicErrorController, so it must handle /error itself.
    @RequestMapping
    public String error(HttpServletRequest request, Model model) {
        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int code = status instanceof Integer value ? value : 500;
        if (code == 404) {
            return "error/404";
        }
        if (code == 403) {
            return "error/403";
        }
        model.addAttribute("status", code);
        return "error/error";
    }

    @GetMapping("/account-closed")
    public String accountClosed() {
        return "error/account-closed";
    }

    @GetMapping("/account-locked")
    public String accountLocked() {
        return "error/account-locked";
    }

    @GetMapping("/403")
    public String error403() {
        return "error/403";
    }

    @PostMapping("/403")
    public String errorPost403() {
        return "redirect:/error/403";
    }
}