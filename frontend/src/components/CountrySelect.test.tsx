import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import i18n from '../i18n';
import { CountrySelect } from './CountrySelect';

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

describe('CountrySelect', () => {
  it('lists localized countries and keeps the current ISO code selected', async () => {
    const onChange = vi.fn();
    await act(async () => {
      root.render(
        <CountrySelect
          label="Country"
          name="country"
          value="ES"
          onChange={onChange}
        />,
      );
    });

    const select = host.querySelector('select');
    expect(select).not.toBeNull();
    expect(select?.value).toBe('ES');

    const labels = Array.from(select?.options ?? []).map((option) => option.textContent);
    expect(labels).toContain('Spain');
    expect(labels).toContain('Select a country');

    await act(async () => {
      if (select) {
        select.value = 'FR';
        select.dispatchEvent(new Event('change', { bubbles: true }));
      }
    });
    expect(onChange).toHaveBeenCalled();
  });

  it('keeps an unknown stored value instead of dropping it', async () => {
    await act(async () => {
      root.render(
        <CountrySelect
          label="Country"
          name="country"
          value="USA"
          onChange={() => undefined}
        />,
      );
    });

    const values = Array.from(host.querySelectorAll('option')).map((option) => option.value);
    expect(values).toContain('USA');
  });
});
