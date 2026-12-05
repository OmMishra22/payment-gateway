package com.securepay.user.model;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Entity
@Table(name="users",indexes={@Index(name="idx_email_unique",columnList="email",unique=true)})
public class User {
 @Id @GeneratedValue(strategy=GenerationType.AUTO) private Long id;
 @NotBlank(message="Name is required") private String name;
 @NotBlank(message="Email is required") @Email(message="Email must be valid") private String email;
 @NotBlank(message="Phone is required") @Pattern(regexp="^[0-9\\-\\+\\s\\(\\)]+$",message="Phone number format is invalid") private String phone;
 @JsonIgnore @Column(name="password_hash",length=100) private String passwordHash;
 @Column(nullable=false,length=20) private String role="CUSTOMER";
 @DecimalMin(value="0.00",message="Balance cannot be negative") @Column(precision=19,scale=2) private BigDecimal balance=new BigDecimal("0.00");
 private Long createdAt; private Long updatedAt;
 public User(){this.balance=new BigDecimal("0.00");this.role="CUSTOMER";this.createdAt=System.currentTimeMillis();this.updatedAt=System.currentTimeMillis();}
 public User(String name,String email,String phone){this();this.name=name;this.email=email;this.phone=phone;}
 public Long getId(){return id;} public void setId(Long v){id=v;}
 public String getName(){return name;} public void setName(String v){name=v;}
 public String getEmail(){return email;} public void setEmail(String v){email=v;}
 public String getPhone(){return phone;} public void setPhone(String v){phone=v;}
 @JsonIgnore public String getPasswordHash(){return passwordHash;} public void setPasswordHash(String v){passwordHash=v;}
 public String getRole(){return role;} public void setRole(String v){role=v;}
 public BigDecimal getBalance(){return balance;} public void setBalance(BigDecimal v){balance=v;}
 public Long getCreatedAt(){return createdAt;} public void setCreatedAt(Long v){createdAt=v;}
 public Long getUpdatedAt(){return updatedAt;} public void setUpdatedAt(Long v){updatedAt=v;}
}
