import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import { click, getButton } from '../test/helpers';

let host: HTMLDivElement;
let root: Root;

beforeEach(async () => {
  await i18n.changeLanguage('en');
  host = document.createElement('div');
  document.body.append(host);
  root = createRoot(host);
  (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
});

afterEach(() => {
  act(() => root.unmount());
  host.remove();
  delete (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT;
});

function Boom(): never {
  throw new Error('render exploded');
}

describe('AppErrorBoundary', () => {
  it('renders children when nothing throws', async () => {
    const { AppErrorBoundary } = await import('./AppErrorBoundary');
    await act(async () => {
      root.render(
        <AppErrorBoundary>
          <p>Safe content</p>
        </AppErrorBoundary>,
      );
    });
    expect(host.textContent).toBe('Safe content');
  });

  it('renders the fallback, logs the error and offers reload and home actions', async () => {
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const { AppErrorBoundary } = await import('./AppErrorBoundary');
    await act(async () => {
      root.render(
        <AppErrorBoundary>
          <Boom />
        </AppErrorBoundary>,
      );
    });

    expect(host.querySelector('main#main-content')).not.toBeNull();
    expect(host.querySelector('h1')?.textContent).toBe('Something went wrong');
    expect(host.textContent).toContain(
      'The application hit an unexpected error. You can reload the page or go back home.',
    );
    expect(consoleError).toHaveBeenCalled();
    const home = host.querySelector<HTMLAnchorElement>('a[href="/"]');
    expect(home?.textContent).toBe('Back to home');

    const reloadButton = getButton(host, 'Reload');
    expect(reloadButton.type).toBe('button');
    await click(reloadButton);
    expect(host.querySelector('h1')?.textContent).toBe('Something went wrong');
  });
});
