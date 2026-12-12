package com.bookshop.ordertracker.user.controller;

import com.bookshop.ordertracker.user.domain.UserAccount;
import com.bookshop.ordertracker.user.service.UserAccountService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private final UserAccountService accountService;

    AuthController(UserAccountService accountService) {
        this.accountService = accountService;
    }

    // Reading the token initializes the session used for the next write request.
    @GetMapping("/csrf")
    CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getHeaderName(), token.getToken());
    }

    // New and existing email addresses receive the same signup response.
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void register(@Valid @RequestBody RegistrationRequest request) {
        String password = request.password();
        int length = password == null ? 0 : password.codePointCount(0, password.length());
        if (length < 15 || length > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain 15 to 128 characters");
        }
        accountService.register(request.email(), password);
    }

    // Resolve the account from the signed-in session.
    @GetMapping("/me")
    ResponseEntity<UserAccount> me(Principal principal) {
        return ResponseEntity.of(accountService.findAccount(principal.getName()));
    }

    record CsrfResponse(String headerName, String token) {
    }

    record RegistrationRequest(@NotBlank @Email @Size(max = 254) String email, String password) {
        @Override
        public String toString() {
            return "RegistrationRequest[email=" + email + "]";
        }
    }
}
