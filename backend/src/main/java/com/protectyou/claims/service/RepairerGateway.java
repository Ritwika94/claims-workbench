package com.protectyou.claims.service;

import com.protectyou.claims.domain.Repairer;

/** Port to the partner-repairer network (email/API in real life). Slow and unreliable by nature. */
public interface RepairerGateway {
    void deliver(Repairer repairer, String claimNumber, String body) throws RepairerGatewayException;

    class RepairerGatewayException extends Exception {
        public RepairerGatewayException(String message) { super(message); }
    }
}
