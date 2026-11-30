-- Expo push tickets waiting for their receipt (D-071, P6-05). A ticket id comes back when a push is accepted; about 15 minutes later the
-- receipt says whether the device network took it, and a DeviceNotRegistered receipt removes the token. The token is kept as text, not as a
-- foreign key, because the row only matters while the token exists, and a token that vanished simply makes the receipt moot.
CREATE TABLE push_receipt (
    receipt_id VARCHAR(100) PRIMARY KEY,
    token      VARCHAR(255) NOT NULL,
    sent_at    TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_push_receipt_sent_at ON push_receipt (sent_at);
