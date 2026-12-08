import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  clearSession,
  getAccessToken,
  hasSessionHint,
  setAccessToken,
  subscribeSession,
} from './tokenStore';

const HINT_KEY = 'mtg.session';

describe('tokenStore', () => {
  beforeEach(() => {
    localStorage.clear();
    clearSession();
  });

  it('stores the access token in memory only and sets the session hint', () => {
    setAccessToken('access-token');

    expect(getAccessToken()).toBe('access-token');
    expect(hasSessionHint()).toBe(true);
    expect(localStorage.getItem(HINT_KEY)).toBe('1');
    expect(localStorage.getItem('access-token')).toBeNull();
    expect(Array.from({ length: localStorage.length }, (_, index) => localStorage.key(index))).toEqual([
      HINT_KEY,
    ]);

    clearSession();

    expect(getAccessToken()).toBeNull();
    expect(hasSessionHint()).toBe(false);
    expect(localStorage.getItem(HINT_KEY)).toBeNull();
  });

  it('notifies subscribers and supports unsubscribe', () => {
    const listener = vi.fn();
    const unsubscribe = subscribeSession(listener);

    setAccessToken('token');
    expect(listener).toHaveBeenLastCalledWith({ source: 'local', hasSessionHint: true });

    unsubscribe();
    clearSession();
    expect(listener).toHaveBeenCalledTimes(1);
  });

  it('invalidates the in-memory token when another tab changes the hint', () => {
    const listener = vi.fn();
    const unsubscribe = subscribeSession(listener);
    setAccessToken('token');

    // The browser updates storage before dispatching the event to other tabs.
    localStorage.removeItem(HINT_KEY);
    window.dispatchEvent(new StorageEvent('storage', { key: HINT_KEY, newValue: null }));

    expect(getAccessToken()).toBeNull();
    expect(listener).toHaveBeenLastCalledWith({ source: 'storage', hasSessionHint: false });

    unsubscribe();
  });

  it('degrades to no hint when localStorage is unavailable', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });

    expect(hasSessionHint()).toBe(false);
    expect(() => setAccessToken('token')).not.toThrow();
    expect(getAccessToken()).toBe('token');
    expect(() => clearSession()).not.toThrow();
  });
});
