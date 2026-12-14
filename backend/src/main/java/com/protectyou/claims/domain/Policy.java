package com.protectyou.claims.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "policy")
public class Policy {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "policy_number")
    private String policyNumber;
    @Column(name = "holder_name")
    private String holderName;
    @Enumerated(EnumType.STRING)
    private ClaimType product;
    private String market;
    private String currency;
    @Column(name = "sum_insured")
    private BigDecimal sumInsured;
    private BigDecimal deductible;
    @Column(name = "start_date")
    private LocalDate startDate;
    @Column(name = "end_date")
    private LocalDate endDate;

    protected Policy() {}

    public Policy(String policyNumber, String holderName, ClaimType product, String market, String currency,
                  BigDecimal sumInsured, BigDecimal deductible, LocalDate startDate, LocalDate endDate) {
        this.policyNumber = policyNumber; this.holderName = holderName; this.product = product;
        this.market = market; this.currency = currency; this.sumInsured = sumInsured;
        this.deductible = deductible; this.startDate = startDate; this.endDate = endDate;
    }

    public boolean covers(LocalDate date) {
        return !date.isBefore(startDate) && !date.isAfter(endDate);
    }

    public Long getId() { return id; }
    public String getPolicyNumber() { return policyNumber; }
    public String getHolderName() { return holderName; }
    public ClaimType getProduct() { return product; }
    public String getMarket() { return market; }
    public String getCurrency() { return currency; }
    public BigDecimal getSumInsured() { return sumInsured; }
    public BigDecimal getDeductible() { return deductible; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
}
