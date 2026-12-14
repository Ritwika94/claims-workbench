package com.protectyou.claims.domain;

/** A business rule was violated. Maps to HTTP 422 with a stable machine-readable {@code code}. */
public class DomainRuleException extends RuntimeException {
    private final String code;

    public DomainRuleException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() { return code; }
}
