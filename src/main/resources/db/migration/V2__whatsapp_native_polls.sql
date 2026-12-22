-- V2__whatsapp_native_polls.sql
-- Track per-question WhatsApp poll message IDs for matching poll.vote webhooks

CREATE TABLE poll_sent_questions (
    id BIGSERIAL PRIMARY KEY,
    distribution_id BIGINT NOT NULL REFERENCES poll_distributions(id) ON DELETE CASCADE,
    question_id BIGINT NOT NULL REFERENCES questions(id) ON DELETE CASCADE,
    external_message_id VARCHAR(160) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_dist_question UNIQUE (distribution_id, question_id)
);

CREATE INDEX idx_psq_ext_msg_id ON poll_sent_questions(external_message_id);
