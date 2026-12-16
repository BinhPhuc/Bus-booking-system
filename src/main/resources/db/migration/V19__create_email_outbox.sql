-- A challenge exists from the moment a code is requested; the code itself is issued later,
-- by the outbox worker, right before the mail is sent. Until then code_hash is NULL.
ALTER TABLE email_verifications ALTER COLUMN code_hash DROP NOT NULL;

-- One pending "send a verification code" request per account. No OTP is stored here.
CREATE TABLE email_outbox (
    user_id BIGINT PRIMARY KEY,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_email_outbox_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT ck_email_outbox_attempts CHECK (attempts >= 0)
);

CREATE INDEX idx_email_outbox_next_attempt ON email_outbox(next_attempt_at);
