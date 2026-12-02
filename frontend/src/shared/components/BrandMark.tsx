type BrandVariant = 'mark' | 'lockup' | 'compact';

interface BrandMarkProps {
  className?: string;
  variant?: BrandVariant;
}

const assets = {
  mark: {
    src: '/brand/wj-mark.svg',
    width: 390,
    height: 235,
    size: 'w-40',
  },
  lockup: {
    src: '/brand/wj-lockup.svg',
    width: 640,
    height: 220,
    size: 'w-full max-w-md',
  },
  compact: {
    src: '/favicon.svg',
    width: 64,
    height: 64,
    size: 'w-10',
  },
} as const;

export function BrandMark({ className = '', variant = 'mark' }: BrandMarkProps) {
  const asset = assets[variant];

  return (
    <img
      src={asset.src}
      alt="WJ Logistics"
      width={asset.width}
      height={asset.height}
      className={`block h-auto shrink-0 ${asset.size} ${className}`}
      draggable={false}
    />
  );
}
