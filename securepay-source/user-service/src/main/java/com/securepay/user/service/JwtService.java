package com.securepay.user.service;
import com.securepay.user.model.User;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.util.Date;

@Service
public class JwtService {
 private static final String DEVELOPMENT_SECRET="U2VjdXJlUGF5LURldi1Pbmx5LVNpZ25pbmctS2V5LURvLU5vdC1Vc2UtUHJvZHVjdGlvbg==";
 private final SecretKey key;
 private final long expirationMs;

 @Autowired
 public JwtService(Environment environment) {
  this(environment.getProperty("JWT_SECRET",DEVELOPMENT_SECRET),
       Long.parseLong(environment.getProperty("JWT_EXPIRATION_MS","900000")));
 }

 public JwtService(String secret,long expirationMs) {
  byte[] bytes=Decoders.BASE64.decode(secret);
  if(bytes.length<32)throw new IllegalArgumentException("JWT secret must decode to at least 256 bits");
  if(expirationMs<60000L)throw new IllegalArgumentException("JWT expiration must be at least 60 seconds");
  this.key=Keys.hmacShaKeyFor(bytes);
  this.expirationMs=expirationMs;
 }

 public String generateToken(User user) {
  long now=System.currentTimeMillis();
  return Jwts.builder().subject(user.getEmail()).claim("userId",user.getId()).claim("role",user.getRole())
   .issuedAt(new Date(now)).expiration(new Date(now+expirationMs)).signWith(key).compact();
 }

 public Claims parseClaims(String token) {
  return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
 }

 public long getExpirationSeconds(){return expirationMs/1000L;}
}
