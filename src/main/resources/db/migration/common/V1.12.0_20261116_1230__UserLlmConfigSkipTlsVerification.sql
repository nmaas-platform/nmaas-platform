ALTER TABLE user_llm_config
    ADD COLUMN skip_tls_verification BOOLEAN NOT NULL DEFAULT FALSE;
