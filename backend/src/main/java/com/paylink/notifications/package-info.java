/**
 * Notifications module (owner: Member D). Captures payment events into a transactional outbox,
 * relays them asynchronously (RabbitMQ when enabled, direct dispatch otherwise), renders SMS and
 * push templates and retries provider failures with bounded attempts (FR-22, FR-23, NFR-3).
 */
package com.paylink.notifications;
