package com.securepay.user.controller;
import com.securepay.user.exception.*;
import com.securepay.user.model.*;
import com.securepay.user.repository.UserRepository;
import com.securepay.user.service.BalanceService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import java.math.BigDecimal;
import java.net.URI;
import java.util.*;
@RestController
@RequestMapping("/users")
public class UserController {
 private final UserRepository users;private final RestTemplate rest;private final BalanceService balances;
 public UserController(UserRepository users,RestTemplate rest,BalanceService balances){this.users=users;this.rest=rest;this.balances=balances;}
 @GetMapping public ResponseEntity<List<User>> getAllUsers(Authentication auth){requireAdmin(auth);return ResponseEntity.ok(users.findAll());}
 @GetMapping("/{id}") public ResponseEntity<User> getUser(@PathVariable Long id,Authentication auth){requireOwnerOrAdmin(id,auth);return ResponseEntity.ok(findUser(id));}
 @GetMapping("/{id}/balance") public ResponseEntity<Map<String,Object>> getUserBalance(@PathVariable Long id,Authentication auth){
  requireOwnerOrAdmin(id,auth);User user=findUser(id);Map<String,Object> out=new HashMap<>();
  out.put("userId",id);out.put("name",user.getName());out.put("email",user.getEmail());out.put("balance",balances.calculateBalance(id));out.put("timestamp",System.currentTimeMillis());return ResponseEntity.ok(out);
 }
 // Manual ledger credits are administrative development operations only.
 @PostMapping("/{id}/deposit") public ResponseEntity<Map<String,Object>> depositFunds(@PathVariable Long id,@Valid @RequestBody DepositRequest request,Authentication auth){
  requireAdmin(auth);User user=findUser(id);String description=request.getDescription();if(description==null||description.isBlank())description="Administrative deposit";
  balances.performDeposit(id,request.getAmount(),description);Map<String,Object> out=new HashMap<>();
  out.put("userId",id);out.put("name",user.getName());out.put("depositAmount",request.getAmount());out.put("description",description);
  out.put("newBalance",balances.calculateBalance(id));out.put("message","Deposit successful");out.put("timestamp",System.currentTimeMillis());return ResponseEntity.ok(out);
 }
 @GetMapping("/system/balance") public ResponseEntity<Map<String,Object>> getSystemBalance(Authentication auth){
  requireAdmin(auth);BigDecimal amount=balances.getSystemAccountBalance();Map<String,Object> out=new HashMap<>();
  out.put("systemAccountId",0);out.put("systemBalance",amount);out.put("totalPlatformDeposits",amount.abs());
  out.put("description","SYSTEM account balance represents total platform liability.");out.put("timestamp",System.currentTimeMillis());return ResponseEntity.ok(out);
 }
 @PostMapping("/{id}/payments") public ResponseEntity<UserPaymentResponse> initiatePayment(@PathVariable Long id,@Valid @RequestBody UserPaymentRequest request,Authentication auth){
  requireOwner(id,auth);users.findById(request.getToUserId()).orElseThrow(()->new ResourceNotFoundException("Recipient user not found with ID: "+request.getToUserId()));
  request.setFromUserId(id);BigDecimal current=balances.calculateBalance(id);
  if(current.compareTo(request.getAmount())<0)throw new ValidationException("Insufficient balance. Current balance: "+current+", Required: "+request.getAmount());
  HttpHeaders headers=new HttpHeaders();headers.setContentType(MediaType.APPLICATION_JSON);headers.setBasicAuth("payment","payment-password");
  UserPaymentResponse response=rest.postForObject(URI.create("http://payment-service:8080/payments"),new HttpEntity<>(request,headers),UserPaymentResponse.class);
  return ResponseEntity.ok(response);
 }
 @GetMapping("/{id}/history") public ResponseEntity<String> getPaymentHistory(@PathVariable Long id,Authentication auth){
  requireOwnerOrAdmin(id,auth);findUser(id);String url=String.format("http://payment-service:8080/payments/history/%d",id);
  HttpHeaders headers=new HttpHeaders();headers.setBasicAuth("payment","payment-password");
  return ResponseEntity.ok(rest.exchange(URI.create(url),HttpMethod.GET,new HttpEntity<>(headers),String.class).getBody());
 }
 private User findUser(Long id){return users.findById(id).orElseThrow(()->new ResourceNotFoundException("User not found with ID: "+id));}
 private void requireOwner(Long id,Authentication auth){if(!findUser(id).getEmail().equalsIgnoreCase(auth.getName()))throw new AccessDeniedException("You may only operate on your own account");}
 private void requireOwnerOrAdmin(Long id,Authentication auth){if(!isAdmin(auth))requireOwner(id,auth);}
 private void requireAdmin(Authentication auth){if(!isAdmin(auth))throw new AccessDeniedException("Administrator role is required");}
 private boolean isAdmin(Authentication auth){return auth.getAuthorities().stream().anyMatch(a->"ROLE_ADMIN".equals(a.getAuthority()));}
}
