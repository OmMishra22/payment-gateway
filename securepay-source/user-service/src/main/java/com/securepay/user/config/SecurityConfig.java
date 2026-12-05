package com.securepay.user.config;
import com.securepay.user.security.JwtAuthenticationFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.client.RestTemplate;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
public class SecurityConfig {
 @Bean public SecurityFilterChain filterChain(HttpSecurity http,JwtAuthenticationFilter jwtFilter)throws Exception{
  http.csrf(csrf->csrf.disable()).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.requestMatchers(HttpMethod.POST,"/auth/register","/auth/login").permitAll().anyRequest().authenticated())
   .exceptionHandling(e->e
    .authenticationEntryPoint((request,response,exception)->response.sendError(HttpServletResponse.SC_UNAUTHORIZED,"Unauthorized"))
    .accessDeniedHandler((request,response,exception)->response.sendError(HttpServletResponse.SC_FORBIDDEN,"Forbidden")) )
   .addFilterBefore(jwtFilter,UsernamePasswordAuthenticationFilter.class);
  return http.build();
 }
 // Prevent Spring Boot from registering this security-chain filter a second time
 // as a container-wide servlet filter.
 @Bean public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter){
  FilterRegistrationBean<JwtAuthenticationFilter> registration=new FilterRegistrationBean<>(filter);
  registration.setEnabled(false);
  return registration;
 }
 @Bean public PasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder(12);}
 @Bean public RestTemplate restTemplate(){
  SimpleClientHttpRequestFactory factory=new SimpleClientHttpRequestFactory();factory.setConnectTimeout(5000);factory.setReadTimeout(10000);return new RestTemplate(factory);
 }
}
