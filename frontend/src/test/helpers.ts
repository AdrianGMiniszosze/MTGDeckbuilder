import { act } from 'react';

export function json(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json', ...headers },
  });
}

export function toRequest(input: RequestInfo | URL, init?: RequestInit): Request {
  return input instanceof Request ? input : new Request(input, init);
}

/**
 * Waits for a UI condition instead of sleeping a fixed number of ticks. Each
 * poll yields inside `act` so timers (debounces) and React updates both flush.
 */
export async function waitFor(
  check: () => void,
  options: { timeout?: number; interval?: number } = {},
): Promise<void> {
  const timeout = options.timeout ?? 2000;
  const interval = options.interval ?? 10;
  const deadline = Date.now() + timeout;
  let lastError: unknown;
  for (;;) {
    await act(async () => {
      await new Promise((resolve) => window.setTimeout(resolve, interval));
    });
    try {
      check();
      return;
    } catch (error) {
      lastError = error;
    }
    if (Date.now() >= deadline) throw lastError;
  }
}

export function accessibleName(element: Element): string {
  const ariaLabel = element.getAttribute('aria-label');
  if (ariaLabel) return ariaLabel.trim();
  const labelledBy = element.getAttribute('aria-labelledby');
  if (labelledBy) {
    const text = labelledBy
      .split(/\s+/)
      .map((id) => element.ownerDocument.getElementById(id)?.textContent ?? '')
      .join(' ');
    if (text.trim()) return text.trim();
  }
  if (
    element instanceof HTMLInputElement ||
    element instanceof HTMLTextAreaElement ||
    element instanceof HTMLSelectElement
  ) {
    const label = element.labels?.[0];
    if (label) {
      const text = labelText(label);
      if (text) return text;
    }
  }
  const clone = element.cloneNode(true) as Element;
  clone.querySelectorAll('[aria-hidden="true"]').forEach((hidden) => hidden.remove());
  return (clone.textContent ?? '').replace(/\s+/g, ' ').trim();
}

function labelText(label: Element): string {
  const clone = label.cloneNode(true) as Element;
  clone.querySelectorAll('[aria-hidden="true"], input, textarea, select').forEach((node) => {
    node.remove();
  });
  return (clone.textContent ?? '').replace(/\s+/g, ' ').trim();
}

function matchesName(element: Element, name?: string | RegExp): boolean {
  if (name === undefined) return true;
  const label = accessibleName(element);
  return typeof name === 'string' ? label === name : name.test(label);
}

const ROLE_SELECTORS: Record<string, string> = {
  alert: '[role="alert"]',
  button: 'button, [role="button"]',
  combobox: 'select, [role="combobox"]',
  dialog: 'dialog[open], [role="dialog"]',
  heading: 'h1, h2, h3, h4, h5, h6, [role="heading"]',
  img: 'img, [role="img"]',
  link: 'a[href], [role="link"]',
  list: 'ul, ol, [role="list"]',
  listitem: 'li, [role="listitem"]',
  searchbox: 'input[type="search"], [role="searchbox"]',
  status: '[role="status"], output',
  tab: '[role="tab"]',
  tablist: '[role="tablist"]',
  tabpanel: '[role="tabpanel"]',
  textbox:
    'input:not([type]), input[type="text"], input[type="email"], input[type="password"], textarea, [role="textbox"]',
};

export function queryAllByRole<T extends HTMLElement = HTMLElement>(
  root: ParentNode,
  role: string,
  name?: string | RegExp,
): T[] {
  const selector = ROLE_SELECTORS[role] ?? `[role="${role}"]`;
  return Array.from(root.querySelectorAll<T>(selector)).filter(
    (element) =>
      (element.getAttribute('role') ?? role) === role && matchesName(element, name),
  );
}

export function getByRole<T extends HTMLElement = HTMLElement>(
  root: ParentNode,
  role: string,
  name?: string | RegExp,
): T {
  const matches = queryAllByRole<T>(root, role, name);
  if (matches.length === 0) {
    throw new Error(`No ${role} found matching ${String(name ?? '*')}`);
  }
  return matches[0];
}

export function queryByRole<T extends HTMLElement = HTMLElement>(
  root: ParentNode,
  role: string,
  name?: string | RegExp,
): T | null {
  return queryAllByRole<T>(root, role, name)[0] ?? null;
}

export function getButton<T extends HTMLButtonElement = HTMLButtonElement>(
  root: ParentNode,
  name: string | RegExp,
): T {
  const matches = Array.from(root.querySelectorAll<T>('button')).filter((button) =>
    matchesName(button, name),
  );
  if (matches.length === 0) {
    throw new Error(`No button found matching ${String(name)}`);
  }
  return matches[0];
}

export function queryButton<T extends HTMLButtonElement = HTMLButtonElement>(
  root: ParentNode,
  name: string | RegExp,
): T | undefined {
  return Array.from(root.querySelectorAll<T>('button')).find((button) =>
    matchesName(button, name),
  );
}

export function getLink<T extends HTMLAnchorElement = HTMLAnchorElement>(
  root: ParentNode,
  name: string | RegExp,
): T {
  const matches = Array.from(root.querySelectorAll<T>('a')).filter((link) =>
    matchesName(link, name),
  );
  if (matches.length === 0) {
    throw new Error(`No link found matching ${String(name)}`);
  }
  return matches[0];
}

export function queryLink<T extends HTMLAnchorElement = HTMLAnchorElement>(
  root: ParentNode,
  name: string | RegExp,
): T | undefined {
  return Array.from(root.querySelectorAll<T>('a')).find((link) => matchesName(link, name));
}

export function getOpenDialog(root: ParentNode = document): HTMLDialogElement {
  const dialog = root.querySelector<HTMLDialogElement>('dialog[open]');
  if (!dialog) throw new Error('No open dialog found');
  return dialog;
}

export function getField<
  T extends HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement =
    HTMLInputElement,
>(root: ParentNode, label: string, index = 0): T {
  const doc = root instanceof Document ? root : root.ownerDocument ?? document;
  const labels = Array.from(root.querySelectorAll('label')).filter(
    (candidate) => labelText(candidate) === label,
  );
  const labelElement = labels[index];
  if (!labelElement) throw new Error(`No field label found matching ${label}`);
  const control = labelElement.htmlFor
    ? doc.getElementById(labelElement.htmlFor)
    : labelElement.querySelector('input, textarea, select');
  if (!control) throw new Error(`No control found for label ${label}`);
  return control as T;
}

export function getByTestId<T extends HTMLElement = HTMLElement>(
  root: ParentNode,
  id: string,
): T {
  const element = root.querySelector<T>(`[data-testid="${id}"]`);
  if (!element) throw new Error(`No element found with data-testid="${id}"`);
  return element;
}

export function queryByTestId<T extends HTMLElement = HTMLElement>(
  root: ParentNode,
  id: string,
): T | null {
  return root.querySelector<T>(`[data-testid="${id}"]`);
}

export async function click(element: Element | null | undefined): Promise<void> {
  if (!element) throw new Error('Cannot click a missing element');
  await act(async () => {
    (element as HTMLElement).click();
  });
}

export async function submitForm(form: HTMLFormElement | null): Promise<void> {
  if (!form) throw new Error('Cannot submit a missing form');
  await act(async () => {
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
  });
}

export async function typeInto(
  input: HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement | null,
  value: string,
): Promise<void> {
  if (!input) throw new Error('Cannot type into a missing field');
  if (input instanceof HTMLSelectElement) {
    await choose(input, value);
    return;
  }
  const prototype =
    input instanceof HTMLTextAreaElement
      ? HTMLTextAreaElement.prototype
      : HTMLInputElement.prototype;
  const setter = Object.getOwnPropertyDescriptor(prototype, 'value')?.set;
  await act(async () => {
    setter?.call(input, value);
    input.dispatchEvent(new Event('input', { bubbles: true }));
    input.dispatchEvent(new Event('change', { bubbles: true }));
  });
}

export async function choose(
  select: HTMLSelectElement | null,
  value: string,
): Promise<void> {
  if (!select) throw new Error('Cannot choose in a missing select');
  await act(async () => {
    select.value = value;
    select.dispatchEvent(new Event('change', { bubbles: true }));
  });
}

export interface Deferred<T> {
  promise: Promise<T>;
  resolve: (value: T) => void;
  reject: (reason?: unknown) => void;
}

export function deferred<T>(): Deferred<T> {
  let resolve: (value: T) => void = () => undefined;
  let reject: (reason?: unknown) => void = () => undefined;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}
