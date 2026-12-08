import { useEffect, useState, type CSSProperties } from 'react';
import { scryfallImageUrl, type CardImageSize } from '../utils/images';
import styles from './CardArtwork.module.css';

const FACE_IMAGE_LAYOUTS = new Set(['transform', 'modal_dfc', 'reversible_card']);
const COMPOSITE_LAYOUTS = new Set(['split', 'flip', 'adventure', 'prepare']);

interface CardArtworkProps {
  imageUrl?: string | null;
  faceImageUrl?: string | null;
  layout?: string | null;
  faceIndex?: number;
  size?: CardImageSize;
  alt: string;
  fallbackLabel?: string;
  className?: string;
  loading?: 'eager' | 'lazy';
  /** Show the whole split card (both halves) instead of cropping one face. */
  fullSplit?: boolean;
}

/**
 * One card image with the layout-specific treatment Scryfall needs:
 * - split: crop one half and rotate the composite so the face reads upright;
 * - flip: the second face is upside down on the composite;
 * - adventure/prepare: the composite already contains both halves upright;
 * - transform/modal_dfc/reversible: each face has its own image.
 */
export function CardArtwork({
  imageUrl,
  faceImageUrl,
  layout,
  faceIndex = 0,
  size = 'normal',
  alt,
  fallbackLabel,
  className,
  loading,
  fullSplit = false,
}: CardArtworkProps) {
  const [failed, setFailed] = useState(false);
  const normalizedLayout = layout?.toLowerCase() ?? null;
  const split = normalizedLayout === 'split';
  const flip = normalizedLayout === 'flip' && faceIndex === 1;
  const usesFaceImage =
    normalizedLayout !== null &&
    FACE_IMAGE_LAYOUTS.has(normalizedLayout) &&
    Boolean(faceImageUrl);
  const usesComposite =
    normalizedLayout !== null && COMPOSITE_LAYOUTS.has(normalizedLayout);

  const source = usesFaceImage
    ? faceImageUrl
    : usesComposite
      ? (imageUrl ?? faceImageUrl)
      : (faceImageUrl ?? imageUrl);
  const src = scryfallImageUrl(source, size);
  const loadingAttribute = loading ?? (size === 'large' ? 'eager' : 'lazy');

  useEffect(() => {
    setFailed(false);
  }, [src]);

  if (!src || failed) {
    return (
      <span
        className={[styles.root, styles.fallback, className].filter(Boolean).join(' ')}
        role="img"
        aria-label={alt}
      >
        {fallbackLabel ?? alt}
      </span>
    );
  }

  if (split && fullSplit) {
    return (
      <span
        className={[styles.root, className].filter(Boolean).join(' ')}
        style={{ aspectRatio: '680 / 488' } as CSSProperties}
        role="img"
        aria-label={alt}
      >
        <img
          className={styles.fullSplitImage}
          src={src}
          alt=""
          aria-hidden="true"
          width={488}
          height={680}
          loading={loadingAttribute}
          decoding="async"
          onError={() => setFailed(true)}
        />
      </span>
    );
  }

  if (split) {
    return (
      <span
        className={[styles.root, className].filter(Boolean).join(' ')}
        style={{ aspectRatio: '340 / 488' } as CSSProperties}
        role="img"
        aria-label={alt}
      >
        <span className={styles.splitCrop}>
          <img
            className={`${styles.splitImage} ${faceIndex === 0 ? styles.splitBottom : ''}`}
            src={src}
            alt=""
            aria-hidden="true"
            width={488}
            height={680}
            loading={loadingAttribute}
            decoding="async"
            onError={() => setFailed(true)}
          />
        </span>
      </span>
    );
  }

  const dimensions =
    size === 'large'
      ? { width: 672, height: 936 }
      : size === 'small'
        ? { width: 146, height: 204 }
        : { width: 488, height: 680 };

  return (
    <span className={[styles.root, className].filter(Boolean).join(' ')}>
      <img
        className={[styles.image, flip ? styles.flip : ''].filter(Boolean).join(' ')}
        src={src}
        alt={alt}
        {...dimensions}
        loading={loadingAttribute}
        decoding="async"
        onError={() => setFailed(true)}
      />
    </span>
  );
}
