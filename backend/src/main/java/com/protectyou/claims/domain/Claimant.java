package com.protectyou.claims.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "claimant")
public class Claimant {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "full_name")
    private String fullName;
    private String email;
    private String phone;

    protected Claimant() {}

    public Claimant(String fullName, String email, String phone) {
        this.fullName = fullName; this.email = email; this.phone = phone;
    }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
}
