package dev.lookalikewatch.alert;

import dev.lookalikewatch.candidate.Candidate;
import dev.lookalikewatch.dns.Observation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Records an alert once per candidate + reason + channel, then delivers it. */
@Service
public class AlertService {

    /** What happened to one alert. */
    public enum Outcome {
        /** Newly recorded and delivered. */
        SENT,
        /** Already delivered earlier on this channel; nothing sent. */
        DUPLICATE,
        /**
         * Delivery failed and the record was released. The caller must make sure the condition is
         * detected again (e.g. by not persisting the observation that triggered it).
         */
        FAILED
    }

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final AlertRepository repository;
    private final AlertSender sender;

    public AlertService(AlertRepository repository, AlertSender sender) {
        this.repository = repository;
        this.sender = sender;
    }

    public Outcome raise(Candidate candidate, Observation observation, AlertReason reason, Severity severity) {
        Alert alert = new Alert(candidate.brandName(), candidate.brandPrimaryDomain(), candidate.domain(),
                candidate.unicodeDomain(), severity, reason, candidate.detail(),
                observation.hasA(), observation.hasMx(), observation.resolvedIps(),
                observation.certIssuer(), observation.certNotBefore());

        var claimed = repository.tryRecord(candidate.id(), severity, reason, sender.channel(), alert.summary());
        if (claimed.isEmpty()) {
            return Outcome.DUPLICATE;
        }
        try {
            sender.send(alert);
            return Outcome.SENT;
        } catch (RuntimeException e) {
            repository.delete(claimed.get());
            log.warn("Alert delivery via {} failed for {} ({}): {}",
                    sender.channel(), candidate.domain(), reason, e.toString());
            return Outcome.FAILED;
        }
    }
}
