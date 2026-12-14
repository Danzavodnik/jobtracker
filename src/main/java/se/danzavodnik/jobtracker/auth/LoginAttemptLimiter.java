package se.danzavodnik.jobtracker.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Begränsar antalet misslyckade inloggningar per e-postadress och per IP-adress inom ett tidsfönster.
 *
 * Lagras i minnet: fungerar för EN instans av appen. Körs flera instanser behövs en delad
 * lagring (t.ex. Redis) eller ett bibliotek som Bucket4j.
 */
@Component
public class LoginAttemptLimiter {

    private final Clock clock;
    private final int maxFailuresPerEmail;
    private final int maxFailuresPerIp;
    private final Duration window;

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(Clock clock,
                               @Value("${jobtracker.login.max-failures-per-email:5}") int maxFailuresPerEmail,
                               @Value("${jobtracker.login.max-failures-per-ip:50}") int maxFailuresPerIp,
                               @Value("${jobtracker.login.window:15m}") Duration window) {
        this.clock = clock;
        this.maxFailuresPerEmail = maxFailuresPerEmail;
        this.maxFailuresPerIp = maxFailuresPerIp;
        this.window = window;
    }

    public void checkAllowed(String email, String ip) {
        if (recentFailures(emailKey(email)) >= maxFailuresPerEmail
                || recentFailures(ipKey(ip)) >= maxFailuresPerIp) {
            throw new TooManyLoginAttemptsException(window);
        }
    }

    public void recordFailure(String email, String ip) {
        Instant now = Instant.now(clock);
        add(emailKey(email), now);
        add(ipKey(ip), now);
    }

    public void recordSuccess(String email) {
        failures.remove(emailKey(email));
    }

    private int recentFailures(String key) {
        Deque<Instant> attempts = failures.get(key);
        if (attempts == null) {
            return 0;
        }
        synchronized (attempts) {
            prune(attempts);
            if (attempts.isEmpty()) {
                failures.remove(key, attempts);   // städa så att minnet inte växer för evigt
            }
            return attempts.size();
        }
    }

    private void add(String key, Instant time) {
        Deque<Instant> attempts = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (attempts) {
            prune(attempts);
            attempts.addLast(time);
        }
    }

    private void prune(Deque<Instant> attempts) {
        Instant cutoff = Instant.now(clock).minus(window);
        while (!attempts.isEmpty() && !attempts.peekFirst().isAfter(cutoff)) {
            attempts.removeFirst();
        }
    }

    private static String emailKey(String email) {
        return "email:" + email;
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }
}
