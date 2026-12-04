package com.securepay.user.controller;
import com.securepay.user.model.*;
import com.securepay.user.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/auth")
public class AuthController {
 private final AuthService auth;
 public AuthController(AuthService auth){this.auth=auth;}
 @PostMapping("/register") public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegistrationRequest request){
  return ResponseEntity.status(HttpStatus.CREATED).body(auth.register(request));
 }
 @PostMapping("/login") public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request){
  return ResponseEntity.ok(auth.login(request));
 }
}
