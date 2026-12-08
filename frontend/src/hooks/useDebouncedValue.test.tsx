import { act, useEffect } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useDebouncedValue } from './useDebouncedValue';

interface ProbeProps {
  value: string;
  delay: number;
  onValue: (value: string) => void;
}

function Probe({ value, delay, onValue }: ProbeProps) {
  const debounced = useDebouncedValue(value, delay);

  useEffect(() => {
    onValue(debounced);
  }, [debounced, onValue]);

  return null;
}

let host: HTMLDivElement;
let root: Root | null = null;

beforeEach(() => {
  vi.useFakeTimers();
  host = document.createElement('div');
  document.body.append(host);
  root = createRoot(host);
  (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;
});

afterEach(() => {
  if (root) {
    act(() => {
      root?.unmount();
    });
    root = null;
  }
  host.remove();
  delete (globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT;
});

describe('useDebouncedValue', () => {
  it('returns the initial value immediately', () => {
    const onValue = vi.fn();

    act(() => {
      root?.render(<Probe value="a" delay={300} onValue={onValue} />);
    });

    expect(onValue).toHaveBeenLastCalledWith('a');
  });

  it('waits for the delay before publishing a new value', () => {
    const onValue = vi.fn();

    act(() => {
      root?.render(<Probe value="a" delay={300} onValue={onValue} />);
    });
    act(() => {
      root?.render(<Probe value="b" delay={300} onValue={onValue} />);
    });

    expect(onValue).toHaveBeenLastCalledWith('a');

    act(() => {
      vi.advanceTimersByTime(299);
    });
    expect(onValue).toHaveBeenLastCalledWith('a');

    act(() => {
      vi.advanceTimersByTime(1);
    });
    expect(onValue).toHaveBeenLastCalledWith('b');
  });

  it('cancels the pending update when unmounted', () => {
    const onValue = vi.fn();

    act(() => {
      root?.render(<Probe value="a" delay={300} onValue={onValue} />);
    });
    act(() => {
      root?.render(<Probe value="b" delay={300} onValue={onValue} />);
    });
    act(() => {
      root?.unmount();
    });
    root = null;

    act(() => {
      vi.advanceTimersByTime(300);
    });

    expect(onValue).not.toHaveBeenCalledWith('b');
  });
});
