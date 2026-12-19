package ru.itmo.bet.controller;

import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import ru.itmo.bet.dto.Credentials;
import ru.itmo.bet.dto.Registration;
import ru.itmo.bet.service.RegistrationService;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final RegistrationService registration;
    private final AuthenticationManager authentication;
    private final HttpSessionSecurityContextRepository sessions;

    public AuthController(RegistrationService registration, AuthenticationManager authentication,
                   HttpSessionSecurityContextRepository sessions) {
        this.registration = registration;
        this.authentication = authentication;
        this.sessions = sessions;
    }

    @GetMapping("/csrf")
    public CsrfToken csrf(CsrfToken token) {
        return token;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public void register(@Valid @RequestBody Registration input) {
        registration.register(input.login(), input.password(), input.studentId());
    }

    @PostMapping("/login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void login(@Valid @RequestBody Credentials input, HttpServletRequest request, HttpServletResponse response) {
        var auth = authentication.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(input.login(), input.password()));
        if (request.getSession(false) != null) request.changeSessionId();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        sessions.saveContext(context, request, response);
    }
}
