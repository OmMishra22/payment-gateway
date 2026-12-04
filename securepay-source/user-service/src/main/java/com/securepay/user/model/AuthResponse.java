package com.securepay.user.model;
public class AuthResponse {
 private final String accessToken; private final String tokenType="Bearer"; private final long expiresIn;
 private final Long userId; private final String email; private final String role;
 public AuthResponse(String token,long expires,Long id,String email,String role){this.accessToken=token;this.expiresIn=expires;this.userId=id;this.email=email;this.role=role;}
 public String getAccessToken(){return accessToken;} public String getTokenType(){return tokenType;}
 public long getExpiresIn(){return expiresIn;} public Long getUserId(){return userId;}
 public String getEmail(){return email;} public String getRole(){return role;}
}
