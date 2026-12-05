package com.securepay.user.model;
import jakarta.validation.constraints.*;
public class LoginRequest {
 @NotBlank @Email private String email;
 @NotBlank @Size(max=72) private String password;
 public String getEmail(){return email;} public void setEmail(String v){email=v;}
 public String getPassword(){return password;} public void setPassword(String v){password=v;}
}
