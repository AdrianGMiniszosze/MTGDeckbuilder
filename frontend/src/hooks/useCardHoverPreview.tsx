import { useCallback, useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { CardArtwork } from '../components/CardArtwork';
import styles from './useCardHoverPreview.module.css';

const PREVIEW_WIDTH = 248;
const PREVIEW_HEIGHT = 346;
const PREVIEW_MARGIN = 12;
const PREVIEW_GAP = 16;
const DELAY_MS = 220;

interface PreviewPosition {
  top: number;
  left: number;
}

interface PointerPosition {
  x: number;
  y: number;
}

/**
 * Hover preview for a deck row. The image is portalled to the body so the
 * list/grid cannot clip it, and it is fixed-positioned at the pointer: to the
 * right of the cursor, or to the left/above when there is no room. It only
 * runs on hover-capable screens wide enough to show the card.
 */
export function useCardHoverPreview({
  imageUrl,
  layout,
  alt,
  container,
}: {
  imageUrl?: string | null;
  layout?: string | null;
  alt: string;
  /** Portal target; a modal dialog needs itself so the preview stays in the top layer. */
  container?: HTMLElement | null;
}) {
  const [position, setPosition] = useState<PreviewPosition | null>(null);
  const timer = useRef<number | null>(null);
  const pointer = useRef<PointerPosition>({ x: 0, y: 0 });

  const clearTimer = useCallback(() => {
    if (timer.current != null) {
      window.clearTimeout(timer.current);
      timer.current = null;
    }
  }, []);

  const hide = useCallback(() => {
    clearTimer();
    setPosition(null);
  }, [clearTimer]);

  /** Keeps the pending preview anchored to the latest cursor position. */
  const track = useCallback((event: { clientX: number; clientY: number }) => {
    pointer.current = { x: event.clientX, y: event.clientY };
  }, []);

  const show = useCallback(
    (event: { clientX: number; clientY: number }) => {
      if (!imageUrl) return;
      if (!window.matchMedia('(hover: hover) and (pointer: fine) and (min-width: 900px)').matches) {
        return;
      }
      pointer.current = { x: event.clientX, y: event.clientY };
      clearTimer();
      timer.current = window.setTimeout(() => {
        const { x, y } = pointer.current;
        const maxLeft = window.innerWidth - PREVIEW_WIDTH - PREVIEW_MARGIN;
        const maxTop = window.innerHeight - PREVIEW_HEIGHT - PREVIEW_MARGIN;
        let left = x + PREVIEW_GAP;
        if (left > maxLeft) {
          left = x - PREVIEW_WIDTH - PREVIEW_GAP;
        }
        const top = y - PREVIEW_HEIGHT / 2;
        setPosition({
          left: Math.max(PREVIEW_MARGIN, Math.min(left, maxLeft)),
          top: Math.max(PREVIEW_MARGIN, Math.min(top, maxTop)),
        });
      }, DELAY_MS);
    },
    [clearTimer, imageUrl],
  );

  useEffect(() => {
    if (!position) return;
    const onScroll = () => hide();
    const onResize = () => hide();
    window.addEventListener('scroll', onScroll, true);
    window.addEventListener('resize', onResize);
    return () => {
      window.removeEventListener('scroll', onScroll, true);
      window.removeEventListener('resize', onResize);
    };
  }, [position, hide]);

  useEffect(() => clearTimer, [clearTimer]);

  const node = position
    ? createPortal(
        <div
          className={styles.preview}
          data-testid="card-hover-preview"
          style={{ top: position.top, left: position.left }}
          aria-hidden="true"
        >
          <CardArtwork imageUrl={imageUrl} layout={layout} alt={alt} size="normal" />
        </div>,
        container ?? document.body,
      )
    : null;

  return { show, hide, track, node };
}
