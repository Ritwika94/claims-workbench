package com.protectyou.claims.service;

import com.protectyou.claims.config.AppProperties;
import com.protectyou.claims.domain.Repairer;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Stand-in partner API: adds latency and fails a configurable fraction of calls so retry paths are exercised. */
@Component
public class SimulatedRepairerGateway implements RepairerGateway {
    private static final Logger log = LoggerFactory.getLogger(SimulatedRepairerGateway.class);
    private final AppProperties props;

    public SimulatedRepairerGateway(AppProperties props) { this.props = props; }

    @Override
    public void deliver(Repairer repairer, String claimNumber, String body) throws RepairerGatewayException {
        try {
            Thread.sleep(props.repairerGateway().latencyMs());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RepairerGatewayException("Interrupted while contacting partner");
        }
        if (ThreadLocalRandom.current().nextDouble() < props.repairerGateway().failureRate()) {
            throw new RepairerGatewayException("Partner gateway timeout contacting " + repairer.getName());
        }
        log.info("Delivered message for {} to {} <{}>", claimNumber, repairer.getName(), repairer.getEmail());
    }
}
