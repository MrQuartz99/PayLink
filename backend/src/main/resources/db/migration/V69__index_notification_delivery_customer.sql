-- Customer notification inbox: newest-first lookups by customer (optionally per channel).
CREATE INDEX idx_notification_delivery_customer_created
    ON notifications.notification_delivery (customer_id, created_at DESC);
