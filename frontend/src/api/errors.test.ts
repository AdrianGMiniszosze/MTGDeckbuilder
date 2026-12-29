import { describe, expect, it } from 'vitest';
import {
  ApiError,
  isApiError,
  isDeckValidationFilterLimit,
  toApiError,
  validationMessagesByField,
} from './errors';

function response(status: number, retryAfter?: string): Response {
  const headers = new Headers();
  if (retryAfter !== undefined) headers.set('Retry-After', retryAfter);
  return new Response(null, { status, headers });
}

describe('toApiError', () => {
  it('uses the error code from the body', () => {
    const error = toApiError({ error: 'CARD_NOT_FOUND' }, response(404));

    expect(error).toBeInstanceOf(ApiError);
    expect(error.code).toBe('CARD_NOT_FOUND');
    expect(error.status).toBe(404);
  });

  it('falls back to NETWORK_ERROR when there is no body and status 0', () => {
    const error = toApiError(undefined, { status: 0, headers: new Headers() } as Response);

    expect(error.code).toBe('NETWORK_ERROR');
    expect(error.status).toBe(0);
  });

  it('falls back to UNKNOWN for an unknown HTTP status without a body', () => {
    expect(toApiError(undefined, response(500)).code).toBe('UNKNOWN');
  });

  it('keeps an existing ApiError unchanged', () => {
    const original = new ApiError({ code: 'INVALID', status: 400 });

    expect(toApiError(original, response(500))).toBe(original);
  });

  it('parses Retry-After seconds and ignores invalid values', () => {
    expect(toApiError({}, response(429, '12')).retryAfterSeconds).toBe(12);
    expect(toApiError({}, response(429, '1.5')).retryAfterSeconds).toBe(1.5);
    expect(toApiError({}, response(429, 'not-a-number')).retryAfterSeconds).toBeUndefined();
    expect(toApiError({}, response(429)).retryAfterSeconds).toBeUndefined();
  });
});

describe('validationMessagesByField', () => {
  it('groups by the final field segment and accumulates messages', () => {
    const error = new ApiError({
      code: 'VALIDATION_FAILED',
      status: 400,
      validationErrors: [
        { field: 'card.name', message: 'Required' },
        { field: 'card.name', message: 'Too long' },
        { field: 'email', message: 'Invalid' },
        { message: 'No field' },
      ],
    });

    expect(validationMessagesByField(error)).toEqual({
      name: ['Required', 'Too long'],
      email: ['Invalid'],
    });
  });

  it('uses the error code when a field message is missing', () => {
    const error = new ApiError({
      code: 'VALIDATION_FAILED',
      status: 400,
      validationErrors: [{ field: 'quantity' }],
    });

    expect(validationMessagesByField(error)).toEqual({
      quantity: ['VALIDATION_FAILED'],
    });
  });
});

describe('isApiError', () => {
  it('distinguishes ApiError from arbitrary values', () => {
    expect(isApiError(new ApiError({ code: 'X', status: 400 }))).toBe(true);
    expect(isApiError(new Error('X'))).toBe(false);
    expect(isApiError({ code: 'X', status: 400 })).toBe(false);
    expect(isApiError(null)).toBe(false);
  });
});

describe('isDeckValidationFilterLimit', () => {
  it('only matches the 400 INVALID_PARAMETER error envelope', () => {
    expect(isDeckValidationFilterLimit(new ApiError({ code: 'INVALID_PARAMETER', status: 400 }))).toBe(
      true,
    );
    expect(isDeckValidationFilterLimit(new ApiError({ code: 'INVALID_PARAMETER', status: 500 }))).toBe(
      false,
    );
    expect(isDeckValidationFilterLimit(new ApiError({ code: 'BAD_REQUEST', status: 400 }))).toBe(
      false,
    );
    expect(isDeckValidationFilterLimit(new Error('bad'))).toBe(false);
    expect(isDeckValidationFilterLimit(null)).toBe(false);
  });
});
