package dev.lookalikewatch.alert;

import dev.lookalikewatch.candidate.Candidate;
import dev.lookalikewatch.dns.Observation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Records an alert once per candidate + reason + channel, then delivers it. */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final AlertRepository repository;
    private final AlertSender sender;

    public AlertService(AlertRepository repository, AlertSender sender) {
        this.repository = repository;
        this.sender = sender;
    }

    /** @return true when a new alert was delivered, false when deduped or delivery failed */
    public boolean raise(Candidate candidate, Observation observation, AlertReason reason, Severity severity) {
        Alert alert = new Alert(candidate.brandName(), candidate.brandPrimaryDomain(), candidate.domain(),
                candidate.unicodeDomain(), severity, reason, candidate.detail(),
                observation.hasA(), observation.hasMx(), observation.resolvedIps(),
                observation.certIssuer(), observation.certNotBefore());

        var claimed = repository.tryRecord(candidate.id(), severity, reason, sender.channel(), alert.summary());
        if (claimed.isEmpty()) {
            return false;
        }
        try {
            sender.send(alert);
            return true;
        } catch (RuntimeException e) {
            repository.delete(claimed.get());
            log.warn("Alert delivery via {} failed for {} ({}); will retry next run: {}",
                    sender.channel(), candidate.domain(), reason, e.toString());
            return false;
        }
    }
}
