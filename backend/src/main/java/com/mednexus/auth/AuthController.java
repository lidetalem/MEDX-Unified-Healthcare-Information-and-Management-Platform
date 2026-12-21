package com.mednexus.auth;

import com.mednexus.network.IdentityService;
import com.mednexus.network.NetworkDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final IdentityService identityService;

    /** A patient opens their personal account with the one-time code given at the hospital. */
    @PostMapping("/activate")
    public AuthDto.LoginResponse activate(@Valid @RequestBody NetworkDto.ActivationRequest req) {
        return authService.issue(identityService.activate(req));
    }

    @PostMapping("/login")
    public AuthDto.LoginResponse login(@Valid @RequestBody AuthDto.LoginRequest req) {
        return authService.login(req);
    }

    @GetMapping("/me")
    public AuthDto.UserInfo me() {
        return authService.me();
    }

    @PostMapping("/change-password")
    public void changePassword(@Valid @RequestBody AuthDto.ChangePasswordRequest req) {
        authService.changePassword(req);
    }
}