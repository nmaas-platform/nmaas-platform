CREATE TABLE user_token_usage (
                                  id          BIGSERIAL PRIMARY KEY,
                                  user_id     BIGINT NOT NULL,
                                  usage_date  DATE NOT NULL,
                                  tokens_used BIGINT NOT NULL DEFAULT 0,

                                  CONSTRAINT uq_user_token_usage_user_date UNIQUE (user_id, usage_date),
                                  CONSTRAINT fk_user_token_usage_user
                                      FOREIGN KEY (user_id) REFERENCES users(id)
                                          ON DELETE CASCADE
);

CREATE INDEX idx_user_token_usage_user_id ON user_token_usage (user_id);
CREATE INDEX idx_user_token_usage_date ON user_token_usage (usage_date);
