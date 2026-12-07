/**
 * Append-only audit log module (owner: Member A). Records who, when, and why for every money
 * movement and admin/support action. Events live here so all modules can publish without cycles.
 */
package com.paylink.audit;
