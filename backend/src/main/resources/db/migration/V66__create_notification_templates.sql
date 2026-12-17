-- Owner: Member D (notifications module, Flyway range V60-V79)
-- Message templates for SMS and push notifications (FR-22). Placeholders use {{variable}} syntax.

CREATE SCHEMA IF NOT EXISTS notifications;

CREATE TABLE notifications.notification_template (
    id            UUID         PRIMARY KEY,
    code          VARCHAR(40)  NOT NULL,
    channel       VARCHAR(10)  NOT NULL CHECK (channel IN ('SMS', 'PUSH')),
    body_template TEXT         NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (code, channel)
);

INSERT INTO notifications.notification_template (id, code, channel, body_template, active) VALUES
    ('66666666-0000-4000-8000-000000000001', 'PAYMENT_COMPLETED', 'SMS',
     'PayLink: Payment {{reference}} to {{billerName}} completed. Bill {{billAmount}} EGP, fee {{fee}} EGP, total {{total}} EGP.',
     TRUE),
    ('66666666-0000-4000-8000-000000000002', 'PAYMENT_COMPLETED', 'PUSH',
     'Payment {{reference}} to {{billerName}} completed. Bill {{billAmount}} EGP + fee {{fee}} EGP = {{total}} EGP.',
     TRUE),
    ('66666666-0000-4000-8000-000000000003', 'PAYMENT_FAILED', 'SMS',
     'PayLink: Payment {{reference}} to {{billerName}} failed: {{reason}}. Held funds of {{total}} EGP were returned to your wallet.',
     TRUE),
    ('66666666-0000-4000-8000-000000000004', 'PAYMENT_FAILED', 'PUSH',
     'Payment {{reference}} to {{billerName}} failed: {{reason}}. Your held funds ({{total}} EGP) were returned to your wallet.',
     TRUE),
    ('66666666-0000-4000-8000-000000000005', 'REFUND_COMPLETED', 'SMS',
     'PayLink: Refund of {{total}} EGP for payment {{reference}} completed and credited to your wallet.',
     TRUE),
    ('66666666-0000-4000-8000-000000000006', 'REFUND_COMPLETED', 'PUSH',
     'Refund completed: {{total}} EGP returned to your wallet for payment {{reference}}.',
     TRUE),
    ('66666666-0000-4000-8000-000000000007', 'TOP_UP_COMPLETED', 'SMS',
     'PayLink: Top-up {{reference}} of {{amount}} EGP completed.',
     TRUE),
    ('66666666-0000-4000-8000-000000000008', 'TOP_UP_COMPLETED', 'PUSH',
     'Top-up {{reference}} of {{amount}} EGP completed.',
     TRUE);
