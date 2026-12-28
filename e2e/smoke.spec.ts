import { expect, test } from '@playwright/test';

const MAILPIT_URL = process.env.E2E_MAILPIT_URL ?? 'http://localhost:8025';
const ADMIN_USERNAME = process.env.E2E_ADMIN_USERNAME ?? 'admin';
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD;

interface MailpitMessageSummary {
  ID: string;
  To?: Array<{ Address?: string }>;
  Created?: string;
}

interface MailpitMessage {
  Text?: string;
  HTML?: string;
}

async function fetchVerificationToken(email: string): Promise<string | null> {
  const listResponse = await fetch(`${MAILPIT_URL}/api/v1/messages?limit=50`);
  if (!listResponse.ok) {
    throw new Error(`Mailpit list failed with ${listResponse.status}`);
  }
  const list = (await listResponse.json()) as { messages?: MailpitMessageSummary[] };
  const match = (list.messages ?? []).find((message) =>
    (message.To ?? []).some(
      (recipient) => recipient.Address?.toLowerCase() === email.toLowerCase(),
    ),
  );
  if (!match) return null;

  const messageResponse = await fetch(`${MAILPIT_URL}/api/v1/message/${match.ID}`);
  if (!messageResponse.ok) {
    throw new Error(`Mailpit message failed with ${messageResponse.status}`);
  }
  const message = (await messageResponse.json()) as MailpitMessage;
  const content = `${message.Text ?? ''}\n${message.HTML ?? ''}`;
  const tokenMatch =
    content.match(/verification_token\\?"\s*:\s*\\?"([^"\\]+)/) ??
    content.match(/#token=([A-Za-z0-9_-]+)/);
  return tokenMatch?.[1] ?? null;
}

test('register, verify, build a deck, submit and approve it end to end', async ({
  page,
  browser,
  baseURL,
}) => {
  if (!ADMIN_PASSWORD) {
    throw new Error(
      'E2E_ADMIN_PASSWORD is required (set E2E_ADMIN_USERNAME too if the admin is not "admin").',
    );
  }

  const suffix = `${Date.now()}${crypto.randomUUID().slice(0, 8)}`;
  const username = `e2e_${suffix}`;
  const email = `${username}@example.com`;
  const password = 'E2ePassword123!';
  const deckName = `E2E Deck ${suffix}`;
  const origin = baseURL ?? 'http://localhost:3101';
  let deckId: string | null = null;
  let accessToken: string | null = null;
  let shareUrl: string | null = null;

  await test.step('register and verify the new account through Mailpit', async () => {
    await page.goto(`${origin}/register`);
    await page.getByLabel('Name', { exact: true }).fill('E2E Tester');
    await page.getByLabel('Username', { exact: true }).fill(username);
    await page.getByLabel('Email', { exact: true }).fill(email);
    await page.getByLabel('Country', { exact: true }).selectOption('ES');
    await page.getByLabel('Password', { exact: true }).fill(password);
    await page.getByLabel('Repeat password', { exact: true }).fill(password);
    await page.getByRole('button', { name: 'Create account' }).click();
    await expect(page.getByText('Account created')).toBeVisible();
    await expect(page.getByText(`We sent a verification link to ${email}`)).toBeVisible();

    let token: string | null = null;
    await expect
      .poll(
        async () => {
          token = await fetchVerificationToken(email);
          return token;
        },
        { timeout: 20_000 },
      )
      .not.toBeNull();
    expect(token).toBeTruthy();

    await page.goto(`${origin}/verify-email#token=${token}`);
    await expect(page.getByText('Email verified')).toBeVisible();
    await page.getByRole('link', { name: 'Go to sign in' }).click();
    await expect(page).toHaveURL(/\/login$/);
    await page.getByLabel('Username or email', { exact: true }).fill(username);
    await page.getByLabel('Password', { exact: true }).fill(password);
    const loginResponsePromise = page.waitForResponse(
      (response) =>
        response.url().endsWith('/api-proxy/auth/login') &&
        response.request().method() === 'POST',
    );
    await page.getByRole('button', { name: 'Sign in', exact: true }).click();
    const loginResponse = await loginResponsePromise;
    expect(loginResponse.ok()).toBeTruthy();
    const loginPayload = (await loginResponse.json()) as { access_token?: string };
    accessToken = loginPayload.access_token ?? null;
    expect(accessToken).toBeTruthy();
    await expect(page).toHaveURL(/\/account$/);
    await expect(page.getByRole('button', { name: 'Save changes' })).toBeVisible();

    const refreshResponsePromise = page.waitForResponse(
      (response) =>
        response.url().endsWith('/api-proxy/auth/refresh') &&
        response.request().method() === 'POST',
    );
    await page.reload();
    const refreshResponse = await refreshResponsePromise;
    expect(refreshResponse.ok()).toBeTruthy();
    const refreshPayload = (await refreshResponse.json()) as { access_token?: string };
    accessToken = refreshPayload.access_token ?? accessToken;
    await expect(page).toHaveURL(/\/account$/);
    await expect(page.getByRole('button', { name: 'Save changes' })).toBeVisible();
    const sessionCookies = await page.context().cookies();
    const refreshCookie = sessionCookies.find((cookie) => cookie.name === 'mtg_refresh_token');
    expect(refreshCookie?.httpOnly).toBe(true);
    expect(refreshCookie?.sameSite).toBe('Strict');
  });

  await test.step('create a casual draft deck', async () => {
    await page.goto(`${origin}/decks`);
    await page.getByRole('button', { name: 'New deck' }).first().click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Deck name', { exact: true }).fill(deckName);
    await dialog.locator('select').selectOption({ label: 'Casual' });
    await dialog.getByRole('button', { name: 'Create deck' }).click();
    await expect(page).toHaveURL(/\/decks\/\d+$/);
    deckId = page.url().match(/\/decks\/(\d+)$/)?.[1] ?? null;
    expect(deckId).toBeTruthy();
    await expect(
      page.getByRole('heading', { name: deckName, exact: true, level: 1 }),
    ).toBeVisible();
  });

  await test.step('search a card, open its page and add it to the deck', async () => {
    await page.goto(`${origin}/`);
    await page.getByLabel('Search cards by name', { exact: true }).fill('Lightning Bolt');
    await page.getByRole('button', { name: 'Search', exact: true }).click();
    await expect(page).toHaveURL(/\/explore\?name=Lightning(%20|\+)Bolt/);
    await page
      .getByRole('link', { name: 'Open the card page for Lightning Bolt' })
      .first()
      .click();
    await expect(page).toHaveURL(/\/cards\/\d+$/);
    await expect(
      page.getByRole('heading', { name: 'Lightning Bolt', exact: true, level: 1 }),
    ).toBeVisible();

    await page.getByRole('button', { name: 'Add to deck', exact: true }).click();
    await expect(page.getByText(/1 copy will be added to/)).toBeVisible();
    await page.getByRole('button', { name: 'Add to deck', exact: true }).click();
    await expect(page.getByText(/Added 1 copy of Lightning Bolt to/)).toBeVisible();
  });

  await test.step('import a list, validate, create a private share link, submit and approve', async () => {
    expect(deckId).toBeTruthy();
    await page.goto(`${origin}/decks/${deckId}`);
    await expect(
      page.getByRole('heading', { name: deckName, exact: true, level: 1 }),
    ).toBeVisible();

    await page.getByRole('button', { name: 'More actions' }).click();
    await page.getByRole('menuitem', { name: 'Import list' }).click();
    const importDialog = page.getByRole('dialog');
    await importDialog.getByLabel('Card list', { exact: true }).fill('3 Lightning Bolt');
    await importDialog.getByRole('button', { name: 'Preview' }).click();
    await expect(importDialog.getByText('1 of 1 lines resolved')).toBeVisible();
    await importDialog.getByRole('button', { name: 'Import', exact: true }).click();
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(page.getByRole('heading', { name: /Main \(4\)/ })).toBeVisible();

    expect(accessToken).toBeTruthy();
    const validationResponse = await fetch(`${origin}/api-proxy/decks/${deckId}/validation`, {
      headers: { Authorization: `Bearer ${accessToken}` },
    });
    expect(validationResponse.ok).toBeTruthy();
    const validation = (await validationResponse.json()) as {
      deck_id: number;
      validation_status: string;
      issues: unknown[];
    };
    expect(validation.deck_id).toBe(Number(deckId));
    expect(['legal', 'illegal', 'unknown']).toContain(validation.validation_status);
    expect(Array.isArray(validation.issues)).toBe(true);

    await page.getByRole('button', { name: 'More actions' }).click();
    await page.getByRole('menuitem', { name: 'Private link' }).click();
    const shareDialog = page.getByRole('dialog');
    await shareDialog.getByRole('button', { name: 'Create link' }).click();
    const shareInput = shareDialog.getByLabel('Private link URL', { exact: true });
    await expect(shareInput).not.toHaveValue('');
    shareUrl = await shareInput.inputValue();
    expect(shareUrl).toContain('/shared/decks/');
    await shareDialog.getByRole('button', { name: 'Close', exact: true }).last().click();
    await expect(shareDialog).toHaveCount(0);

    await page.getByRole('button', { name: 'Submit for review' }).click();
    await expect(page.getByText('In review')).toBeVisible();

    const adminContext = await browser.newContext({ baseURL: origin, locale: 'en-US' });
    const adminPage = await adminContext.newPage();
    try {
      await adminPage.goto(`${origin}/login`);
      await adminPage.getByLabel('Username or email', { exact: true }).fill(ADMIN_USERNAME);
      await adminPage.getByLabel('Password', { exact: true }).fill(ADMIN_PASSWORD as string);
      await adminPage.getByRole('button', { name: 'Sign in', exact: true }).click();
      await expect(adminPage).toHaveURL(/\/account$/);

      await adminPage.goto(`${origin}/reviews`);
      const reviewRow = adminPage.locator('li', { hasText: deckName });
      await expect(reviewRow).toBeVisible();
      await reviewRow.getByRole('button', { name: 'Approve' }).click();
      await expect(adminPage.locator('li', { hasText: deckName })).toHaveCount(0);
    } finally {
      await adminContext.close();
    }

    await page.goto(`${origin}/decks/${deckId}`);
    await expect(
      page.getByRole('heading', { name: deckName, exact: true, level: 1 }),
    ).toBeVisible();
    await expect(page.locator('main')).toContainText('Published');
    const notifications = page.locator('details[data-notifications]');
    await notifications.locator('summary').click();
    await expect(notifications).toContainText('Deck approved');
    await expect(notifications).toContainText(deckName);
    await expect(notifications.locator(`a[href="/decks/${deckId}"]`)).toBeVisible();
  });

  await test.step('copy the shared deck and sign out clearing the refresh cookie', async () => {
    expect(shareUrl).toBeTruthy();
    const shareToken = new URL(shareUrl as string).pathname.split('/').pop();
    expect(shareToken).toBeTruthy();
    await page.goto(`${origin}/shared/decks/${shareToken}`);
    await expect(
      page.getByRole('heading', { name: deckName, exact: true, level: 1 }),
    ).toBeVisible();

    const copyResponsePromise = page.waitForResponse(
      (response) =>
        response.url().endsWith(`/shared/decks/${shareToken}/copy`) &&
        response.request().method() === 'POST',
    );
    await page.getByRole('button', { name: 'Import copy' }).click();
    const copyResponse = await copyResponsePromise;
    expect(copyResponse.ok()).toBeTruthy();
    const copied = (await copyResponse.json()) as { id?: number };
    expect(copied.id).toBeTruthy();
    await expect(page).toHaveURL(new RegExp(`/decks/${copied.id}$`));
    await expect(
      page.getByRole('heading', { name: `Copy of ${deckName}`, exact: true, level: 1 }),
    ).toBeVisible();

    await page.getByRole('button', { name: `Account options for ${username}` }).click();
    await page.getByRole('button', { name: 'Sign out' }).click();
    await expect(page).toHaveURL(new RegExp(`^${origin}/?$`));
    await expect(page.getByRole('link', { name: 'Sign in', exact: true })).toBeVisible();
    const cookies = await page.context().cookies();
    expect(cookies.some((cookie) => cookie.name === 'mtg_refresh_token')).toBe(false);
  });
});
