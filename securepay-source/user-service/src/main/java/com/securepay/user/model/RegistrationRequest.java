package com.securepay.user.model;
import jakarta.validation.constraints.*;
public class RegistrationRequest {
 @NotBlank @Size(max=120) private String name;
 @NotBlank @Email @Size(max=254) private String email;
 @NotBlank @Pattern(regexp="^[0-9\\-\\+\\s\\(\\)]+$") @Size(max=30) private String phone;
 @NotBlank @Size(min=12,max=72) private String password;
 public String getName(){return name;} public void setName(String v){name=v;}
 public String getEmail(){return email;} public void setEmail(String v){email=v;}
 public String getPhone(){return phone;} public void setPhone(String v){phone=v;}
 public String getPassword(){return password;} public void setPassword(String v){password=v;}
}
