package ma.ensaj.proptech.service;

import ma.ensaj.proptech.dto.request.LoginRequest;
import ma.ensaj.proptech.dto.response.LoginResponse;
import ma.ensaj.proptech.security.JwtService;

import lombok.RequiredArgsConstructor;

import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public LoginResponse login(LoginRequest request) {

        Authentication authentication =
            authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                    request.email(),
                    request.password()
                )
            );

        String token =
            jwtService.generateToken(authentication);

        return new LoginResponse(
            token,
            "Bearer",
            jwtService.getExpiration()
        );
    }
}