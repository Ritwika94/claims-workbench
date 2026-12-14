package com.protectyou.claims.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "adjuster")
public class Adjuster {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String email;
    private String market;
    @Column(name = "authority_limit")
    private BigDecimal authorityLimit;

    protected Adjuster() {}

    public Adjuster(String name, String email, String market, BigDecimal authorityLimit) {
        this.name = name; this.email = email; this.market = market; this.authorityLimit = authorityLimit;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getMarket() { return market; }
    public BigDecimal getAuthorityLimit() { return authorityLimit; }
}
