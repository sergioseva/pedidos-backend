package com.librosmario.pedidos.controller;


import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.librosmario.pedidos.entity.user.Role;
import com.librosmario.pedidos.entity.user.RoleName;
import com.librosmario.pedidos.entity.user.User;
import com.librosmario.pedidos.exception.AppException;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.payload.ApiResponse;
import com.librosmario.pedidos.payload.JwtAuthenticationResponse;
import com.librosmario.pedidos.payload.LoginRequest;
import com.librosmario.pedidos.payload.SignUpRequest;
import com.librosmario.pedidos.repository.RoleRepository;
import com.librosmario.pedidos.repository.UserRepository;
import com.librosmario.pedidos.security.JwtTokenProvider;

/**
 * Created by rajeevkumarsingh on 02/08/17.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    AuthenticationManager authenticationManager;

    @Autowired
    UserRepository userRepository;

    @Autowired
    RoleRepository roleRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JwtTokenProvider tokenProvider;

    @PostMapping("/login")
    public ResponseEntity<JwtAuthenticationResponse> authenticateUser(@Valid @RequestBody LoginRequest loginRequest) {

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        loginRequest.getUsernameOrEmail(),
                        loginRequest.getPassword()
                )
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        String jwt = tokenProvider.generateToken(authentication);
        return ResponseEntity.ok(new JwtAuthenticationResponse(jwt));
    }

    //only admin users can create other users
    @PostMapping("/signup")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> registerUser(@Valid @RequestBody SignUpRequest signUpRequest) {
        if(userRepository.existsByUsername(signUpRequest.getUsername())) {
            return new ResponseEntity(new ApiResponse(false, "Username is already taken!"),
                    HttpStatus.BAD_REQUEST);
        }

        if(userRepository.existsByEmail(signUpRequest.getEmail())) {
            return new ResponseEntity(new ApiResponse(false, "Email Address already in use!"),
                    HttpStatus.BAD_REQUEST);
        }

        // Creating user's account
        User user = new User(signUpRequest.getName(), signUpRequest.getUsername(),
                signUpRequest.getEmail(), signUpRequest.getPassword());

        user.setPassword(passwordEncoder.encode(user.getPassword()));

        user.setRoles(resolverRoles(signUpRequest.getRoles()));

        User result = userRepository.save(user);

        URI location = ServletUriComponentsBuilder
                .fromCurrentContextPath().path("/users/{username}")
                .buildAndExpand(result.getUsername()).toUri();

        return ResponseEntity.created(location).body(new ApiResponse(true, "User registered successfully"));
    }

    /** Sin roles pedidos, ROLE_USER sola -- igual que el comportamiento de antes de admitir varios. */
    private Set<Role> resolverRoles(List<String> nombresDeRol) {
        if (nombresDeRol == null || nombresDeRol.isEmpty()) {
            nombresDeRol = List.of(RoleName.ROLE_USER.name());
        }
        Set<Role> roles = new HashSet<>();
        for (String nombre : nombresDeRol) {
            RoleName roleName;
            try {
                roleName = RoleName.valueOf(nombre);
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Rol invalido: " + nombre);
            }
            roles.add(roleRepository.findByName(roleName)
                    .orElseThrow(() -> new AppException("User Role not set.")));
        }
        return roles;
    }
}
