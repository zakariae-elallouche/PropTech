package ma.ensaj.proptech.security;

import ma.ensaj.proptech.service.IdentiteExterneService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import org.springframework.security.oauth2.client.oidc.userinfo.*;
import org.springframework.security.oauth2.core.oidc.user.*;

import java.util.HashSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CustomOidcUserService extends OidcUserService {

    private final IdentiteExterneService
        identiteExterneService;

    @Override
    public OidcUser loadUser(OidcUserRequest request) {

        OidcUser oidcUser = super.loadUser(request);

        String issuer = oidcUser.getIssuer().toString();
        String subject = oidcUser.getSubject();
        String email = oidcUser.getEmail();

        String role = identiteExterneService.authenticate(
            issuer,
            subject,
            email,
            Boolean.TRUE.equals(oidcUser.getEmailVerified())
        );

        Set<GrantedAuthority> authorities =
            new HashSet<>(oidcUser.getAuthorities());

        authorities.add(
            new SimpleGrantedAuthority("ROLE_" + role)
        );

        return new DefaultOidcUser(
            authorities,
            oidcUser.getIdToken(),
            oidcUser.getUserInfo(),
            "email"
        );
    }
}