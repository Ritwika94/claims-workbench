package com.protectyou.claims.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "repairer")
public class Repairer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String email;
    private String market;
    @Enumerated(EnumType.STRING)
    private ClaimType kind;

    protected Repairer() {}

    public Repairer(String name, String email, String market, ClaimType kind) {
        this.name = name; this.email = email; this.market = market; this.kind = kind;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getMarket() { return market; }
    public ClaimType getKind() { return kind; }
}
