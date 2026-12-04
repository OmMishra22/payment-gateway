package com.securepay.user.service;
import com.securepay.user.model.User;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;
class JwtServiceTest {
 private static final String SECRET=Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
 @Test void tokenContainsIdentityAndRole(){
  JwtService service=new JwtService(SECRET,900000L);User user=new User("Test","customer@example.com","+91 9000000000");user.setId(42L);
  Claims claims=service.parseClaims(service.generateToken(user));
  assertEquals("customer@example.com",claims.getSubject());assertEquals(42L,((Number)claims.get("userId")).longValue());
  assertEquals("CUSTOMER",claims.get("role",String.class));assertNotNull(claims.getExpiration());
 }
 @Test void rejectsSigningKeysBelow256Bits(){
  String shortKey=Base64.getEncoder().encodeToString("short".getBytes());
  assertThrows(IllegalArgumentException.class,()->new JwtService(shortKey,900000L));
 }
 @Test void rejectsTokenLifetimeBelowOneMinute(){assertThrows(IllegalArgumentException.class,()->new JwtService(SECRET,1000L));}
}
