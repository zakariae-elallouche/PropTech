package ma.ensaj.proptech.config;

import ma.ensaj.proptech.security.CustomUserDetailsService;

import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;

import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;

import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;

import ma.ensaj.proptech.security.CustomOidcUserService;

import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public DaoAuthenticationProvider authenticationProvider(
            CustomUserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {

        DaoAuthenticationProvider provider =
            new DaoAuthenticationProvider(userDetailsService);

        provider.setPasswordEncoder(passwordEncoder);

        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            DaoAuthenticationProvider provider) {

        return new ProviderManager(provider);
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter authoritiesConverter =
            new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("");

        JwtAuthenticationConverter converter =
            new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
            authoritiesConverter
        );

        return converter;
    }

    // REST API
    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter converter)
            throws Exception {

        http
            .securityMatcher("/api/**")

            .csrf(csrf -> csrf.disable())

            .sessionManagement(session -> session
                .sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/auth/login",
                    "/api/integrations/paiements/callback"
                ).permitAll()

                .anyRequest().authenticated()
            )

            .oauth2ResourceServer(oauth -> oauth
                .jwt(jwt -> jwt
                    .jwtAuthenticationConverter(converter)
                )
            );

        return http.build();
    }

    // Une page protégée demandée avant la connexion reste prioritaire.
    private AuthenticationSuccessHandler destinationApresConnexion() {
        var defaut = new SavedRequestAwareAuthenticationSuccessHandler();
        defaut.setDefaultTargetUrl("/dashboard");
        var catalogue = new SavedRequestAwareAuthenticationSuccessHandler();
        catalogue.setDefaultTargetUrl("/annonces/catalogue");
        return (request, response, authentication) -> {
            boolean estCandidat = authentication.getAuthorities().stream()
                    .anyMatch(role -> "ROLE_CANDIDAT".equals(role.getAuthority()));
            var destination = estCandidat ? catalogue : defaut;
            destination.onAuthenticationSuccess(request, response, authentication);
        };
    }

    // MVC
    @Bean
    @Order(2)
    public SecurityFilterChain mvcSecurityFilterChain(
            HttpSecurity http,
            DaoAuthenticationProvider authenticationProvider,
            CustomOidcUserService customOidcUserService)
            throws Exception {

        var apresConnexion = destinationApresConnexion();
        http
            .authenticationProvider(authenticationProvider)

            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/").permitAll()
                .requestMatchers(
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    "/oauth2/**",
                    "/login/**",
                    "/register",
                    "/error",
                    "/access-denied"
                ).permitAll()

                .anyRequest().authenticated()
            )

            .formLogin(form -> form
                .loginPage("/login")
                .usernameParameter("email")
                .successHandler(apresConnexion)
                .failureUrl("/login?error")
                .permitAll())

            .logout(logout -> logout.logoutSuccessUrl("/login?logout"))

            .exceptionHandling(errors -> errors.accessDeniedPage("/access-denied"))

            .oauth2Login(oauth2 -> oauth2
                .loginPage("/login")
                .successHandler(apresConnexion)
                .userInfoEndpoint(userInfo -> userInfo
                    .oidcUserService(customOidcUserService)
                )

                .failureHandler((request, response, exception) -> {

                    response.sendRedirect("/login?error");
                })
            );

        return http.build();
    }
}
