package com.securepay.user.security;
import com.securepay.user.service.JwtService;
import io.jsonwebtoken.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
 private final JwtService jwtService;
 public JwtAuthenticationFilter(JwtService service){this.jwtService=service;}
 @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
  String header=request.getHeader("Authorization");
  if(header==null||!header.startsWith("Bearer ")){chain.doFilter(request,response);return;}
  try{
   Claims claims=jwtService.parseClaims(header.substring(7).trim());
   String email=claims.getSubject(),role=claims.get("role",String.class);
   if(email==null||email.isBlank()||!("CUSTOMER".equals(role)||"ADMIN".equals(role)))SecurityContextHolder.clearContext();
   else if(SecurityContextHolder.getContext().getAuthentication()==null){
    var auth=new UsernamePasswordAuthenticationToken(email,null,List.of(new SimpleGrantedAuthority("ROLE_"+role)));
    SecurityContextHolder.getContext().setAuthentication(auth);
   }
  }catch(JwtException|IllegalArgumentException ex){SecurityContextHolder.clearContext();}
  chain.doFilter(request,response);
 }
}
