import { client, refreshSession, unwrap, unwrapVoid } from './client';
import { isApiError } from './errors';
import type { components } from './schema';
import { clearSession, hasSessionHint, setAccessToken } from './tokenStore';

export type User = components['schemas']['User'];
export type TokenResponse = components['schemas']['TokenResponse'];
export type LoginRequest = components['schemas']['LoginRequest'];
export type RegisterRequest = components['schemas']['RegisterRequest'];
export type VerifyEmailRequest = components['schemas']['VerifyEmailRequest'];
export type PasswordResetConfirmRequest = components['schemas']['PasswordResetConfirmRequest'];
export type PasswordChangeRequest = components['schemas']['PasswordChangeRequest'];
export type EmailChangeRequest = components['schemas']['EmailChangeRequest'];
export type EmailChangeConfirmRequest = components['schemas']['EmailChangeConfirmRequest'];

export function loginRequest(credentials: LoginRequest): Promise<TokenResponse> {
  return client.POST('/auth/login', { body: credentials }).then(unwrap);
}

export function registerRequest(payload: RegisterRequest): Promise<User> {
  return client.POST('/auth/register', { body: payload }).then(unwrap);
}

export function fetchCurrentUser(): Promise<User> {
  return client.GET('/auth/me').then(unwrap);
}

/** Revokes the cookie server-side. The browser removes it from the 204 response. */
export async function logoutRequest(): Promise<void> {
  unwrapVoid(await client.POST('/auth/logout'));
}

/** Consumes a single-use email verification token. */
export async function verifyEmailRequest(token: string): Promise<void> {
  unwrapVoid(
    await client.POST('/auth/verify-email', { body: { verification_token: token } }),
  );
}

/**
 * Asks the server to resend the verification email. The API answers 202 whether
 * or not the address exists, so the UI can never leak account existence.
 */
export async function resendVerificationRequest(email: string): Promise<void> {
  unwrapVoid(await client.POST('/auth/verify-email/resend', { body: { email } }));
}

/** Requests a reset link. Answers 202 for unknown addresses too. */
export async function requestPasswordResetRequest(email: string): Promise<void> {
  unwrapVoid(await client.POST('/auth/password-reset/request', { body: { email } }));
}

/** Consumes a single-use reset token; every refresh session is revoked server-side. */
export async function resetPasswordRequest(
  resetToken: string,
  newPassword: string,
): Promise<void> {
  unwrapVoid(
    await client.POST('/auth/password-reset', {
      body: { reset_token: resetToken, new_password: newPassword },
    }),
  );
}

/** Updates the signed-in user's profile. Credentials are changed via the `/auth` endpoints. */
export async function updateProfileRequest(id: number, user: User): Promise<User> {
  return client.PUT('/users/{id}', { params: { path: { id } }, body: user }).then(unwrap);
}

/** Changes the password and revokes every refresh session, including this one. */
export async function changePasswordRequest(
  currentPassword: string,
  newPassword: string,
): Promise<void> {
  unwrapVoid(
    await client.POST('/auth/password', {
      body: { current_password: currentPassword, new_password: newPassword },
    }),
  );
}

/** Starts a double opt-in email change; the current address stays active. */
export async function requestEmailChangeRequest(
  currentPassword: string,
  newEmail: string,
): Promise<void> {
  unwrapVoid(
    await client.POST('/auth/email', {
      body: { current_password: currentPassword, new_email: newEmail },
    }),
  );
}

/** Consumes the single-use email-change token sent to the new address. */
export async function confirmEmailChangeRequest(changeToken: string): Promise<void> {
  unwrapVoid(
    await client.POST('/auth/email/confirm', {
      body: { change_token: changeToken },
    }),
  );
}

/**
 * Restores the session after a reload. Guarded by a module-level promise so
 * React StrictMode's double effect cannot replay the single-use refresh cookie.
 */
let bootstrapPromise: Promise<User | null> | null = null;

export function bootstrapSession(): Promise<User | null> {
  if (!bootstrapPromise) {
    bootstrapPromise = hasSessionHint() ? restoreSession() : Promise.resolve(null);
  }
  return bootstrapPromise;
}

let restoreInFlight: Promise<User | null> | null = null;

/** Refreshes the cookie and loads the profile, coalescing concurrent callers. */
export function restoreSession(): Promise<User | null> {
  if (!restoreInFlight) {
    restoreInFlight = runRestore().finally(() => {
      restoreInFlight = null;
    });
  }
  return restoreInFlight;
}

async function runRestore(): Promise<User | null> {
  const refreshed = await refreshSession();
  if (!refreshed) return null;

  try {
    return await fetchCurrentUser();
  } catch (error) {
    if (isApiError(error) && (error.status === 401 || error.status === 403)) {
      clearSession();
    }
    return null;
  }
}

/** Signs in and returns the authenticated profile. */
export async function signIn(credentials: LoginRequest): Promise<User> {
  const tokens = await loginRequest(credentials);
  setAccessToken(tokens.access_token);
  try {
    return await fetchCurrentUser();
  } catch (error) {
    // Login succeeded but the profile call failed: revoke the new cookie too.
    try {
      await logoutRequest();
    } catch {
      // Best effort; clearSession still hides the local session.
    }
    clearSession();
    throw error;
  }
}
