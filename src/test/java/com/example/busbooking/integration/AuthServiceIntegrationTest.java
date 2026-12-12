package com.example.busbooking.integration;

import com.example.busbooking.dto.auth.request.LoginRequest;
import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.dto.auth.request.VerifyEmailRequest;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.DuplicateEmailException;
import com.example.busbooking.exception.EmailDeliveryException;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.exception.InvalidVerificationCodeException;
import com.example.busbooking.exception.VerificationRateLimitException;
import com.example.busbooking.notification.SmtpEmailVerificationSender;
import com.example.busbooking.repository.EmailOutboxRepository;
import com.example.busbooking.repository.EmailVerificationRepository;
import com.example.busbooking.repository.RoleRepository;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.security.BCryptPasswordHasher;
import com.example.busbooking.security.HmacVerificationCodeProvider;
import com.example.busbooking.security.JwtService;
import com.example.busbooking.service.AuthService;
import com.example.busbooking.service.EmailOutboxDispatcher;
import com.example.busbooking.service.EmailVerificationService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import javax.sql.DataSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
class AuthServiceIntegrationTest {
    private static final String EMAIL = "auth.phase1.user@example.com";
    private static final int MAX_SEND_ATTEMPTS = 5;
    private static final Duration RETRY_BASE_DELAY = Duration.ofSeconds(30);
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private EmailVerificationRepository verificationRepository;
    @MockitoSpyBean private EmailOutboxRepository outboxRepository;
    @MockitoSpyBean private BCryptPasswordHasher passwords;
    @MockitoSpyBean private HmacVerificationCodeProvider codes;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @MockitoBean private Clock clock;
    @MockitoBean private SmtpEmailVerificationSender sender;
    @MockitoSpyBean private JwtService jwt;
    @Autowired private EmailVerificationService verification;
    @Autowired private EmailOutboxDispatcher dispatcher;
    @Autowired private AuthService auth;

    private volatile Instant now;
    private final List<Delivery> deliveries = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        cleanFixtures();
        now = Instant.parse("2026-10-22T00:00:00Z");
        when(clock.instant()).thenAnswer(call -> now);
        recordDeliveries();
    }

    private void recordDeliveries() {
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            deliveries.add(new Delivery(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
            return null;
        }).when(sender).send(anyString(), anyString(), any());
    }

    @AfterEach
    void cleanFixtures() {
        jdbc.update("DELETE FROM users WHERE email LIKE 'auth.phase1.%@example.com'");
        deliveries.clear();
    }

    @Test
    void registrationSendsOtpAndLoginSucceedsOnlyAfterOneTimeVerification() {
        var registered = auth.register(request(EMAIL));
        assertThat(registered.emailVerified()).isFalse();
        // Registration only queues the mail; nothing is sent until the outbox runs.
        assertThat(deliveries).isEmpty();
        deliver();
        assertThat(deliveries).hasSize(1);
        UserEntity stored = users.findByEmail(EMAIL).orElseThrow();
        assertThat(passwords.matches("Password123", stored.getPasswordHash())).isTrue();
        assertThat(stored.getRole().getName()).isEqualTo(RoleName.USER);
        String digest = jdbc.queryForObject("SELECT code_hash FROM email_verifications WHERE user_id = ?", String.class, stored.getId());
        assertThat(digest).matches("[a-f0-9]{64}").isNotEqualTo(deliveries.getFirst().code());
        assertThatThrownBy(() -> auth.login(login())).isInstanceOf(InvalidCredentialsException.class);
        verify(jwt, never()).issue(anyLong());
        verifyLatest();
        assertThat(users.findByEmail(EMAIL).orElseThrow().isEmailVerified()).isTrue();
        assertThat(auth.login(login()).user().emailVerified()).isTrue();
        verify(jwt).issue(stored.getId());
        assertThatThrownBy(this::verifyLatest).isInstanceOf(InvalidVerificationCodeException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM email_verifications WHERE user_id = ?", Long.class, stored.getId())).isZero();
    }

    @Test
    void wrongAttemptsPersistAndFiveFailuresBlockEvenCorrectCode() {
        auth.register(request(EMAIL));
        deliver();
        String code = deliveries.getFirst().code();
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThatThrownBy(() -> verification.verify(new VerifyEmailRequest(EMAIL, wrong)))
                    .isInstanceOf(InvalidVerificationCodeException.class);
            assertThat(jdbc.queryForObject("SELECT failed_attempts FROM email_verifications WHERE user_id = ?",
                    Integer.class, users.findByEmail(EMAIL).orElseThrow().getId())).isEqualTo(attempt);
        }
        assertThatThrownBy(this::verifyLatest).isInstanceOf(InvalidVerificationCodeException.class);
        assertThat(users.findByEmail(EMAIL).orElseThrow().isEmailVerified()).isFalse();
    }

    @Test
    void expiresExactlyAtTenMinutesWithoutSleeping() {
        auth.register(request(EMAIL));
        deliver();
        now = now.plus(Duration.ofMinutes(10));
        assertThatThrownBy(this::verifyLatest).isInstanceOf(InvalidVerificationCodeException.class);
    }

    @Test
    void rejectsOtpThatExpiresWhileVerificationWaitsForTheAccountLock() throws Exception {
        auth.register(request(EMAIL));
        deliver();
        long userId = users.findByEmail(EMAIL).orElseThrow().getId();
        var executor = Executors.newSingleThreadExecutor();
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            int lockerPid;
            try (var query = connection.createStatement(); var result = query.executeQuery("SELECT pg_backend_pid()")) {
                result.next();
                lockerPid = result.getInt(1);
            }
            try (var query = connection.prepareStatement("SELECT id FROM users WHERE id = ? FOR UPDATE")) {
                query.setLong(1, userId);
                query.executeQuery().close();
            }
            Future<?> attempt = executor.submit(this::verifyLatest);
            // Observe a real database lock wait before advancing time; no timing-based sleep.
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> jdbc.queryForObject(
                    "SELECT count(*) FROM pg_stat_activity WHERE ? = ANY(pg_blocking_pids(pid))",
                    Long.class, lockerPid) > 0);
            now = now.plus(Duration.ofMinutes(10));
            connection.commit();
            assertThatThrownBy(() -> attempt.get(5, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).hasCauseInstanceOf(InvalidVerificationCodeException.class);
            assertThat(users.findById(userId).orElseThrow().isEmailVerified()).isFalse();
            assertThat(jdbc.queryForObject("SELECT failed_attempts FROM email_verifications WHERE user_id = ?",
                    Integer.class, userId)).isZero();
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void resendingHasCooldownAndInvalidatesPreviousChallenge() {
        auth.register(request(EMAIL));
        deliver();
        String oldCode = deliveries.getFirst().code();
        assertThatThrownBy(() -> verification.resend(EMAIL)).isInstanceOf(VerificationRateLimitException.class);
        assertThat(deliveries).hasSize(1);
        now = now.plus(Duration.ofSeconds(60));
        // Deterministic replacement guarantees this test never flakes on a random OTP collision.
        String replacement = oldCode.equals("000000") ? "111111" : "000000";
        doReturn(replacement).when(codes).generate();
        verification.resend(" AUTH.PHASE1.USER@EXAMPLE.COM ");
        // The previous code stops working as soon as a new one is requested.
        assertThatThrownBy(() -> verification.verify(new VerifyEmailRequest(EMAIL, oldCode)))
                .isInstanceOf(InvalidVerificationCodeException.class);
        deliver();
        assertThat(deliveries).hasSize(2);
        assertThatThrownBy(() -> verification.verify(new VerifyEmailRequest(EMAIL, oldCode)))
                .isInstanceOf(InvalidVerificationCodeException.class);
        verifyLatest();
    }

    @Test
    void resendingAfterLockoutRestoresAttemptsButNotBeforeCooldown() {
        auth.register(request(EMAIL));
        deliver();
        String wrong = deliveries.getFirst().code().equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> verification.verify(new VerifyEmailRequest(EMAIL, wrong)))
                    .isInstanceOf(InvalidVerificationCodeException.class);
        }
        now = now.plus(Duration.ofSeconds(60));
        verification.resend(EMAIL);
        deliver();
        verifyLatest();
        assertThat(users.findByEmail(EMAIL).orElseThrow().isEmailVerified()).isTrue();
    }

    @Test
    void verifiedUnknownAndInactiveAccountsDoNotReceiveResendMail() {
        verification.resend("auth.phase1.missing@example.com");
        auth.register(request(EMAIL));
        deliver();
        verifyLatest();
        now = now.plus(Duration.ofMinutes(1));
        verification.resend(EMAIL);
        deliver();
        assertThat(deliveries).hasSize(1);
        jdbc.update("UPDATE users SET status = 'INACTIVE' WHERE email = ?", EMAIL);
        assertThatThrownBy(() -> auth.login(login())).isInstanceOf(InvalidCredentialsException.class);
        verify(jwt, never()).issue(anyLong());
    }

    @Test
    void inactivePendingUserCannotVerifyOrReceiveResend() {
        auth.register(request(EMAIL));
        deliver();
        jdbc.update("UPDATE users SET status = 'INACTIVE' WHERE email = ?", EMAIL);
        assertThatThrownBy(this::verifyLatest).isInstanceOf(InvalidVerificationCodeException.class);
        now = now.plus(Duration.ofMinutes(1));
        verification.resend(EMAIL);
        deliver();
        assertThat(deliveries).hasSize(1);
    }

    @Test
    void legacyUnverifiedUserCanRequestFirstChallengeAfterMigration() {
        users.save(new UserEntity(null, "Hoang", EMAIL, passwords.hash("Password123"), "0901234567",
                roles.findByName(RoleName.USER).orElseThrow(), UserStatus.ACTIVE, false));
        assertThatThrownBy(() -> verification.verify(new VerifyEmailRequest(EMAIL, "012345")))
                .isInstanceOf(InvalidVerificationCodeException.class);
        verification.resend(EMAIL);
        deliver();
        assertThat(deliveries).hasSize(1);
        verifyLatest();
        assertThat(auth.login(login()).user().emailVerified()).isTrue();
    }

    @Test
    void concurrentResendSendsOnlyOneEmailAndCooldownIsAtomic() throws Exception {
        auth.register(request(EMAIL));
        deliver();
        now = now.plus(Duration.ofSeconds(60));
        CyclicBarrier start = new CyclicBarrier(2);
        var outcomes = parallel(() -> {
            await(start);
            try { verification.resend(EMAIL); return "sent"; }
            catch (VerificationRateLimitException limited) { return "limited"; }
        });
        assertThat(outcomes).containsExactlyInAnyOrder("sent", "limited");
        deliver();
        assertThat(deliveries).hasSize(2);
    }

    @Test
    void workerSkipsLockedMailAndSendsItAfterRelease() throws Exception {
        long locked = auth.register(request(EMAIL)).id();
        String other = "auth.phase1.other@example.com";
        auth.register(request(other));
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var lock = connection.prepareStatement("SELECT user_id FROM email_outbox WHERE user_id = ? FOR UPDATE")) {
                lock.setLong(1, locked);
                try (var rows = lock.executeQuery()) {
                    assertThat(rows.next()).isTrue();
                }
            }
            var executor = Executors.newSingleThreadExecutor();
            try {
                var run = executor.submit(dispatcher::dispatchDue);
                assertThat(run.get(5, TimeUnit.SECONDS).sent()).isEqualTo(1);
                assertThat(deliveries).extracting(Delivery::email).containsExactly(other);
            } finally {
                connection.rollback();
                executor.shutdownNow();
                assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
            }
        }
        assertThat(deliver().sent()).isEqualTo(1);
        assertThat(deliveries).extracting(Delivery::email).containsExactly(other, EMAIL);
    }

    @Test
    void completingAnOldClaimPreservesTheResendRequest() {
        auth.register(request(EMAIL));
        var claim = outboxRepository.claimNext(now, MAX_SEND_ATTEMPTS, attempt -> RETRY_BASE_DELAY).orElseThrow();
        now = now.plus(EmailVerificationService.RESEND_COOLDOWN);
        verification.resend(EMAIL);
        outboxRepository.complete(claim);
        assertThat(deliver().sent()).isEqualTo(1);
        verifyLatest();
    }

    @Test
    void smtpFailureKeepsTheMailQueuedAndItIsRetriedAfterTheDelay() {
        // Registration succeeds while the mail server is down.
        auth.register(request(EMAIL));
        doThrow(new EmailDeliveryException()).when(sender).send(anyString(), anyString(), any());
        assertThat(deliver().failed()).isEqualTo(1);
        assertThat(users.findByEmail(EMAIL)).isPresent();
        assertThatThrownBy(() -> auth.login(login())).isInstanceOf(InvalidCredentialsException.class);
        recordDeliveries();
        // Not retried before the retry delay has passed.
        assertThat(deliver().sent()).isZero();
        now = now.plus(RETRY_BASE_DELAY);
        assertThat(deliver().sent()).isEqualTo(1);
        verifyLatest();
        assertThat(auth.login(login()).user().emailVerified()).isTrue();
    }

    @Test
    void mailIsDroppedAfterTheLastAttemptAndResendQueuesItAgain() {
        auth.register(request(EMAIL));
        doThrow(new EmailDeliveryException()).when(sender).send(anyString(), anyString(), any());
        for (int attempt = 1; attempt <= MAX_SEND_ATTEMPTS; attempt++) {
            assertThat(deliver().failed()).isEqualTo(1);
            now = now.plus(Duration.ofMinutes(10));
        }
        assertThat(deliver()).isEqualTo(new EmailOutboxDispatcher.Result(0, 0, 1));
        recordDeliveries();
        assertThat(deliver().sent()).isZero();
        verification.resend(EMAIL);
        assertThat(deliver().sent()).isEqualTo(1);
        verifyLatest();
    }

    @Test
    void invalidChallengeExpiryLeavesThePendingChallengeIntact() {
        long userId = auth.register(request(EMAIL)).id();
        var original = verificationRepository.findChallenge(userId).orElseThrow();
        assertThatThrownBy(() -> verificationRepository.resetChallenge(userId, now, now))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("ck_email_verification_expiry");
        assertThat(verificationRepository.findChallenge(userId)).contains(original);
    }

    @Test
    void outboxFailureRollsBackAccountAndChallenge() {
        var pending = new UserEntity(null, "Hoang", EMAIL, passwords.hash("Password123"), "0901234567",
                roles.findByName(RoleName.USER).orElseThrow(), UserStatus.ACTIVE, false);
        doThrow(new DataIntegrityViolationException("Outbox unavailable"))
                .when(outboxRepository).enqueue(anyLong(), any());
        assertThatThrownBy(() -> verification.register(pending))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessage("Outbox unavailable");
        assertThat(pending.getId()).isNotNull();
        assertThat(users.findByEmail(EMAIL)).isEmpty();
        assertThat(verificationRepository.findChallenge(pending.getId())).isEmpty();
    }

    @Test
    void concurrentRegistrationCreatesExactlyOneAccountAndOneMail() throws Exception {
        // Both requests must pass the email pre-check before either inserts its user.
        CyclicBarrier bothChecked = new CyclicBarrier(2);
        doAnswer(call -> {
            await(bothChecked);
            return call.callRealMethod();
        }).when(passwords).hash("Password123");
        List<String> outcomes = parallel(() -> {
            try { auth.register(request(EMAIL)); return "created"; }
            catch (DuplicateEmailException duplicate) { return "duplicate"; }
        });
        assertThat(outcomes).containsExactlyInAnyOrder("created", "duplicate");
        deliver();
        assertThat(deliveries).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Long.class, EMAIL)).isEqualTo(1L);
    }

    @Test
    void concurrentVerificationConsumesCodeOnlyOnce() throws Exception {
        auth.register(request(EMAIL));
        deliver();
        CyclicBarrier start = new CyclicBarrier(2);
        var outcomes = parallel(() -> {
            await(start);
            try { verifyLatest(); return "verified"; }
            catch (InvalidVerificationCodeException rejected) { return "rejected"; }
        });
        assertThat(outcomes).containsExactlyInAnyOrder("verified", "rejected");
    }

    private EmailOutboxDispatcher.Result deliver() {
        return dispatcher.dispatchDue();
    }

    private RegisterRequest request(String email) {
        return new RegisterRequest("Nguyễn Văn Huy Hoàng", email, "Password123", "+84901234567");
    }

    private LoginRequest login() { return new LoginRequest(EMAIL, "Password123"); }

    private void verifyLatest() {
        verification.verify(new VerifyEmailRequest(EMAIL, deliveries.getLast().code()));
    }

    private static void await(CyclicBarrier barrier) {
        try { barrier.await(5, TimeUnit.SECONDS); }
        catch (Exception error) { throw new IllegalStateException("Concurrent test barrier failed", error); }
    }

    private static List<String> parallel(Callable<String> operation) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executor.submit(operation);
            Future<String> second = executor.submit(operation);
            return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent test executor did not terminate");
            }
        }
    }

    private record Delivery(String email, String code, Instant expiresAt) {
        @Override public String toString() { return "Delivery[REDACTED]"; }
    }
}
