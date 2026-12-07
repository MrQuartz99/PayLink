const ERROR_MESSAGES: Record<string, string> = {
  UNAUTHENTICATED: 'Please sign in to continue.',
  FORBIDDEN: 'You do not have permission to perform this action.',
  VALIDATION_FAILED: 'Please check the highlighted fields and try again.',
  MALFORMED_REQUEST: 'The request could not be read. Please refresh and try again.',
  SERVICE_NOT_FOUND: 'This biller service could not be found.',
  BILLER_NOT_FOUND: 'The requested biller could not be found.',
  BILLER_DISABLED: 'This biller or service is currently unavailable.',
  BILLER_UNAVAILABLE: 'The biller is temporarily unreachable. Please try again shortly.',
  MISSING_INPUT_FIELD: 'Please fill in all required biller fields.',
  INVALID_INPUT_FIELD: 'One or more biller fields do not match the required format.',
  INSUFFICIENT_FUNDS: 'Your available wallet balance is not enough for this payment.',
  DAILY_LIMIT_EXCEEDED: 'This payment exceeds your daily spending limit.',
  SINGLE_PAYMENT_LIMIT_EXCEEDED: 'This amount is outside the allowed single-payment range.',
  VELOCITY_LIMIT_EXCEEDED: 'Too many payments in a short time. Please wait a few minutes.',
  CUSTOMER_BLOCKED: 'This account is temporarily blocked. Contact support for assistance.',
  IDEMPOTENCY_CONFLICT: 'This payment request key was already used with different details.',
  NETWORK_ERROR: 'Could not reach the server. Check your connection and try again.',
  INTERNAL_ERROR: 'Something went wrong on our side. Please try again shortly.',
}

export function getFriendlyErrorMessage(code?: string, fallback?: string): string {
  if (code && ERROR_MESSAGES[code]) {
    return ERROR_MESSAGES[code]
  }
  return fallback || ERROR_MESSAGES.INTERNAL_ERROR
}
