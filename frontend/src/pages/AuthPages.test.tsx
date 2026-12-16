import { act, type ComponentType } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/errors';
import i18n from '../i18n';
import {
  choose,
  click,
  deferred,
  getByRole,
  getButton,
  getField,
  json,
  queryAllByRole,
  queryByTestId,
  queryButton,
  submitForm,
  toRequest,
  typeInto,
  waitFor,
} from '../test/helpers';

const session = vi.hoisted(() => ({
  status: 'anonymous' as 'loading' | 'anonymous' | 'authenticated',
  user: null as {
    id: number;
    username: string;
    name: string;
    email: string;
    country: string;
    email_verified?: boolean;
    role?: 'USER' | 'ADMIN';
  } | null,
  signIn: vi.fn(),
  signOut: vi.fn(),
  endLocalSession: vi.fn(),
  setUser: vi.fn(),
}));

vi.mock('../session/SessionProvider', () => ({
  useSession: () => session,
}));

const USER = {
  id: 7,
  username: 'demo',
  name: 'Demo User',
  email: 'demo@example.com',
  country: 'ES',
  email_verified: true,
  role: 'USER' as const,
};

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  session.status = 'anonymous';
  session.user = null;
  session.signIn.mockReset();
  session.signOut.mockReset().mockResolvedValue(undefined);
  session.endLocalSession.mockReset();
  session.setUser.mockReset();
  vi.stubEnv('VITE_API_BASE_URL', 'http://localhost/api');
  host = document.createElement('div');
  document.body.append(host);
  root = createRoot(host);
  (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
});

afterEach(() => {
  act(() => root.unmount());
  host.remove();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
  delete (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT;
});

function LocationProbe() {
  const location = useLocation();
  return (
    <span data-testid="location">
      {location.pathname}
      {location.search}
      {location.hash}
    </span>
  );
}

function StateProbe({ label }: { label: string }) {
  const location = useLocation();
  const state = (location.state ?? {}) as Record<string, unknown>;
  return (
    <>
      <LocationProbe />
      <span data-testid="route-state">
        {label}:{JSON.stringify(state)}
      </span>
    </>
  );
}

async function renderAt(
  Component: ComponentType,
  options: {
    path: string;
    entry?: string | { pathname: string; hash?: string; state?: unknown };
  },
) {
  const markers: Array<{ path: string; label: string }> = [
    { path: '/login', label: 'Login route' },
    { path: '/account', label: 'Account route' },
    { path: '/decks', label: 'Decks route' },
    { path: '/', label: 'Home route' },
    { path: '/verify-email', label: 'Verify route' },
    { path: '/confirm-email', label: 'Confirm route' },
  ].filter((marker) => marker.path !== options.path);

  await act(async () => {
    root.render(
      <MemoryRouter initialEntries={[options.entry ?? options.path]}>
        <LocationProbe />
        <Routes>
          <Route path={options.path} element={<Component />} />
          {markers.map((marker) => (
            <Route
              key={marker.path}
              path={marker.path}
              element={<StateProbe label={marker.label} />}
            />
          ))}
        </Routes>
      </MemoryRouter>,
    );
  });
}

function locationText(): string {
  return queryByTestId(host, 'location')?.textContent ?? '';
}

function stubFetch(
  handler: (request: Request, url: URL) => Response | Promise<Response>,
) {
  const requests: Request[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = toRequest(input, init);
    requests.push(request);
    return handler(request, new URL(request.url));
  });
  vi.stubGlobal('fetch', fetchMock);
  return { fetchMock, requests };
}

describe('LoginPage', () => {
  it('signs in, shows pending state and redirects to the requested page', async () => {
    const pending = deferred<typeof USER>();
    session.signIn.mockReturnValue(pending.promise);
    const { LoginPage } = await import('./LoginPage');
    await renderAt(LoginPage, {
      path: '/login',
      entry: { pathname: '/login', state: { from: '/decks', email: 'demo@example.com' } },
    });

    const identifier = getField<HTMLInputElement>(host, 'Username or email');
    expect(identifier.value).toBe('demo@example.com');
    await typeInto(getField<HTMLInputElement>(host, 'Password'), 'secret123');
    await click(getButton(host, 'Sign in'));

    await waitFor(() => {
      expect(session.signIn).toHaveBeenCalledWith({
        username: 'demo@example.com',
        password: 'secret123',
      });
      expect(getButton(host, 'Signing in…').disabled).toBe(true);
    });

    pending.resolve(USER);
    await waitFor(() => {
      expect(locationText()).toBe('/decks');
      expect(queryByTestId(host, 'route-state')?.textContent).toBe('Decks route:{}');
    });
  });

  it.each([
    ['INVALID_CREDENTIALS', 401, 'Incorrect username or password.'],
    ['RATE_LIMIT_EXCEEDED', 429, 'Too many attempts. Wait a moment and try again.'],
    ['NETWORK_ERROR', 0, 'Could not reach the server. Check your connection.'],
  ])('shows the %s error without leaving login', async (code, status, message) => {
    session.signIn.mockRejectedValue(new ApiError({ code, status }));
    const { LoginPage } = await import('./LoginPage');
    await renderAt(LoginPage, { path: '/login' });

    await typeInto(getField<HTMLInputElement>(host, 'Username or email'), 'demo');
    await typeInto(getField<HTMLInputElement>(host, 'Password'), 'wrong-password');
    await click(getButton(host, 'Sign in'));

    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain(message);
      expect(locationText()).toBe('/login');
    });
  });

  it('links an unverified account to resend the verification email', async () => {
    session.signIn.mockRejectedValue(
      new ApiError({ code: 'EMAIL_NOT_VERIFIED', status: 403 }),
    );
    const { LoginPage } = await import('./LoginPage');
    await renderAt(LoginPage, { path: '/login' });

    await typeInto(getField<HTMLInputElement>(host, 'Username or email'), 'demo@example.com');
    await typeInto(getField<HTMLInputElement>(host, 'Password'), 'secret123');
    await click(getButton(host, 'Sign in'));

    await waitFor(() => {
      expect(host.textContent).toContain('Your email is not verified yet.');
      expect(queryAllByRole(host, 'alert')).toHaveLength(0);
    });
    const resendLink = getByRole<HTMLAnchorElement>(host, 'link', 'Resend verification');
    expect(resendLink.getAttribute('href')).toBe('/verify-email');
    await click(resendLink);
    await waitFor(() => {
      expect(locationText()).toBe('/verify-email');
      expect(queryByTestId(host, 'route-state')?.textContent).toBe(
        'Verify route:{"email":"demo@example.com"}',
      );
    });
  });

  it('redirects an already authenticated user away from login', async () => {
    session.status = 'authenticated';
    session.user = USER;
    const { LoginPage } = await import('./LoginPage');
    await renderAt(LoginPage, { path: '/login' });
    await waitFor(() => {
      expect(locationText()).toBe('/account');
    });
  });
});

describe('RegisterPage', () => {
  it('validates required fields, email format, password length and confirmation', async () => {
    const { RegisterPage } = await import('./RegisterPage');
    await renderAt(RegisterPage, { path: '/register' });

    await click(getButton(host, 'Create account'));
    await waitFor(() => {
      expect(host.textContent?.match(/This field is required\./g)?.length).toBe(6);
    });

    await typeInto(getField(host, 'Name'), 'Demo');
    await typeInto(getField(host, 'Username'), 'demo');
    await typeInto(getField(host, 'Email'), 'not-an-email');
    await choose(getField<HTMLSelectElement>(host, 'Country'), 'ES');
    await typeInto(getField(host, 'Password'), 'short');
    await typeInto(getField(host, 'Repeat password'), 'different');
    await click(getButton(host, 'Create account'));

    await waitFor(() => {
      expect(host.textContent).toContain('Enter a valid email address.');
      expect(host.textContent).toContain('The password must be at least 8 characters long.');
      expect(host.textContent).toContain('The passwords do not match.');
    });

    await typeInto(getField(host, 'Password'), 'a'.repeat(73));
    await typeInto(getField(host, 'Repeat password'), 'a'.repeat(73));
    await click(getButton(host, 'Create account'));
    await waitFor(() => {
      expect(host.textContent).toContain('The password is too long.');
    });
  });

  it('registers, sends trimmed data and shows the verification success state', async () => {
    const pending = deferred<Response>();
    const { requests } = stubFetch(async (request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/register')) {
        return pending.promise;
      }
      return json({});
    });
    const { RegisterPage } = await import('./RegisterPage');
    await renderAt(RegisterPage, { path: '/register' });

    await typeInto(getField(host, 'Name'), '  Demo User  ');
    await typeInto(getField(host, 'Username'), '  demo  ');
    await typeInto(getField(host, 'Email'), '  demo@example.com  ');
    await choose(getField<HTMLSelectElement>(host, 'Country'), 'ES');
    await typeInto(getField(host, 'Password'), 'secret123');
    await typeInto(getField(host, 'Repeat password'), 'secret123');
    await click(getButton(host, 'Create account'));

    await waitFor(() => {
      expect(getButton(host, 'Creating account…').disabled).toBe(true);
      expect(requests).toHaveLength(1);
    });
    const body = JSON.parse(await requests[0].text());
    expect(body).toEqual({
      name: 'Demo User',
      username: 'demo',
      email: 'demo@example.com',
      country: 'ES',
      password: 'secret123',
    });

    pending.resolve(json(USER, 201));
    await waitFor(() => {
      expect(host.textContent).toContain('Account created');
      expect(host.textContent).toContain('We sent a verification link to demo@example.com');
      expect(getByRole<HTMLAnchorElement>(host, 'link', 'Sign in').getAttribute('href')).toBe(
        '/login',
      );
    });
  });

  it('maps server validation errors onto the matching fields', async () => {
    stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/register')) {
        return json(
          {
            error: 'VALIDATION_ERROR',
            validationErrors: [
              { field: 'email', message: 'bad email' },
              { field: 'hashed_password', message: 'too long' },
              { field: 'username', message: 'taken' },
            ],
          },
          400,
        );
      }
      return json({});
    });
    const { RegisterPage } = await import('./RegisterPage');
    await renderAt(RegisterPage, { path: '/register' });

    await typeInto(getField(host, 'Name'), 'Demo');
    await typeInto(getField(host, 'Username'), 'demo');
    await typeInto(getField(host, 'Email'), 'demo@example.com');
    await choose(getField<HTMLSelectElement>(host, 'Country'), 'ES');
    await typeInto(getField(host, 'Password'), 'secret123');
    await typeInto(getField(host, 'Repeat password'), 'secret123');
    await click(getButton(host, 'Create account'));

    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain('Check the highlighted fields.');
      expect(getField(host, 'Email').getAttribute('aria-invalid')).toBe('true');
      expect(getField(host, 'Password').getAttribute('aria-invalid')).toBe('true');
      expect(getField(host, 'Username').getAttribute('aria-invalid')).toBe('true');
    });
  });
});

describe('VerifyEmailPage', () => {
  it('consumes a token from the hash once and strips it on success', async () => {
    const pending = deferred<Response>();
    const { requests } = stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/verify-email')) {
        return pending.promise;
      }
      return json({});
    });
    const { VerifyEmailPage } = await import('./VerifyEmailPage');
    await renderAt(VerifyEmailPage, {
      path: '/verify-email',
      entry: { pathname: '/verify-email', hash: '#token=tok-123' },
    });

    await waitFor(() => {
      expect(host.textContent).toContain('Verifying the link…');
      expect(requests).toHaveLength(1);
    });
    expect(JSON.parse(await requests[0].text())).toEqual({ verification_token: 'tok-123' });

    pending.resolve(new Response(null, { status: 204 }));
    await waitFor(() => {
      expect(host.textContent).toContain('Email verified');
      expect(locationText()).toBe('/verify-email');
    });
    expect(requests).toHaveLength(1);
    expect(getByRole<HTMLAnchorElement>(host, 'link', 'Go to sign in').getAttribute('href')).toBe(
      '/login',
    );
  });

  it('offers retry for transient verification failures', async () => {
    let attempts = 0;
    const { requests } = stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/verify-email')) {
        attempts += 1;
        if (attempts === 1) {
          return json({ error: 'RATE_LIMIT_EXCEEDED' }, 429, { 'Retry-After': '30' });
        }
        return new Response(null, { status: 204 });
      }
      return json({});
    });
    const { VerifyEmailPage } = await import('./VerifyEmailPage');
    await renderAt(VerifyEmailPage, {
      path: '/verify-email',
      entry: { pathname: '/verify-email', hash: '#token=tok-retry' },
    });

    await waitFor(() => {
      expect(host.textContent).toContain('This link is not valid');
      expect(host.textContent).toContain('Too many attempts. Wait a moment and try again.');
    });
    await click(getButton(host, 'Retry'));
    await waitFor(() => {
      expect(host.textContent).toContain('Email verified');
    });
    expect(requests).toHaveLength(2);
  });

  it('shows a permanent error and lets the visitor resend the link', async () => {
    let resendAttempts = 0;
    const { requests } = stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/verify-email')) {
        return json({ error: 'INVALID_ACTION_TOKEN' }, 400);
      }
      if (request.method === 'POST' && url.pathname.endsWith('/auth/verify-email/resend')) {
        resendAttempts += 1;
        if (resendAttempts === 1) {
          return json({ error: 'RATE_LIMIT_EXCEEDED' }, 429);
        }
        return json({}, 202);
      }
      return json({});
    });
    const { VerifyEmailPage } = await import('./VerifyEmailPage');
    await renderAt(VerifyEmailPage, {
      path: '/verify-email',
      entry: {
        pathname: '/verify-email',
        hash: '#token=expired',
        state: { email: 'demo@example.com' },
      },
    });

    await waitFor(() => {
      expect(host.textContent).toContain('This link is not valid');
      expect(host.textContent).toContain('This link is invalid or expired. Request a new one.');
      expect(queryButton(host, 'Retry')).toBeUndefined();
    });
    const email = getField<HTMLInputElement>(host, 'Email');
    expect(email.value).toBe('demo@example.com');
    await click(getButton(host, 'Send link'));
    await waitFor(() => {
      expect(host.textContent).toContain('Too many attempts. Wait a moment and try again.');
    });
    await click(getButton(host, 'Send link'));
    await waitFor(() => {
      expect(host.textContent).toContain(
        'If an account exists with that email, the link is on its way.',
      );
    });
    const resend = requests.filter((request) =>
      new URL(request.url).pathname.endsWith('/auth/verify-email/resend'),
    );
    expect(resend).toHaveLength(2);
    expect(JSON.parse(await resend[1].text())).toEqual({ email: 'demo@example.com' });
  });

  it('shows the resend form when there is no token in the URL', async () => {
    const { fetchMock } = stubFetch(() => json({}, 202));
    const { VerifyEmailPage } = await import('./VerifyEmailPage');
    await renderAt(VerifyEmailPage, { path: '/verify-email' });
    expect(host.textContent).toContain(
      'Open the link we sent you. You can also request a new one here.',
    );
    expect(getField<HTMLInputElement>(host, 'Email').value).toBe('');
    await click(getButton(host, 'Send link'));
    await waitFor(() => {
      expect(fetchMock).not.toHaveBeenCalled();
    });
  });
});

describe('ConfirmEmailPage', () => {
  it('confirms a token, clears the local session and strips the hash', async () => {
    const { requests } = stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/email/confirm')) {
        return new Response(null, { status: 204 });
      }
      return json({});
    });
    const { ConfirmEmailPage } = await import('./ConfirmEmailPage');
    await renderAt(ConfirmEmailPage, {
      path: '/confirm-email',
      entry: { pathname: '/confirm-email', hash: '#token=chg-1' },
    });

    await waitFor(() => {
      expect(host.textContent).toContain('Email updated');
      expect(locationText()).toBe('/confirm-email');
      expect(session.endLocalSession).toHaveBeenCalledTimes(1);
    });
    expect(JSON.parse(await requests[0].text())).toEqual({ change_token: 'chg-1' });
  });

  it('offers retry on a transient failure and explains a permanent one', async () => {
    let attempts = 0;
    stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/email/confirm')) {
        attempts += 1;
        if (attempts === 1) return json({ error: 'RATE_LIMIT_EXCEEDED' }, 429);
        if (attempts === 2) return json({ error: 'INVALID_ACTION_TOKEN' }, 400);
        return new Response(null, { status: 204 });
      }
      return json({});
    });
    const { ConfirmEmailPage } = await import('./ConfirmEmailPage');
    await renderAt(ConfirmEmailPage, {
      path: '/confirm-email',
      entry: { pathname: '/confirm-email', hash: '#token=chg-2' },
    });

    await waitFor(() => {
      expect(host.textContent).toContain('The change could not be confirmed');
      expect(getButton(host, 'Retry')).toBeDefined();
    });
    await click(getButton(host, 'Retry'));
    await waitFor(() => {
      expect(host.textContent).toContain('This link is invalid or expired. Request a new one.');
      expect(queryButton(host, 'Retry')).toBeUndefined();
      expect(
        getByRole<HTMLAnchorElement>(host, 'link', 'Go to my account').getAttribute('href'),
      ).toBe('/account');
    });
  });

  it('shows guidance when the link has no token', async () => {
    const { fetchMock } = stubFetch(() => json({}));
    const { ConfirmEmailPage } = await import('./ConfirmEmailPage');
    await renderAt(ConfirmEmailPage, { path: '/confirm-email' });
    expect(host.textContent).toContain(
      'This link has no confirmation token. Open it from the email we sent you.',
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });
});

describe('ResetPasswordPage', () => {
  it('requests a reset link and reports throttling errors', async () => {
    let attempts = 0;
    const { requests } = stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/password-reset/request')) {
        attempts += 1;
        return attempts === 1 ? json({}, 202) : json({ error: 'RATE_LIMIT_EXCEEDED' }, 429);
      }
      return json({});
    });
    const { ResetPasswordPage } = await import('./ResetPasswordPage');
    await renderAt(ResetPasswordPage, { path: '/reset-password' });

    await typeInto(getField(host, 'Email'), ' demo@example.com ');
    await click(getButton(host, 'Send link'));
    await waitFor(() => {
      expect(host.textContent).toContain(
        'If an account exists with that email, the link is on its way.',
      );
    });
    expect(JSON.parse(await requests[0].text())).toEqual({ email: 'demo@example.com' });

    await typeInto(getField(host, 'Email'), 'demo@example.com');
    await click(getButton(host, 'Send link'));
    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain('Too many attempts.');
    });
  });

  it('validates the new password, confirms the reset and returns to login', async () => {
    const { requests } = stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/password-reset')) {
        return new Response(null, { status: 204 });
      }
      return json({});
    });
    const { ResetPasswordPage } = await import('./ResetPasswordPage');
    await renderAt(ResetPasswordPage, {
      path: '/reset-password',
      entry: { pathname: '/reset-password', hash: '#token=reset-1' },
    });

    await click(getButton(host, 'Save password'));
    await waitFor(() => {
      expect(host.textContent).toContain('The password must be at least 8 characters long.');
    });
    await typeInto(getField(host, 'New password'), 'short');
    await typeInto(getField(host, 'Repeat password'), 'different');
    await click(getButton(host, 'Save password'));
    await waitFor(() => {
      expect(host.textContent).toContain('The passwords do not match.');
    });
    await typeInto(getField(host, 'New password'), 'newpassword123');
    await typeInto(getField(host, 'Repeat password'), 'newpassword123');
    await click(getButton(host, 'Save password'));

    await waitFor(() => {
      expect(host.textContent).toContain('Password updated');
      expect(window.location.pathname).toBe('/reset-password');
      expect(window.location.hash).toBe('');
    });
    expect(JSON.parse(await requests[0].text())).toEqual({
      reset_token: 'reset-1',
      new_password: 'newpassword123',
    });
    expect(getByRole<HTMLAnchorElement>(host, 'link', 'Go to sign in').getAttribute('href')).toBe(
      '/login',
    );
  });

  it('rejects an invalid reset token and lets the visitor request another link', async () => {
    stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/password-reset')) {
        return json({ error: 'INVALID_ACTION_TOKEN' }, 400);
      }
      return json({});
    });
    const { ResetPasswordPage } = await import('./ResetPasswordPage');
    await renderAt(ResetPasswordPage, {
      path: '/reset-password',
      entry: { pathname: '/reset-password', hash: '#token=expired-token' },
    });

    await typeInto(getField(host, 'New password'), 'newpassword123');
    await typeInto(getField(host, 'Repeat password'), 'newpassword123');
    await click(getButton(host, 'Save password'));
    await waitFor(() => {
      expect(host.textContent).toContain('This link is invalid or expired. Request a new one.');
      expect(getButton(host, 'Request another link')).toBeDefined();
    });
    await click(getButton(host, 'Request another link'));
    await waitFor(() => {
      expect(host.textContent).toContain(
        'Enter your account email and we will send you a link to choose a new password.',
      );
      expect(getField(host, 'Email')).toBeDefined();
    });
  });
});

describe('AccountPage', () => {
  beforeEach(() => {
    session.status = 'authenticated';
    session.user = { ...USER };
  });

  it('updates the profile and maps validation errors', async () => {
    let fail = true;
    const bodies: unknown[] = [];
    const { requests } = stubFetch(async (request, url) => {
      if (request.method === 'PUT' && url.pathname.endsWith('/users/7')) {
        const body = JSON.parse(await request.text());
        bodies.push(body);
        if (fail) {
          return json(
            {
              error: 'VALIDATION_ERROR',
              validationErrors: [{ field: 'name', message: 'blank' }],
            },
            400,
          );
        }
        return json({ ...USER, ...body });
      }
      return json({});
    });
    const { AccountPage } = await import('./AccountPage');
    await renderAt(AccountPage, { path: '/account' });

    const profileForm = getField(host, 'Name').closest('form') as HTMLFormElement;
    expect(getField<HTMLInputElement>(profileForm, 'Name').value).toBe('Demo User');
    await typeInto(getField(profileForm, 'Name'), '   ');
    await click(getButton(profileForm, 'Save changes'));
    await waitFor(() => {
      expect(host.textContent).toContain('This field is required.');
      expect(requests).toHaveLength(0);
    });

    await typeInto(getField(profileForm, 'Name'), '  New Name  ');
    await typeInto(getField(profileForm, 'Username'), '  newdemo  ');
    await choose(getField<HTMLSelectElement>(profileForm, 'Country'), 'US');
    await click(getButton(profileForm, 'Save changes'));
    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain('Check the highlighted fields.');
      expect(requests).toHaveLength(1);
    });

    fail = false;
    await click(getButton(profileForm, 'Save changes'));
    await waitFor(() => {
      expect(host.textContent).toContain('Your changes have been saved.');
      expect(session.setUser).toHaveBeenCalledWith({
        ...USER,
        name: 'New Name',
        username: 'newdemo',
        country: 'US',
      });
    });
    expect(bodies[1]).toEqual({
      name: 'New Name',
      username: 'newdemo',
      email: 'demo@example.com',
      country: 'US',
    });
  });

  it('validates and changes the password, ending the local session', async () => {
    const bodies: unknown[] = [];
    const { requests } = stubFetch(async (request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/password')) {
        const body = JSON.parse(await request.text());
        bodies.push(body);
        if (body.current_password === 'wrong-current') {
          return json({ error: 'INVALID_CURRENT_PASSWORD' }, 400);
        }
        return new Response(null, { status: 204 });
      }
      return json({});
    });
    const { AccountPage } = await import('./AccountPage');
    await renderAt(AccountPage, { path: '/account' });

    const toggle = host.querySelector<HTMLButtonElement>(
      'button[aria-controls="account-password-form"]',
    );
    await click(toggle);
    const form = host.querySelector<HTMLFormElement>('#account-password-form');
    expect(form).not.toBeNull();
    if (!form) throw new Error('Password form missing');
    expect(form.hidden).toBe(false);

    await submitForm(form);
    await waitFor(() => {
      expect(host.textContent).toContain('This field is required.');
      expect(host.textContent).toContain('The password must be at least 8 characters long.');
      expect(requests).toHaveLength(0);
    });

    await typeInto(getField(form, 'Current password'), 'wrong-current');
    await typeInto(getField(form, 'New password'), 'newpassword123');
    await typeInto(getField(form, 'Repeat password'), 'newpassword123');
    await click(getButton(form, 'Change password'));
    await waitFor(() => {
      expect(host.textContent).toContain('The current password is not correct.');
      expect(session.endLocalSession).not.toHaveBeenCalled();
    });

    await typeInto(getField(form, 'Current password'), 'current-secret');
    await click(getButton(form, 'Change password'));
    await waitFor(() => {
      expect(host.textContent).toContain('Password updated');
      expect(session.endLocalSession).toHaveBeenCalledTimes(1);
    });
    const authRequests = requests.filter((request) =>
      new URL(request.url).pathname.endsWith('/auth/password'),
    );
    expect(authRequests).toHaveLength(2);
    expect(bodies[1]).toEqual({
      current_password: 'current-secret',
      new_password: 'newpassword123',
    });
    expect(getByRole<HTMLAnchorElement>(host, 'link', 'Go to sign in').getAttribute('href')).toBe(
      '/login',
    );
  });

  it('shows generic server errors for password changes and rate limits', async () => {
    stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/password')) {
        return json({ error: 'RATE_LIMIT_EXCEEDED' }, 429);
      }
      return json({});
    });
    const { AccountPage } = await import('./AccountPage');
    await renderAt(AccountPage, { path: '/account' });
    await click(
      host.querySelector<HTMLButtonElement>('button[aria-controls="account-password-form"]'),
    );
    const form = host.querySelector<HTMLFormElement>('#account-password-form') as HTMLFormElement;
    await typeInto(getField(form, 'Current password'), 'current-secret');
    await typeInto(getField(form, 'New password'), 'newpassword123');
    await typeInto(getField(form, 'Repeat password'), 'newpassword123');
    await click(getButton(form, 'Change password'));
    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain('Too many attempts.');
    });
  });

  it('validates and starts the double opt-in email change', async () => {
    let mode: 'invalid' | 'ok' | 'throttle' = 'invalid';
    const { requests } = stubFetch(async (request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/email')) {
        if (mode === 'invalid') {
          return json({ error: 'INVALID_CURRENT_PASSWORD' }, 401);
        }
        if (mode === 'throttle') {
          return json({ error: 'RATE_LIMIT_EXCEEDED' }, 429);
        }
        return json({}, 202);
      }
      return json({});
    });
    const { AccountPage } = await import('./AccountPage');
    await renderAt(AccountPage, { path: '/account' });

    await click(host.querySelector<HTMLButtonElement>('button[aria-controls="account-email-form"]'));
    const form = host.querySelector<HTMLFormElement>('#account-email-form');
    expect(form).not.toBeNull();
    if (!form) throw new Error('Email form missing');
    expect(form.hidden).toBe(false);

    await submitForm(form);
    await waitFor(() => {
      expect(host.textContent).toContain('This field is required.');
      expect(requests).toHaveLength(0);
    });

    await typeInto(getField(form, 'New email'), 'not-an-email');
    await typeInto(getField(form, 'Current password'), 'current-secret');
    await submitForm(form);
    await waitFor(() => {
      expect(host.textContent).toContain('Enter a valid email address.');
    });

    await typeInto(getField(form, 'New email'), 'DEMO@example.com');
    await click(getButton(form, 'Send confirmation link'));
    await waitFor(() => {
      expect(host.textContent).toContain('Enter an address different from the current one.');
    });

    await typeInto(getField(form, 'New email'), 'new@example.com');
    await click(getButton(form, 'Send confirmation link'));
    await waitFor(() => {
      expect(host.textContent).toContain('The current password is not correct.');
    });

    mode = 'throttle';
    await typeInto(getField(form, 'Current password'), 'current-secret');
    await click(getButton(form, 'Send confirmation link'));
    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain('Too many attempts.');
    });

    mode = 'ok';
    await typeInto(getField(form, 'Current password'), 'current-secret');
    await click(getButton(form, 'Send confirmation link'));
    await waitFor(() => {
      expect(host.textContent).toContain('Check your inbox');
      expect(host.textContent).toContain('new@example.com');
      expect(host.textContent).toContain('demo@example.com');
    });

    const emailRequests = requests.filter((request) =>
      new URL(request.url).pathname.endsWith('/auth/email'),
    );
    expect(emailRequests).toHaveLength(3);
    expect(JSON.parse(await emailRequests[2].text())).toEqual({
      current_password: 'current-secret',
      new_email: 'new@example.com',
    });
  });

  it('resends the verification email for an unverified account and handles errors', async () => {
    session.user = { ...USER, email_verified: false, email: 'unverified@example.com' };
    let attempts = 0;
    const { requests } = stubFetch((request, url) => {
      if (request.method === 'POST' && url.pathname.endsWith('/auth/verify-email/resend')) {
        attempts += 1;
        return attempts === 1 ? json({ error: 'RATE_LIMIT_EXCEEDED' }, 429) : json({}, 202);
      }
      return json({});
    });
    const { AccountPage } = await import('./AccountPage');
    await renderAt(AccountPage, { path: '/account' });

    expect(host.textContent).toContain('Email not verified');
    await click(getButton(host, 'Resend verification'));
    await waitFor(() => {
      expect(getByRole(host, 'alert').textContent).toContain('Too many attempts.');
    });
    await click(getButton(host, 'Resend verification'));
    await waitFor(() => {
      expect(host.textContent).toContain('If the email exists, the link is on its way.');
    });
    expect(requests).toHaveLength(2);
    expect(JSON.parse(await requests[1].text())).toEqual({
      email: 'unverified@example.com',
    });
  });

  it('signs out and redirects home', async () => {
    const { AccountPage } = await import('./AccountPage');
    await renderAt(AccountPage, { path: '/account' });
    await click(getButton(host, 'Sign out'));
    await waitFor(() => {
      expect(session.signOut).toHaveBeenCalledTimes(1);
      expect(locationText()).toBe('/');
      expect(queryByTestId(host, 'route-state')?.textContent).toBe('Home route:{}');
    });
  });

  it('redirects anonymous visitors to login', async () => {
    session.status = 'anonymous';
    session.user = null;
    const { AccountPage } = await import('./AccountPage');
    await renderAt(AccountPage, { path: '/account' });
    await waitFor(() => {
      expect(locationText()).toBe('/login');
      expect(queryByTestId(host, 'route-state')?.textContent).toBe(
        'Login route:{"from":"/account"}',
      );
    });
  });

  it('shows a loading state while the session is resolving', async () => {
    session.status = 'loading';
    session.user = null;
    const { AccountPage } = await import('./AccountPage');
    await renderAt(AccountPage, { path: '/account' });
    expect(host.textContent).toContain('Checking session…');
    expect(locationText()).toBe('/account');
  });
});
