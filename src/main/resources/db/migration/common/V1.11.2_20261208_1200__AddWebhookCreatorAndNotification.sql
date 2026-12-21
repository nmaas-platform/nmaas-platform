-- Add creator and notification fields to webhooks table for feature #425
ALTER TABLE webhooks ADD COLUMN creator_id BIGINT;
ALTER TABLE webhooks ADD COLUMN notify_on_failure BOOLEAN DEFAULT FALSE;

-- Add foreign key constraint to users table
ALTER TABLE webhooks ADD CONSTRAINT fk_webhooks_creator FOREIGN KEY (creator_id) REFERENCES users(id);

-- Add index for faster lookups by creator
CREATE INDEX idx_webhooks_creator_id ON webhooks(creator_id);