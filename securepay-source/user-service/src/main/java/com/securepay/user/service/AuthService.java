package com.securepay.user.service;
import com.securepay.user.model.*;
import com.securepay.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AuthService {
 private final UserRepository users;private final PasswordEncoder encoder;private final JwtService jwt;private final BalanceService balances;
 public AuthService(UserRepository users,PasswordEncoder encoder,JwtService jwt,BalanceService balances){
  this.users=users;this.encoder=encoder;this.jwt=jwt;this.balances=balances;
 }
 public AuthResponse register(RegistrationRequest request){
  String email=normalize(request.getEmail());
  if(request.getPassword().getBytes(StandardCharsets.UTF_8).length>72)
   throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Password must not exceed 72 UTF-8 bytes");
  if(users.findByEmail(email).isPresent())
   throw new ResponseStatusException(HttpStatus.CONFLICT,"An account with this email already exists");
  User user=new User(request.getName().trim(),email,request.getPhone().trim());
  user.setPasswordHash(encoder.encode(request.getPassword()));user.setRole("CUSTOMER");
  User saved=balances.saveUser(user).getBody();
  if(saved==null)throw new IllegalStateException("Registration did not return a saved account");
  return response(saved);
 }
 public AuthResponse login(LoginRequest request){
  if(request.getPassword().getBytes(StandardCharsets.UTF_8).length>72)
   throw new BadCredentialsException("Invalid email or password");
  User user=users.findByEmail(normalize(request.getEmail()))
   .orElseThrow(()->new BadCredentialsException("Invalid email or password"));
  if(user.getPasswordHash()==null||!encoder.matches(request.getPassword(),user.getPasswordHash()))
   throw new BadCredentialsException("Invalid email or password");
  return response(user);
 }
 private AuthResponse response(User user){
  return new AuthResponse(jwt.generateToken(user),jwt.getExpirationSeconds(),user.getId(),user.getEmail(),user.getRole());
 }
 private String normalize(String email){return email.trim().toLowerCase(Locale.ROOT);}
}
