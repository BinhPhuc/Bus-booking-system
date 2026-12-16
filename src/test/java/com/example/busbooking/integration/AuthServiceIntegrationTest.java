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
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private EmailVerificationRepository emailVerificationRepository;
    @MockitoSpyBean private EmailOutboxRepository emailOutboxRepository;
    @MockitoSpyBean private BCryptPasswordHasher bCryptPasswordHasher;
    @MockitoSpyBean private HmacVerificationCodeProvider hmacVerificationCodeProvider;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private DataSource dataSource;
    @MockitoBean private Clock clock;
    @MockitoBean private SmtpEmailVerificationSender smtpEmailVerificationSender;
    @MockitoSpyBean private JwtService jwtService;
    @Autowired private EmailVerificationService emailVerificationService;
    @Autowired private EmailOutboxDispatcher emailOutboxDispatcher;
    @Autowired private AuthService authService;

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
        }).when(smtpEmailVerificationSender).send(anyString(), anyString(), any());
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM users WHERE email LIKE 'auth.phase1.%@example.com'");
        deliveries.clear();
    }

    @Test
    void registrationSendsOtpAndLoginSucceedsOnlyAfterOneTimeVerification() {
        var registered = authService.register(request(EMAIL));
        assertThat(registered.emailVerified()).isFalse();
        // Registration only queues the mail; nothing is sent until the outbox runs.
        assertThat(deliveries).isEmpty();
        deliver();
        assertThat(deliveries).hasSize(1);
        UserEntity stored = userRepository.findByEmail(EMAIL).orElseThrow();
        assertThat(bCryptPasswordHasher.matches("Password123", stored.getPasswordHash())).isTrue();
        assertThat(stored.getRole().getName()).isEqualTo(RoleName.USER);
        String digest = jdbcTemplate.queryForObject("SELECT code_hash FROM email_verifications WHERE user_id = ?", String.class, stored.getId());
        assertThat(digest).matches("[a-f0-9]{64}").isNotEqualTo(deliveries.getFirst().code());
        assertThatThrownBy(() -> authService.login(login())).isInstanceOf(InvalidCredentialsException.class);
        verify(jwtService, never()).issue(anyLong());
        verifyLatest();
        assertThat(userRepository.findByEmail(EMAIL).orElseThrow().isEmailVerified()).isTrue();
        assertThat(authService.login(login()).user().emailVerified()).isTrue();
        verify(jwtService).issue(stored.getId());
        assertThatThrownBy(this::verifyLatest).isInstanceOf(InvalidVerificationCodeException.class);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM email_verifications WHERE user_id = ?", Long.class, stored.getId())).isZero();
    }

    @Test
    void wrongAttemptsPersistAndFiveFailuresBlockEvenCorrectCode() {
        authService.register(request(EMAIL));
        deliver();
        String code = deliveries.getFirst().code();
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThatThrownBy(() -> emailVerificationService.verify(new VerifyEmailRequest(EMAIL, wrong)))
                    .isInstanceOf(InvalidVerificationCodeException.class);
            assertThat(jdbcTemplate.queryForObject("SELECT failed_attempts FROM email_verifications WHERE user_id = ?",
                    Integer.class, userRepository.findByEmail(EMAIL).orElseThrow().getId())).isEqualTo(attempt);
        }
        assertThatThrownBy(this::verifyLatest).isInstanceOf(InvalidVerificationCodeException.class);
        assertThat(userRepository.findByEmail(EMAIL).orElseThrow().isEmailVerified()).isFalse();
    }

    @Test
    void expiresExactlyAtTenMinutesWithoutSleeping() {
        authService.register(request(EMAIL));
        deliver();
        now = now.plus(Duration.ofMinutes(10));
        assertThatThrownBy(this::verifyLatest).isInstanceOf(InvalidVerificationCodeException.class);
    }

    @Test
    void rejectsOtpThatExpiresWhileVerificationWaitsForTheAccountLock() throws Exception {
        authService.register(request(EMAIL));
        deliver();
        long userId = userRepository.findByEmail(EMAIL).orElseThrow().getId();
        var executorService = Executors.newSingleThreadExecutor();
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
            Future<?> attempt = executorService.submit(this::verifyLatest);
            // Observe a real database lock wait before advancing time; no timing-based sleep.
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM pg_stat_activity WHERE ? = ANY(pg_blocking_pids(pid))",
                    Long.class, lockerPid) > 0);
            now = now.plus(Duration.ofMinutes(10));
            connection.commit();
            assertThatThrownBy(() -> attempt.get(5, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).hasCauseInstanceOf(InvalidVerificationCodeException.class);
            assertThat(userRepository.findById(userId).orElseThrow().isEmailVerified()).isFalse();
            assertThat(jdbcTemplate.queryForObject("SELECT failed_attempts FROM email_verifications WHERE user_id = ?",
                    Integer.class, userId)).isZero();
        } finally {
            executorService.shutdownNow();
            assertThat(executorService.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void resendingHasCooldownAndInvalidatesPreviousChallenge() {
        authService.register(request(EMAIL));
        deliver();
        String oldCode = deliveries.getFirst().code();
        assertThatThrownBy(() -> emailVerificationService.resend(EMAIL)).isInstanceOf(VerificationRateLimitException.class);
        assertThat(deliveries).hasSize(1);
        now = now.plus(Duration.ofSeconds(60));
        // Deterministic replacement guarantees this test never flakes on a random OTP collision.
        String replacement = oldCode.equals("000000") ? "111111" : "000000";
        doReturn(replacement).when(hmacVerificationCodeProvider).generate();
        emailVerificationService.resend(" AUTH.PHASE1.USER@EXAMPLE.COM ");
        // The previous code stops working as soon as a new one is requested.
        assertThatThrownBy(() -> emailVerificationService.verify(new VerifyEmailRequest(EMAIL, oldCode)))
                .isInstanceOf(InvalidVerificationCodeException.class);
        deliver();
        assertThat(deliveries).hasSize(2);
        assertThatThrownBy(() -> emailVerificationService.verify(new VerifyEmailRequest(EMAIL, oldCode)))
                .isInstanceOf(InvalidVerificationCodeException.class);
        verifyLatest();
    }

    @Test
    void resendingAfterLockoutRestoresAttemptsButNotBeforeCooldown() {
        authService.register(request(EMAIL));
        deliver();
        String wrong = deliveries.getFirst().code().equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> emailVerificationService.verify(new VerifyEmailRequest(EMAIL, wrong)))
                    .isInstanceOf(InvalidVerificationCodeException.class);
        }
        now = now.plus(Duration.ofSeconds(60));
        emailVerificationService.resend(EMAIL);
        deliver();
        verifyLatest();
        assertThat(userRepository.findByEmail(EMAIL).orElseThrow().isEmailVerified()).isTrue();
    }

    @Test
    void verifiedUnknownAndInactiveAccountsDoNotReceiveResendMail() {
        emailVerificationService.resend("auth.phase1.missing@example.com");
        authService.register(request(EMAIL));
        deliver();
        verifyLatest();
        now = now.plus(Duration.ofMinutes(1));
        emailVerificationService.resend(EMAIL);
        deliver();
        assertThat(deliveries).hasSize(1);
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE' WHERE email = ?", EMAIL);
        assertThatThrownBy(() -> authService.login(login())).isInstanceOf(InvalidCredentialsException.class);
        verify(jwtService, never()).issue(anyLong());
    }

    @Test
    void inactivePendingUserCannotVerifyOrReceiveResend() {
        authService.register(request(EMAIL));
        deliver();
        jdbcTemplate.update("UPDATE users SET status = 'INACTIVE' WHERE email = ?", EMAIL);
        assertThatThrownBy(this::verifyLatest).isInstanceOf(InvalidVerificationCodeException.class);
        now = now.plus(Duration.ofMinutes(1));
        emailVerificationService.resend(EMAIL);
        deliver();
        assertThat(deliveries).hasSize(1);
    }

    @Test
    void legacyUnverifiedUserCanRequestFirstChallengeAfterMigration() {
        userRepository.save(new UserEntity(null, "Hoang", EMAIL, bCryptPasswordHasher.hash("Password123"), "0901234567",
                roleRepository.findByName(RoleName.USER).orElseThrow(), UserStatus.ACTIVE, false));
        assertThatThrownBy(() -> emailVerificationService.verify(new VerifyEmailRequest(EMAIL, "012345")))
                .isInstanceOf(InvalidVerificationCodeException.class);
        emailVerificationService.resend(EMAIL);
        deliver();
        assertThat(deliveries).hasSize(1);
        verifyLatest();
        assertThat(authService.login(login()).user().emailVerified()).isTrue();
    }

    @Test
    void concurrentResendSendsOnlyOneEmailAndCooldownIsAtomic() throws Exception {
        authService.register(request(EMAIL));
        deliver();
        now = now.plus(Duration.ofSeconds(60));
        CyclicBarrier start = new CyclicBarrier(2);
        var outcomes = parallel(() -> {
            await(start);
            try { emailVerificationService.resend(EMAIL); return "sent"; }
            catch (VerificationRateLimitException limited) { return "limited"; }
        });
        assertThat(outcomes).containsExactlyInAnyOrder("sent", "limited");
        deliver();
        assertThat(deliveries).hasSize(2);
    }

    @Test
    void workerSkipsLockedMailAndSendsItAfterRelease() throws Exception {
        long locked = authService.register(request(EMAIL)).id();
        String other = "auth.phase1.other@example.com";
        authService.register(request(other));
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var lock = connection.prepareStatement("SELECT user_id FROM email_outbox WHERE user_id = ? FOR UPDATE")) {
                lock.setLong(1, locked);
                try (var rows = lock.executeQuery()) {
                    assertThat(rows.next()).isTrue();
                }
            }
            var executorService = Executors.newSingleThreadExecutor();
            try {
                var run = executorService.submit(emailOutboxDispatcher::dispatchDue);
                assertThat(run.get(5, TimeUnit.SECONDS).sent()).isEqualTo(1);
                assertThat(deliveries).extracting(Delivery::email).containsExactly(other);
            } finally {
                connection.rollback();
                executorService.shutdownNow();
                assertThat(executorService.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
            }
        }
        assertThat(deliver().sent()).isEqualTo(1);
        assertThat(deliveries).extracting(Delivery::email).containsExactly(other, EMAIL);
    }

    @Test
    void completingAnOldClaimPreservesTheResendRequest() {
        authService.register(request(EMAIL));
        var claim = emailOutboxRepository.claimNext(now, MAX_SEND_ATTEMPTS, attempt -> RETRY_BASE_DELAY).orElseThrow();
        now = now.plus(EmailVerificationService.RESEND_COOLDOWN);
        emailVerificationService.resend(EMAIL);
        emailOutboxRepository.complete(claim);
        assertThat(deliver().sent()).isEqualTo(1);
        verifyLatest();
    }

    @Test
    void smtpFailureKeepsTheMailQueuedAndItIsRetriedAfterTheDelay() {
        // Registration succeeds while the mail server is down.
        authService.register(request(EMAIL));
        doThrow(new EmailDeliveryException()).when(smtpEmailVerificationSender).send(anyString(), anyString(), any());
        assertThat(deliver().failed()).isEqualTo(1);
        assertThat(userRepository.findByEmail(EMAIL)).isPresent();
        assertThatThrownBy(() -> authService.login(login())).isInstanceOf(InvalidCredentialsException.class);
        recordDeliveries();
        // Not retried before the retry delay has passed.
        assertThat(deliver().sent()).isZero();
        now = now.plus(RETRY_BASE_DELAY);
        assertThat(deliver().sent()).isEqualTo(1);
        verifyLatest();
        assertThat(authService.login(login()).user().emailVerified()).isTrue();
    }

    @Test
    void mailIsDroppedAfterTheLastAttemptAndResendQueuesItAgain() {
        authService.register(request(EMAIL));
        doThrow(new EmailDeliveryException()).when(smtpEmailVerificationSender).send(anyString(), anyString(), any());
        for (int attempt = 1; attempt <= MAX_SEND_ATTEMPTS; attempt++) {
            assertThat(deliver().failed()).isEqualTo(1);
            now = now.plus(Duration.ofMinutes(10));
        }
        assertThat(deliver()).isEqualTo(new EmailOutboxDispatcher.Result(0, 0, 1));
        recordDeliveries();
        assertThat(deliver().sent()).isZero();
        emailVerificationService.resend(EMAIL);
        assertThat(deliver().sent()).isEqualTo(1);
        verifyLatest();
    }

    @Test
    void invalidChallengeExpiryLeavesThePendingChallengeIntact() {
        long userId = authService.register(request(EMAIL)).id();
        var original = emailVerificationRepository.findChallenge(userId).orElseThrow();
        assertThatThrownBy(() -> emailVerificationRepository.resetChallenge(userId, now, now))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("ck_email_verification_expiry");
        assertThat(emailVerificationRepository.findChallenge(userId)).contains(original);
    }

    @Test
    void outboxFailureRollsBackAccountAndChallenge() {
        var pending = new UserEntity(null, "Hoang", EMAIL, bCryptPasswordHasher.hash("Password123"), "0901234567",
                roleRepository.findByName(RoleName.USER).orElseThrow(), UserStatus.ACTIVE, false);
        doThrow(new DataIntegrityViolationException("Outbox unavailable"))
                .when(emailOutboxRepository).enqueue(anyLong(), any());
        assertThatThrownBy(() -> emailVerificationService.register(pending))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessage("Outbox unavailable");
        assertThat(pending.getId()).isNotNull();
        assertThat(userRepository.findByEmail(EMAIL)).isEmpty();
        assertThat(emailVerificationRepository.findChallenge(pending.getId())).isEmpty();
    }

    @Test
    void concurrentRegistrationCreatesExactlyOneAccountAndOneMail() throws Exception {
        // Both requests must pass the email pre-check before either inserts its user.
        CyclicBarrier bothChecked = new CyclicBarrier(2);
        doAnswer(call -> {
            await(bothChecked);
            return call.callRealMethod();
        }).when(bCryptPasswordHasher).hash("Password123");
        List<String> outcomes = parallel(() -> {
            try { authService.register(request(EMAIL)); return "created"; }
            catch (DuplicateEmailException duplicate) { return "duplicate"; }
        });
        assertThat(outcomes).containsExactlyInAnyOrder("created", "duplicate");
        deliver();
        assertThat(deliveries).hasSize(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users WHERE email = ?", Long.class, EMAIL))
                .isEqualTo(1L);
    }

    @Test
    void concurrentVerificationConsumesCodeOnlyOnce() throws Exception {
        authService.register(request(EMAIL));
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
        return emailOutboxDispatcher.dispatchDue();
    }

    private RegisterRequest request(String email) {
        return new RegisterRequest("Nguyễn Văn Huy Hoàng", email, "Password123", "+84901234567");
    }

    private LoginRequest login() { return new LoginRequest(EMAIL, "Password123"); }

    private void verifyLatest() {
        emailVerificationService.verify(new VerifyEmailRequest(EMAIL, deliveries.getLast().code()));
    }

    private static void await(CyclicBarrier barrier) {
        try { barrier.await(5, TimeUnit.SECONDS); }
        catch (Exception error) { throw new IllegalStateException("Concurrent test barrier failed", error); }
    }

    private static List<String> parallel(Callable<String> operation) throws Exception {
        ExecutorService executorService = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = executorService.submit(operation);
            Future<String> second = executorService.submit(operation);
            return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        } finally {
            executorService.shutdownNow();
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent test executor did not terminate");
            }
        }
    }

    private record Delivery(String email, String code, Instant expiresAt) {
        @Override public String toString() { return "Delivery[REDACTED]"; }
    }
}
