package com.affiliateLink.profile.internal.entity;

import com.affiliateLink.profile.internal.entity.enumStatus.status;
import jakarta.persistence.*;
import com.affiliateLink.profile.internal.entity.enums.Role;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonIgnore;


@Entity
@Table(name =  "profile_profiles")
@Inheritance(strategy = InheritanceType.JOINED)


public abstract class Profile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email" , nullable = false , unique = true, length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "status" , nullable = false , length = 20)
    private status statu = status.PENDING;

    @Column(name = "created_at" , nullable = false , updatable = false)
    private LocalDateTime createdAt;

    @JsonIgnore
    @Column(name = "password" , nullable = false, length = 255 )
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", length = 20)
    private Role role;


    protected Profile(){}

    @PrePersist
    protected void onCreate() {
        if (statu == null) {
            statu = status.PENDING;
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public status getStatu() {
        return statu;
    }

    public void setStatu(status statu) {
        this.statu = statu;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }


    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }


}


